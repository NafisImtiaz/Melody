package com.melody.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.melody.app.MainActivity
import com.melody.app.R
import com.melody.app.data.scanner.TrackArtworkFetcher
import com.melody.app.ui.metro.NowPlayingControlStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object MelodyWidgetRenderer {

    private const val MAX_ARTWORK_PX = 320
    private const val MAX_ARTWORK_STREAM_BYTES = 16 * 1024 * 1024

    private const val REQ_LAUNCH_HOME = 4101
    private const val REQ_LAUNCH_NOW_PLAYING = 4102
    private const val REQ_ACTION_PLAY_PAUSE = 4111
    private const val REQ_ACTION_PREV = 4112
    private const val REQ_ACTION_NEXT = 4113

    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_SCRIM_SUBTITLE = 0xCCFFFFFF.toInt()

    private val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateMutex = Mutex()

    private val artCacheLock = Any()
    private var cachedArtKey: String? = null
    private var cachedArtBitmap: Bitmap? = null

    fun hasAnyPlacedWidgets(context: Context): Boolean {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        return manager.getAppWidgetIds(ComponentName(appContext, ClassicLiveTileSmallWidgetProvider::class.java)).isNotEmpty() ||
            manager.getAppWidgetIds(ComponentName(appContext, ClassicLiveTileWideWidgetProvider::class.java)).isNotEmpty() ||
            manager.getAppWidgetIds(ComponentName(appContext, MinimalStripWidgetProvider::class.java)).isNotEmpty()
    }

    fun updateAllWidgetsAsync(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyPlacedWidgets(appContext)) return
        renderScope.launch {
            updateAllWidgetsNow(appContext)
        }
    }

    suspend fun updateAllWidgetsNow(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val smallIds = manager.getAppWidgetIds(ComponentName(appContext, ClassicLiveTileSmallWidgetProvider::class.java))
        val wideIds = manager.getAppWidgetIds(ComponentName(appContext, ClassicLiveTileWideWidgetProvider::class.java))
        val stripIds = manager.getAppWidgetIds(ComponentName(appContext, MinimalStripWidgetProvider::class.java))

        if (smallIds.isEmpty() && wideIds.isEmpty() && stripIds.isEmpty()) {
            return@withContext
        }

        updateMutex.withLock {
            val state = MelodyWidgetStateStore.load(appContext)
            val isSystemDark = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val palette = MelodyWidgetFormatting.resolveWidgetPalette(
                themeMode = state.themeMode,
                amoledPureBlack = state.amoledPureBlack,
                accentArgb = state.accentArgb,
                isSystemDark = isSystemDark
            )
            val artworkBitmap = if (state.hasTrack) {
                loadCachedArtworkBitmap(appContext, state.albumArtUri, state.trackId)
            } else {
                null
            }

            if (smallIds.isNotEmpty()) {
                val views = buildClassicSmallViews(appContext, state, palette, artworkBitmap)
                manager.updateAppWidget(smallIds, views)
            }
            if (wideIds.isNotEmpty()) {
                val views = buildClassicWideViews(appContext, state, palette, artworkBitmap)
                manager.updateAppWidget(wideIds, views)
            }
            if (stripIds.isNotEmpty()) {
                val views = buildMinimalStripViews(appContext, state, palette, artworkBitmap)
                manager.updateAppWidget(stripIds, views)
            }
        }
    }

    private fun buildClassicSmallViews(
        context: Context,
        state: MelodyWidgetState,
        palette: WidgetPalette,
        artworkBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_classic_small)
        if (state.hasTrack) {
            views.setInt(R.id.widget_root, "setBackgroundColor", palette.backgroundArgb)
            views.setViewVisibility(R.id.classic_small_active_container, View.VISIBLE)
            views.setViewVisibility(R.id.classic_small_idle_container, View.GONE)
            views.setInt(R.id.classic_small_active_container, "setBackgroundColor", Color.TRANSPARENT)

            bindArtwork(views, artworkBitmap, palette.onBackgroundMutedArgb)

            views.setTextViewText(R.id.widget_title, state.title.ifBlank { "melody" })
            views.setTextViewText(R.id.widget_artist, state.artist.ifBlank { "Unknown Artist" })
            views.setTextColor(R.id.widget_title, COLOR_WHITE)
            views.setTextColor(R.id.widget_artist, COLOR_SCRIM_SUBTITLE)

            val playPauseRes = resolvePlayPauseIcon(state.controlStyle, state.isPlaying)
            views.setImageViewResource(R.id.widget_btn_play_pause, playPauseRes)
            views.setInt(R.id.widget_btn_play_pause, "setColorFilter", COLOR_WHITE)
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                createActionPendingIntent(context, MelodyWidgetContract.ACTION_PLAY_PAUSE, REQ_ACTION_PLAY_PAUSE)
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                createLaunchPendingIntent(context, MelodyWidgetContract.WIDGET_DEST_NOW_PLAYING, REQ_LAUNCH_NOW_PLAYING)
            )
        } else {
            views.setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
            views.setViewVisibility(R.id.classic_small_active_container, View.GONE)
            views.setViewVisibility(R.id.classic_small_idle_container, View.VISIBLE)
            views.setInt(
                R.id.classic_small_idle_container,
                "setBackgroundColor",
                MelodyWidgetFormatting.applyBackgroundOpacity(palette.accentArgb)
            )
            views.setTextColor(R.id.classic_small_idle_eyebrow, palette.onAccentMutedArgb)
            views.setInt(R.id.classic_small_idle_icon, "setColorFilter", palette.onAccentArgb)
            views.setTextColor(R.id.classic_small_idle_subtitle, palette.onAccentArgb)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                createLaunchPendingIntent(context, MelodyWidgetContract.WIDGET_DEST_HOME, REQ_LAUNCH_HOME)
            )
        }
        return views
    }

    private fun buildClassicWideViews(
        context: Context,
        state: MelodyWidgetState,
        palette: WidgetPalette,
        artworkBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_classic_wide)
        views.setInt(R.id.widget_root, "setBackgroundColor", palette.backgroundArgb)
        views.setInt(R.id.widget_art_container, "setBackgroundColor", palette.surfaceElevatedArgb)
        views.setInt(R.id.widget_accent_bar, "setBackgroundColor", palette.accentArgb)

        bindArtwork(views, artworkBitmap, palette.onBackgroundMutedArgb)

        views.setTextViewText(R.id.widget_eyebrow, if (state.hasTrack) "NOW PLAYING" else "MELODY")
        views.setTextColor(R.id.widget_eyebrow, palette.accentArgb)

        val durationText = if (state.hasTrack) MelodyWidgetFormatting.formatWidgetDuration(state.durationMs) else ""
        if (durationText.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_duration, View.VISIBLE)
            views.setTextViewText(R.id.widget_duration, durationText)
            views.setTextColor(R.id.widget_duration, palette.onBackgroundMutedArgb)
        } else {
            views.setViewVisibility(R.id.widget_duration, View.GONE)
        }

        views.setTextViewText(R.id.widget_title, if (state.hasTrack) state.title.ifBlank { "melody" } else "melody")
        views.setTextViewText(
            R.id.widget_artist,
            if (state.hasTrack) state.artist.ifBlank { "Unknown Artist" } else "tap to play"
        )
        views.setTextColor(R.id.widget_title, palette.onBackgroundArgb)
        views.setTextColor(R.id.widget_artist, palette.onBackgroundMutedArgb)

        bindTransportControls(context, views, state, palette)
        bindBodyLaunch(context, views, state)
        return views
    }

    private fun buildMinimalStripViews(
        context: Context,
        state: MelodyWidgetState,
        palette: WidgetPalette,
        artworkBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_minimal_strip)
        views.setInt(R.id.widget_root, "setBackgroundColor", palette.backgroundArgb)
        views.setInt(R.id.widget_accent_bar, "setBackgroundColor", palette.accentArgb)
        views.setInt(R.id.widget_art_container, "setBackgroundColor", palette.surfaceElevatedArgb)

        bindArtwork(views, artworkBitmap, palette.onBackgroundMutedArgb)

        views.setTextViewText(R.id.widget_title, if (state.hasTrack) state.title.ifBlank { "melody" } else "melody")
        views.setTextViewText(
            R.id.widget_artist,
            if (state.hasTrack) state.artist.ifBlank { "Unknown Artist" } else "tap to play"
        )
        views.setTextColor(R.id.widget_title, palette.onBackgroundArgb)
        views.setTextColor(R.id.widget_artist, palette.onBackgroundMutedArgb)

        bindTransportControls(context, views, state, palette)
        bindBodyLaunch(context, views, state)
        return views
    }

    private fun bindArtwork(views: RemoteViews, bitmap: Bitmap?, placeholderTint: Int) {
        if (bitmap != null) {
            views.setViewVisibility(R.id.widget_art, View.VISIBLE)
            views.setViewVisibility(R.id.widget_art_placeholder, View.GONE)
            views.setImageViewBitmap(R.id.widget_art, bitmap)
        } else {
            views.setViewVisibility(R.id.widget_art, View.GONE)
            views.setViewVisibility(R.id.widget_art_placeholder, View.VISIBLE)
            views.setInt(R.id.widget_art_placeholder, "setColorFilter", placeholderTint)
        }
    }

    private fun bindTransportControls(
        context: Context,
        views: RemoteViews,
        state: MelodyWidgetState,
        palette: WidgetPalette
    ) {
        val isWp10 = state.controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10
        val prevRes = if (isWp10) R.drawable.ic_widget_wp10_prev else R.drawable.ic_widget_wp81_prev
        val playPauseRes = resolvePlayPauseIcon(state.controlStyle, state.isPlaying)
        val nextRes = if (isWp10) R.drawable.ic_widget_wp10_next else R.drawable.ic_widget_wp81_next
        val iconTint = if (state.hasTrack) palette.onBackgroundArgb else palette.onBackgroundMutedArgb

        views.setImageViewResource(R.id.widget_btn_prev, prevRes)
        views.setInt(R.id.widget_btn_prev, "setColorFilter", iconTint)
        views.setOnClickPendingIntent(
            R.id.widget_btn_prev,
            if (state.hasTrack) {
                createActionPendingIntent(context, MelodyWidgetContract.ACTION_PREV, REQ_ACTION_PREV)
            } else {
                createLaunchPendingIntent(context, MelodyWidgetContract.WIDGET_DEST_HOME, REQ_LAUNCH_HOME)
            }
        )

        views.setImageViewResource(R.id.widget_btn_play_pause, playPauseRes)
        views.setInt(R.id.widget_btn_play_pause, "setColorFilter", iconTint)
        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            if (state.hasTrack) {
                createActionPendingIntent(context, MelodyWidgetContract.ACTION_PLAY_PAUSE, REQ_ACTION_PLAY_PAUSE)
            } else {
                createLaunchPendingIntent(context, MelodyWidgetContract.WIDGET_DEST_HOME, REQ_LAUNCH_HOME)
            }
        )

        views.setImageViewResource(R.id.widget_btn_next, nextRes)
        views.setInt(R.id.widget_btn_next, "setColorFilter", iconTint)
        views.setOnClickPendingIntent(
            R.id.widget_btn_next,
            if (state.hasTrack) {
                createActionPendingIntent(context, MelodyWidgetContract.ACTION_NEXT, REQ_ACTION_NEXT)
            } else {
                createLaunchPendingIntent(context, MelodyWidgetContract.WIDGET_DEST_HOME, REQ_LAUNCH_HOME)
            }
        )
    }

    private fun bindBodyLaunch(context: Context, views: RemoteViews, state: MelodyWidgetState) {
        val dest = if (state.hasTrack) {
            MelodyWidgetContract.WIDGET_DEST_NOW_PLAYING
        } else {
            MelodyWidgetContract.WIDGET_DEST_HOME
        }
        val reqCode = if (state.hasTrack) REQ_LAUNCH_NOW_PLAYING else REQ_LAUNCH_HOME
        views.setOnClickPendingIntent(R.id.widget_root, createLaunchPendingIntent(context, dest, reqCode))
    }

    private fun resolvePlayPauseIcon(style: NowPlayingControlStyle, isPlaying: Boolean): Int {
        return if (style == NowPlayingControlStyle.WINDOWS_PHONE_10) {
            if (isPlaying) R.drawable.ic_widget_wp10_pause else R.drawable.ic_widget_wp10_play
        } else {
            if (isPlaying) R.drawable.ic_widget_wp81_pause else R.drawable.ic_widget_wp81_play
        }
    }

    private fun createLaunchPendingIntent(
        context: Context,
        destination: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.melody.app.widget.LAUNCH_$destination"
            putExtra(MelodyWidgetContract.EXTRA_WIDGET_DESTINATION, destination)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createActionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MelodyWidgetActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadCachedArtworkBitmap(
        context: Context,
        artUriString: String?,
        trackId: Long
    ): Bitmap? {
        val cacheKey = artUriString?.takeIf { it.isNotBlank() }
            ?: if (trackId > 0L) "track:$trackId" else return null

        synchronized(artCacheLock) {
            if (cachedArtKey == cacheKey) {
                val existing = cachedArtBitmap
                if (existing != null && !existing.isRecycled) {
                    return existing
                }
            }
        }

        val bytes = resolveArtworkBytes(context, artUriString, trackId)
        val decoded = bytes?.let { decodeDownsampledRgb565(it, MAX_ARTWORK_PX) }

        synchronized(artCacheLock) {
            cachedArtKey = cacheKey
            cachedArtBitmap = decoded
        }
        return decoded
    }

    private fun resolveArtworkBytes(
        context: Context,
        artUriString: String?,
        trackId: Long
    ): ByteArray? {
        if (!artUriString.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(artUriString) }.getOrNull()
            if (uri != null) {
                if (uri.scheme == TrackArtworkFetcher.SCHEME) {
                    TrackArtworkFetcher.resolveArtworkBytes(context, uri)?.let { return it }
                } else {
                    val providerTrackId = TrackArtworkFetcher.parseTrackIdFromContentUri(context.packageName, uri)
                    if (providerTrackId != null) {
                        TrackArtworkFetcher.resolveTrackArtworkBytes(context, providerTrackId)?.let { return it }
                    } else {
                        readStreamBytes(context, uri)?.let { return it }
                    }
                }
            }
        }
        if (trackId > 0L) {
            return TrackArtworkFetcher.resolveTrackArtworkBytes(context, trackId)
        }
        return null
    }

    private fun readStreamBytes(context: Context, uri: Uri): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ARTWORK_STREAM_BYTES) return@use null
                    out.write(buf, 0, read)
                }
                out.toByteArray().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun decodeDownsampledRgb565(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        var longest = maxOf(srcW, srcH)
        while (longest / 2 >= maxDimensionPx) {
            sampleSize *= 2
            longest /= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        val curW = decoded.width
        val curH = decoded.height
        val curMax = maxOf(curW, curH)
        if (curMax <= maxDimensionPx) {
            return decoded
        }

        val scale = maxDimensionPx.toFloat() / curMax.toFloat()
        val targetW = (curW * scale).toInt().coerceAtLeast(1)
        val targetH = (curH * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return if (scaled.config != Bitmap.Config.RGB_565) {
            val rgb565 = scaled.copy(Bitmap.Config.RGB_565, false)
            if (rgb565 != null) {
                scaled.recycle()
                rgb565
            } else {
                scaled
            }
        } else {
            scaled
        }
    }
}
