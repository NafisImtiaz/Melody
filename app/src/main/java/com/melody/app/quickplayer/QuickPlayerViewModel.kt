package com.melody.app.quickplayer

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.melody.app.audio.MelodyPlaybackService
import com.melody.app.data.MelodyPreferenceKeys as Keys
import com.melody.app.data.PreferencesRepository
import com.melody.app.data.scanner.TrackArtworkFetcher
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.normalizeHexColor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class QuickPlayerThemePrefs(
    val themeMode: MetroThemeMode = MetroThemeMode.SYSTEM,
    val accent: MetroAccent = MetroAccent.CRIMSON,
    val customAccentHex: String? = null,
    val amoledPureBlack: Boolean = false,
    val animationsEnabled: Boolean = true,
    val hapticFeedback: Boolean = true,
    val nowPlayingControlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1
)

@Immutable
data class QuickPlayerUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val metadata: ExternalAudioMetadata? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isExpanded: Boolean = false
)

@HiltViewModel
class QuickPlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    preferencesRepository: PreferencesRepository,
    private val externalAudioResolver: ExternalAudioResolver
) : ViewModel() {

    val themePrefs: StateFlow<QuickPlayerThemePrefs> = preferencesRepository.data
        .map { prefs ->
            val themeMode = prefs[Keys.KEY_THEME_MODE]?.let { raw ->
                runCatching { MetroThemeMode.valueOf(raw) }.getOrNull()
            } ?: MetroThemeMode.SYSTEM
            val accent = prefs[Keys.KEY_ACCENT]?.let { raw ->
                runCatching { MetroAccent.valueOf(raw) }.getOrNull()
            } ?: MetroAccent.CRIMSON
            val customAccentHex = prefs[Keys.KEY_CUSTOM_ACCENT_HEX]?.let { normalizeHexColor(it) }
            val amoledPureBlack = prefs[Keys.KEY_AMOLED_PURE_BLACK] ?: false
            val animationsEnabled = prefs[Keys.KEY_ANIMATIONS_ENABLED] ?: true
            val hapticFeedback = prefs[Keys.KEY_HAPTIC_FEEDBACK] ?: true
            val controlStyle = prefs[Keys.KEY_NOW_PLAYING_CONTROL_STYLE]?.let { raw ->
                runCatching { NowPlayingControlStyle.valueOf(raw) }.getOrNull()
            } ?: NowPlayingControlStyle.WINDOWS_PHONE_8_1
            QuickPlayerThemePrefs(
                themeMode = themeMode,
                accent = accent,
                customAccentHex = customAccentHex,
                amoledPureBlack = amoledPureBlack,
                animationsEnabled = animationsEnabled,
                hapticFeedback = hapticFeedback,
                nowPlayingControlStyle = controlStyle
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = QuickPlayerThemePrefs()
        )

    private val _uiState = MutableStateFlow(QuickPlayerUiState())
    val uiState: StateFlow<QuickPlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingMediaItem: MediaItem? = null
    private var loadJob: Job? = null
    private var pollJob: Job? = null
    @Volatile
    private var isForegroundVisible = true
    private var activeUriString: String? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val ctrl = mediaController
            val dur = resolveDuration(ctrl, _uiState.value.metadata?.durationMs ?: 0L)
            _uiState.value = _uiState.value.copy(
                isPlaying = isPlaying,
                positionMs = ctrl?.currentPosition?.coerceAtLeast(0L) ?: _uiState.value.positionMs,
                durationMs = dur
            )
            if (isPlaying) {
                ensurePollingActive()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            val dur = resolveDuration(ctrl, _uiState.value.metadata?.durationMs ?: 0L)
            _uiState.value = _uiState.value.copy(
                isPlaying = ctrl.isPlaying,
                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                durationMs = dur
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                isLoading = false,
                errorMessage = "unable to play this audio file"
            )
        }
    }

    init {
        connectController()
    }

    private fun connectController() {
        if (controllerFuture != null || mediaController != null) return
        val token = SessionToken(context, ComponentName(context, MelodyPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            controller.addListener(playerListener)
            val queued = pendingMediaItem
            if (queued != null) {
                pendingMediaItem = null
                playOnController(controller, queued)
            } else {
                syncFromController(controller)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setOverlayVisible(visible: Boolean) {
        isForegroundVisible = visible
        if (visible) {
            mediaController?.let { syncFromController(it) }
            ensurePollingActive()
        } else {
            pollJob?.cancel()
            pollJob = null
        }
    }

    fun loadAndPlay(uri: Uri) {
        val uriStr = uri.toString()
        if (uriStr == activeUriString && _uiState.value.metadata != null && _uiState.value.errorMessage == null) {
            mediaController?.let { ctrl ->
                if (!ctrl.isPlaying) ctrl.play()
                syncFromController(ctrl)
            }
            return
        }
        activeUriString = uriStr
        loadJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            positionMs = 0L,
            durationMs = 0L
        )
        loadJob = viewModelScope.launch {
            when (val result = externalAudioResolver.resolve(uri)) {
                is ExternalAudioResolveResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isPlaying = false,
                        errorMessage = result.message
                    )
                }
                is ExternalAudioResolveResult.Success -> {
                    val meta = result.metadata
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = null,
                        metadata = meta,
                        durationMs = meta.durationMs.coerceAtLeast(0L)
                    )
                    val mediaItem = buildMediaItem(meta)
                    val ctrl = mediaController
                    if (ctrl != null) {
                        playOnController(ctrl, mediaItem)
                    } else {
                        pendingMediaItem = mediaItem
                        connectController()
                    }
                }
            }
        }
    }

    private fun playOnController(controller: MediaController, mediaItem: MediaItem) {
        runCatching {
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
        }.onFailure {
            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                errorMessage = "unable to start playback"
            )
            return
        }
        syncFromController(controller)
        ensurePollingActive()
    }

    private fun syncFromController(controller: MediaController) {
        val fallbackDuration = _uiState.value.metadata?.durationMs ?: 0L
        val dur = resolveDuration(controller, fallbackDuration)
        val pos = controller.currentPosition.coerceAtLeast(0L)
        _uiState.value = _uiState.value.copy(
            isPlaying = controller.isPlaying,
            positionMs = if (dur > 0L) pos.coerceAtMost(dur) else pos,
            durationMs = dur
        )
    }

    private fun resolveDuration(controller: MediaController?, fallbackMs: Long): Long {
        val ctrlDur = controller?.duration?.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET } ?: 0L
        return if (ctrlDur > 0L) ctrlDur else fallbackMs.coerceAtLeast(0L)
    }

    private fun ensurePollingActive() {
        if (!isForegroundVisible || pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive && isForegroundVisible) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val fallbackDur = _uiState.value.metadata?.durationMs ?: 0L
                    val dur = resolveDuration(ctrl, fallbackDur)
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val clampedPos = if (dur > 0L) pos.coerceAtMost(dur) else pos
                    val current = _uiState.value
                    if (current.positionMs != clampedPos || current.durationMs != dur || current.isPlaying != ctrl.isPlaying) {
                        _uiState.value = current.copy(
                            isPlaying = ctrl.isPlaying,
                            positionMs = clampedPos,
                            durationMs = dur
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            if (ctrl.playbackState == Player.STATE_ENDED) {
                ctrl.seekTo(0L)
            }
            ctrl.play()
        }
        syncFromController(ctrl)
    }

    fun seekBy(deltaMs: Long) {
        val ctrl = mediaController ?: return
        val dur = resolveDuration(ctrl, _uiState.value.durationMs)
        val target = if (dur > 0L) {
            (ctrl.currentPosition + deltaMs).coerceIn(0L, dur)
        } else {
            (ctrl.currentPosition + deltaMs).coerceAtLeast(0L)
        }
        ctrl.seekTo(target)
        _uiState.value = _uiState.value.copy(positionMs = target, durationMs = dur)
    }

    fun seekTo(targetMs: Long) {
        val ctrl = mediaController ?: return
        val dur = resolveDuration(ctrl, _uiState.value.durationMs)
        val clamped = if (dur > 0L) targetMs.coerceIn(0L, dur) else targetMs.coerceAtLeast(0L)
        ctrl.seekTo(clamped)
        _uiState.value = _uiState.value.copy(positionMs = clamped, durationMs = dur)
    }

    fun toggleExpanded() {
        _uiState.value = _uiState.value.copy(isExpanded = !_uiState.value.isExpanded)
    }

    fun pauseForClose() {
        mediaController?.pause()
    }

    private fun buildMediaItem(meta: ExternalAudioMetadata): MediaItem {
        val libraryTrack = meta.libraryTrack
        if (libraryTrack != null) {
            val mediaArtUri = if (!libraryTrack.albumArtUri.isNullOrBlank()) {
                TrackArtworkFetcher.registerTrackArtUri(libraryTrack.id, libraryTrack.albumArtUri)
                TrackArtworkFetcher.buildContentUri(context.packageName, libraryTrack.id)
            } else {
                null
            }
            return MediaItem.Builder()
                .setMediaId(libraryTrack.id.toString())
                .setUri(meta.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(meta.title)
                        .setArtist(meta.artist)
                        .setAlbumTitle(meta.album)
                        .setArtworkUri(mediaArtUri)
                        .build()
                )
                .build()
        }

        val extras = Bundle().apply {
            putString(QuickPlayerContract.EXTRA_EXTERNAL_URI, meta.uri.toString())
            meta.codec?.let { putString(QuickPlayerContract.EXTRA_EXTERNAL_FORMAT, it) }
            putInt(QuickPlayerContract.EXTRA_EXTERNAL_SAMPLE_RATE, meta.sampleRateHz)
            putInt(QuickPlayerContract.EXTRA_EXTERNAL_BIT_DEPTH, meta.bitDepth)
            putInt(QuickPlayerContract.EXTRA_EXTERNAL_BITRATE, meta.bitrateKbps)
            putLong(QuickPlayerContract.EXTRA_EXTERNAL_DURATION_MS, meta.durationMs)
            putLong(QuickPlayerContract.EXTRA_EXTERNAL_FILE_SIZE, meta.fileSizeBytes)
            meta.albumArtUri?.let { putString(QuickPlayerContract.EXTRA_EXTERNAL_ART_URI, it) }
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(meta.title)
            .setArtist(meta.artist)
            .setAlbumTitle(meta.album)
            .setExtras(extras)
        meta.notificationArtworkBytes?.let { bytes ->
            metadataBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        return MediaItem.Builder()
            .setMediaId("${QuickPlayerContract.EXTERNAL_MEDIA_ID_PREFIX}${meta.uri}")
            .setUri(meta.uri)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    override fun onCleared() {
        loadJob?.cancel()
        pollJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onCleared()
    }
}
