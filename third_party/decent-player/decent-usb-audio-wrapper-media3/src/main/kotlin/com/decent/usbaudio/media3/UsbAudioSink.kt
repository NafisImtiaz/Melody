package com.decent.usbaudio.media3

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.decent.usbaudio.NativeAudioEngine
import com.decent.usbaudio.UsbAudioDevice
import com.decent.usbaudio.UsbAudioStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * ExoPlayer [androidx.media3.exoplayer.audio.AudioSink] that sends PCM directly
 * to a USB Audio Class 2.0 DAC via isochronous transfers, bypassing the entire
 * Android audio stack (AudioFlinger, AudioTrack, AAudio).
 *
 * The delegate [DefaultAudioSink] is kept alive (muted) for ExoPlayer's clock
 * and position tracking. Audio data is routed to the USB DAC via a dedicated
 * streaming thread with a producer-consumer queue, decoupling USB timing from
 * the delegate's AudioTrack timing.
 *
 * @param delegate  The [DefaultAudioSink] owned by the ExoPlayer renderer.
 * @param context   Application context for USB device detection and audio routing.
 * @param config    Configuration options (default: bit-perfect enabled, route to speaker).
 */
@OptIn(UnstableApi::class)
class UsbAudioSink(
    private val delegate: AudioSink,
    private val context: Context,
    private val config: UsbAudioSinkConfig = UsbAudioSinkConfig(),
    private val isDirectUsbEnabled: () -> Boolean = { config.bitPerfectEnabled },
    private val allowNativeEngine: () -> Boolean = { true },
    private val onDirectUsbStateChanged: ((Boolean, Int, Int, Int) -> Unit)? = null,
    private val digitalGainProvider: () -> Double = { 1.0 },
    private val isDopActiveProvider: () -> Boolean = { false }
) : ForwardingAudioSink(delegate) {

    val isDirectUsbActive: Boolean
        get() = isDirectUsbEnabled() && usbAudioStream?.isAlive == true

    fun hasActiveUsbConnection(): Boolean = usbAudioDevice.getActiveDeviceId() != null

    fun activeUsbDeviceId(): Int? = usbAudioDevice.getActiveDeviceId()

    fun queryAttachedDeviceInfo(): com.decent.usbaudio.UsbAudioDeviceInfo? {
        usbAudioDevice.getCachedDeviceInfo()?.let { return it }
        val usbDevice = usbAudioDevice.findUsbAudioDevice() ?: return null
        if (!usbAudioDevice.hasPermission(usbDevice)) return null
        return usbAudioDevice.openDevice(usbDevice)
    }

    fun shutdownUsbStream() {
        releaseUsbStream()
    }

    fun disconnectAndReleaseToKernel() {
        isPlaying = false
        releaseUsbStream()
        usbAudioDevice.disconnectAndReleaseToKernel()
        pcmResampler = null
        currentInputSampleRate = 0
        currentSampleRate = 0
        currentChannelCount = 0
    }

    /** Source file bit depth (16, 24, 32). Auto-detected from NativeAudioEngine. */
    @Volatile
    private var trackBitDepth: Int = 0

    /** True when the native engine is running. Read by [NativeEngineAwareLoadControl]
     *  to stop ExoPlayer from loading data (prevents SD card I/O contention).
     *  Temporarily set to false during seek to allow one post-seek load. */
    @Volatile
    var isNativeEngineActive: Boolean = false
        private set

    /** Monotonic counter incremented on track transitions to guard stale main-looper posts. */
    @Volatile
    private var currentTrackGeneration: Long = 0L

    /** File path of the current track. Set internally by [PlayerIntegrationListener]
     *  from the MediaItem URI. When non-null and pointing to a FLAC file, the native
     *  audio engine is used. For HTTP URIs, this is null (ExoPlayer pipeline fallback). */
    @Volatile
    private var currentTrackPath: String? = null

    /** Clean up a finished native engine and apply deferred USB config.
     *  @return true if an engine was cleaned up (caller should restart playback). */
    private fun cleanupFinishedEngine(): Boolean {
        var finishedEngine: NativeAudioEngine? = null
        var applyDeferred = false
        var dRate = 0
        var dCh = 0
        var dEnc = 0
        synchronized(engineLock) {
            val engine = nativeEngine
            if (engine != null && !engine.isRunning) {
                finishedEngine = engine
                nativeEngine = null
                isNativeEngineActive = false
                activeEnginePath = null
                windowOffsetUs = -1L
                usbStartMediaTimeNeedsInit = true
                if (hasDeferredConfig) {
                    applyDeferred = true
                    dRate = deferredRate
                    dCh = deferredChannels
                    dEnc = deferredEncoding
                    hasDeferredConfig = false
                }
            }
        }
        val toDestroy = finishedEngine ?: return false
        toDestroy.destroy()
        Log.i(TAG, "cleanupFinishedEngine: old engine cleared")

        // Apply deferred USB reconfiguration outside engineLock (blocking USB I/O)
        if (applyDeferred) {
            Log.i(TAG, "cleanupFinishedEngine: applying deferred config rate=$dRate")
            configureUsbBitPerfect(dRate, dCh, dEnc)
        }
        return true
    }

    /** Creates a native engine if the USB stream is ready and no engine exists.
     *  Replaces the streaming thread fallback if one was set up due to rate mismatch. */
    private fun createEngineIfNeeded() {
        val stream = usbAudioStream
        if (stream == null || !stream.isAlive) return

        var deadEngine: NativeAudioEngine? = null
        val shouldStart = synchronized(engineLock) {
            val current = nativeEngine
            if (current?.isRunning == true) return@synchronized false
            if (current != null) {
                deadEngine = current
                nativeEngine = null
                isNativeEngineActive = false
                activeEnginePath = null
            }
            windowOffsetUs = -1L
            usbStartMediaTimeNeedsInit = true
            true
        }
        deadEngine?.destroy()
        if (!shouldStart) return

        startNativeEngineIfFlac(stream)
        // Engine starts paused with engineNeedsInitialSeek = true.
        // Temporarily unblock LoadControl so ExoPlayer sends at least one
        // handleBuffer — needed to capture presentationTimeUs and seek.
        // Without this, the LoadControl blocks immediately and the engine
        // stays paused forever (HTTP→local transition race).
        if (nativeEngine != null) {
            isNativeEngineActive = false
        }
        Log.i(TAG, "createEngineIfNeeded: engine=${nativeEngine != null}")
    }

    @Volatile private var usbAudioStream: UsbAudioStream? = null
    private val usbAudioDevice = UsbAudioDevice.getInstance(context)
    @Volatile private var usbStreamingThread: UsbStreamingThread? = null
    @Volatile private var nativeEngine: NativeAudioEngine? = null
    private val engineLock = Any()

    @Volatile private var currentEncoding: Int = C.ENCODING_PCM_16BIT
    @Volatile private var currentInputSampleRate: Int = 0
    @Volatile private var currentSampleRate: Int = 0
    @Volatile private var currentChannelCount: Int = 0
    @Volatile private var pcmResampler: SincPcmResampler? = null
    private var pendingVolume: Float = 1f
    private var delegateMuted: Boolean = false
    private var handleBufferCallCount: Long = 0

    /**
     * Media timeline offset captured from the first buffer's presentationTimeUs
     * after each flush/init. Maps framesWritten=0 to the correct song position.
     * DefaultAudioSink calls this startMediaTimeUs internally.
     */
    @Volatile private var usbStartMediaTimeUs: Long = 0L
    @Volatile private var usbStartFramesBaseline: Long = 0L
    @Volatile private var usbStartMediaTimeNeedsInit: Boolean = true
    @Volatile private var handledEndOfStream: Boolean = false

    /** ExoPlayer's window offset, captured once per track. Never reset by flush.
     *  Used to convert between ExoPlayer timeline and FLAC absolute position. */
    @Volatile private var windowOffsetUs: Long = -1L

    /** True when the engine was just created and needs its first seek from handleBuffer.
     *  Prevents play() from resuming the engine before the correct position is known. */
    @Volatile private var engineNeedsInitialSeek: Boolean = false

    /** Path of the file the current native engine is decoding. Used to detect track changes. */
    @Volatile private var activeEnginePath: String? = null


    /** Max queue entries before returning false for backpressure (paces ExoPlayer).
     *  Pause responsiveness is handled by pauseStreaming(), not queue size. */
    private val QUEUE_BACKPRESSURE_THRESHOLD = 192

    /** Tracks ExoPlayer's play/pause state so seek-while-paused doesn't auto-resume. */
    @Volatile private var isPlaying = false

    /** Deferred USB reconfiguration — applied after engine finishes playing. */
    @Volatile private var deferredRate: Int = 0
    @Volatile private var deferredChannels: Int = 0
    @Volatile private var deferredEncoding: Int = 0
    @Volatile private var hasDeferredConfig: Boolean = false


    private fun currentBytesPerSecond(): Long {
        val sr = currentSampleRate.coerceAtLeast(8000).toLong()
        val ch = currentChannelCount.coerceAtLeast(1).toLong()
        val bps = if (pcmResampler != null || currentEncoding == C.ENCODING_PCM_FLOAT) {
            4L
        } else {
            PcmUtils.bytesPerSample(currentEncoding).coerceAtLeast(2).toLong()
        }
        return sr * ch * bps
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        handledEndOfStream = false
        val enc = inputFormat.pcmEncoding
        if (enc != Format.NO_VALUE) currentEncoding = enc

        // If native engine is still playing the SAME track AND the rate didn't change,
        // don't touch it. This happens when ExoPlayer pre-buffers the next track ~10s
        // before EOF. But if the track or rate changed, destroy and reconfigure.
        var oldEngine: NativeAudioEngine? = null
        var keepRunningEngine = false
        synchronized(engineLock) {
            val runningEngine = nativeEngine
            if (runningEngine?.isRunning == true) {
                val trackChanged = currentTrackPath != activeEnginePath
                if (!trackChanged) {
                    if (inputFormat.sampleRate != currentSampleRate || inputFormat.channelCount != currentChannelCount) {
                        deferredRate = inputFormat.sampleRate
                        deferredChannels = inputFormat.channelCount
                        deferredEncoding = enc
                        hasDeferredConfig = true
                        Log.i(TAG, "configure: engine running, pre-buffer — deferred rate=${inputFormat.sampleRate}")
                    } else {
                        Log.i(TAG, "configure: engine running, same rate — keeping alive")
                    }
                    keepRunningEngine = true
                } else {
                    Log.i(TAG, "configure: track changed, destroying engine")
                }
            }
            if (!keepRunningEngine && runningEngine != null) {
                oldEngine = runningEngine
                nativeEngine = null
                isNativeEngineActive = false
                activeEnginePath = null
                currentTrackGeneration++
            }
        }
        if (keepRunningEngine) {
            super.configure(inputFormat, specifiedBufferSize, outputChannels)
            muteDelegateIfNeeded()
            return
        }
        // Track changed or engine finished — destroy old engine outside engineLock
        if (oldEngine != null) {
            oldEngine!!.stop()
            oldEngine!!.destroy()
            Log.i(TAG, "configure: destroyed old engine")
        }

        handleBufferCallCount = 0
        val sr = inputFormat.sampleRate.takeIf { it > 0 }
        val ch = inputFormat.channelCount.takeIf { it > 0 }

        Log.i(TAG, "configure: pcmEncoding=${when(enc) {
            C.ENCODING_PCM_FLOAT -> "FLOAT"; C.ENCODING_PCM_16BIT -> "16BIT"
            C.ENCODING_PCM_24BIT -> "24BIT"; C.ENCODING_PCM_32BIT -> "32BIT"
            else -> "UNKNOWN($enc)"
        }} rate=${inputFormat.sampleRate} ch=${inputFormat.channelCount}")

        if (isDirectUsbEnabled() && sr != null && ch != null) {
            val device = usbAudioDevice.findUsbAudioDevice()
            if (device != null && usbAudioDevice.hasPermission(device)) {
                if (configureUsbBitPerfect(sr, ch, enc)) {
                    windowOffsetUs = -1L
                    usbStartMediaTimeNeedsInit = true
                    if (config.forceRouteToSpeaker) forceMediaToSpeaker()
                    super.configure(inputFormat, specifiedBufferSize, outputChannels)
                    muteDelegateIfNeeded()
                    Log.i(TAG, "Delegate configured (muted, routed to speaker)")
                    return
                } else {
                    Log.w(TAG, "USB bit-perfect configuration failed — falling back to delegate")
                    clearForcedRouting()
                    unmuteDelegateIfNeeded()
                }
            } else if (device != null) {
                Log.w(TAG, "USB DAC found but no permission")
                clearForcedRouting()
                unmuteDelegateIfNeeded()
            }
        }

        super.configure(inputFormat, specifiedBufferSize, outputChannels)

        if (usbAudioStream != null && !isDirectUsbEnabled()) {
            releaseUsbStream()
        }
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        val stream = usbAudioStream
        if (isDirectUsbEnabled() && stream?.isAlive == true) {
            muteDelegateIfNeeded()

            // Fallback engine creation: if no engine and no streaming thread,
            // try creating one now (path and USB rate should both be correct by this point)
            if (nativeEngine == null && usbStreamingThread == null) {
                startNativeEngineIfFlac(stream)
                // Engine starts paused. The usbStartMediaTimeNeedsInit block below
                // will capture presentationTimeUs and seek to the correct position.
            }

            // Capture media timeline offset from first buffer (needed for position tracking)
            if (usbStartMediaTimeNeedsInit) {
                usbStartMediaTimeUs = maxOf(0L, presentationTimeUs)
                usbStartFramesBaseline = stream.framesWritten
                usbStartMediaTimeNeedsInit = false
                // Save window offset once per track (not reset by flush/seek).
                // windowOffset = ExoPlayer timeline position of track start (position 0).
                // On fresh start: initialPlayerPosition=0 → offset = pts (correct).
                // On restore at 158s: initialPlayerPosition=158s → offset = pts - 158s (correct).
                if (windowOffsetUs < 0) {
                    windowOffsetUs = presentationTimeUs - initialPlayerPositionUs
                }
                Log.i(TAG, "startMediaTimeUs=$usbStartMediaTimeUs windowOffset=$windowOffsetUs initialPos=${initialPlayerPositionUs / 1000}ms")

                // After a flush (seek) or initial start, seek the native engine
                // to the correct position and resume it.
                val engine = nativeEngine
                if (engine != null && windowOffsetUs >= 0) {
                    val flacPositionUs = presentationTimeUs - windowOffsetUs
                    if (flacPositionUs >= 0) {
                        engine.seek(flacPositionUs)
                        if (isPlaying) engine.resume()
                        engineNeedsInitialSeek = false
                        Log.i(TAG, "Native engine seek to ${flacPositionUs / 1_000_000}s (playing=$isPlaying)")
                    }
                }
                // Re-block LoadControl now that we have the position.
                // flush() temporarily unblocked it to allow this handleBuffer call.
                if (nativeEngine?.isRunning == true) {
                    isNativeEngineActive = true
                }
            }

            // Native FLAC engine handles decode+USB directly — ignore ExoPlayer data.
            val engine = nativeEngine
            if (engine != null) {
                if (engine.isRunning) {
                    buffer.position(buffer.limit())
                    return true
                }
                // Engine finished playing — clean up for next track.
                // Lazy creation at the top of handleBuffer will create a new engine
                // with the correct currentTrackPath on the next call.
                val claimed = synchronized(engineLock) {
                    if (nativeEngine === engine) {
                        nativeEngine = null
                        isNativeEngineActive = false
                        activeEnginePath = null
                        windowOffsetUs = -1L
                        usbStartMediaTimeNeedsInit = true
                        true
                    } else {
                        false
                    }
                }
                if (claimed) {
                    Log.i(TAG, "Native engine finished — cleaning up for next track")
                    engine.destroy()
                }
                // Return true for this buffer — next handleBuffer will create new engine
                buffer.position(buffer.limit())
                return true
            }

            val thread = usbStreamingThread ?: return false

            // Backpressure: if queue is full (~300ms headroom), tell ExoPlayer to retry later.
            if (thread.isQueueFull(currentBytesPerSecond())) {
                return false
            }

            handleBufferCallCount++
            val snapshot: ByteBuffer = buffer.slice().order(buffer.order())

            val resampler = pcmResampler
            if (resampler != null) {
                val s32Bytes = resampler.processToInt32Le(snapshot, currentEncoding)
                if (s32Bytes.isNotEmpty()) {
                    if (handleBufferCallCount <= 3) {
                        Log.i(TAG, "handleBuffer #$handleBufferCallCount: RESAMPLED ${currentInputSampleRate}Hz->${currentSampleRate}Hz S32_LE bytes=${s32Bytes.size}")
                    }
                    thread.enqueueRaw(s32Bytes, C.ENCODING_PCM_32BIT)
                }
            } else if (currentEncoding == C.ENCODING_PCM_FLOAT) {
                val s32Bytes = DirectUsbPcmConverter.float32BufferToInt32Le(snapshot)
                if (s32Bytes.isNotEmpty()) {
                    if (handleBufferCallCount <= 3) {
                        Log.i(TAG, "handleBuffer #$handleBufferCallCount: FLOAT->S32_LE bytes=${s32Bytes.size}")
                    }
                    thread.enqueueRaw(s32Bytes, C.ENCODING_PCM_32BIT)
                }
            } else {
                val remaining = snapshot.remaining()
                if (remaining > 0) {
                    val rawBytes = ByteArray(remaining)
                    snapshot.get(rawBytes)
                    if (handleBufferCallCount <= 3) {
                        val bps = PcmUtils.bytesPerSample(currentEncoding)
                        Log.i(TAG, "handleBuffer #$handleBufferCallCount: RAW ${bps*8}bit bytes=$remaining")
                    }
                    thread.enqueueRaw(rawBytes, currentEncoding)
                }
            }

            // Advance buffer and return true — no delegate dependency.
            buffer.position(buffer.limit())
            return true
        }

        unmuteDelegateIfNeeded()
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    // ── Position tracking via USB framesWritten ────────────────────────

    private var posLogCount = 0L

    @Volatile
    private var engineEndNotified = false

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        if (isDirectUsbEnabled()) {
            val stream = usbAudioStream
            val streamAlive = stream?.isAlive == true
            val engine = nativeEngine
            val engineCreated = engine?.isCreated == true

            if (++posLogCount % 500 == 1L) {
                Log.i(TAG, "getPositionUs: streamAlive=$streamAlive engine=$engineCreated " +
                        "running=${engine?.isRunning} window=$windowOffsetUs enginePos=${engine?.getPositionUs()}")
            }

            // Detect engine finished — advance to next track internally.
            // ExoPlayer's renderer never reaches outputStreamEnded because
            // LoadControl blocked loading, so we skip externally via the Player ref.
            if (engine != null && !engine.isRunning && !engineEndNotified) {
                engineEndNotified = true
                val expectedGeneration = currentTrackGeneration
                Log.i(TAG, "Engine finished — advancing to next track (gen=$expectedGeneration)")
                val p = attachedPlayer
                if (p != null) {
                    Handler(Looper.getMainLooper()).post {
                        if (attachedPlayer === p &&
                            currentTrackGeneration == expectedGeneration &&
                            nativeEngine === engine
                        ) {
                            if (p.hasNextMediaItem()) {
                                p.seekToNextMediaItem()
                            } else {
                                p.pause()
                            }
                        }
                    }
                }
            }

            // Native engine: absolute FLAC position + window offset
            if (streamAlive && engineCreated && windowOffsetUs >= 0) {
                return windowOffsetUs + engine!!.getPositionUs()
            }

            // ExoPlayer pipeline fallback: relative framesWritten (minus pre-roll/prior baseline) + startMediaTime
            if (streamAlive) {
                if (usbStartMediaTimeNeedsInit) return AudioSink.CURRENT_POSITION_NOT_SET
                val frames = ((stream?.framesWritten ?: 0L) - usbStartFramesBaseline).coerceAtLeast(0L)
                return if (currentSampleRate > 0) {
                    usbStartMediaTimeUs + frames * C.MICROS_PER_SECOND / currentSampleRate
                } else AudioSink.CURRENT_POSITION_NOT_SET
            }
        }
        return super.getCurrentPositionUs(sourceEnded)
    }

    override fun isEnded(): Boolean {
        if (isDirectUsbEnabled() && usbAudioStream?.isAlive == true) {
            val engine = nativeEngine
            // Engine still running → not ended
            if (engine != null) return !engine.isRunning
            return handledEndOfStream && !(usbStreamingThread?.hasPendingData() == true)
        }
        return super.isEnded()
    }

    override fun hasPendingData(): Boolean {
        if (isDirectUsbEnabled() && usbAudioStream?.isAlive == true) {
            if (nativeEngine?.isRunning == true) return true
            return usbStreamingThread?.hasPendingData() == true
        }
        return super.hasPendingData()
    }

    override fun playToEndOfStream() {
        handledEndOfStream = true
        if (!isDirectUsbEnabled() || usbAudioStream?.isAlive != true) {
            super.playToEndOfStream()
        }
    }

    override fun play() {
        super.play()
        isPlaying = true
        val resumed = if (!engineNeedsInitialSeek) { nativeEngine?.resume(); true } else false
        usbStreamingThread?.resumeStreaming()
        Log.i(TAG, "play() needsSeek=$engineNeedsInitialSeek resumed=$resumed")
    }

    override fun pause() {
        isPlaying = false
        if (!engineNeedsInitialSeek) nativeEngine?.pause()
        usbStreamingThread?.pauseStreaming()
        super.pause()
    }

    override fun setVolume(volume: Float) {
        pendingVolume = volume
        if (isDirectUsbEnabled() && usbAudioStream?.isAlive == true) {
            muteDelegateIfNeeded()
        } else {
            delegateMuted = false
            super.setVolume(volume)
        }
    }

    override fun flush() {
        super.flush()
        // Native engine handles its own flush/seek internally
        // ExoPlayer pipeline: flush queue + native stream
        usbStreamingThread?.flush()
        usbAudioStream?.flush()
        pcmResampler?.reset()
        usbStartMediaTimeNeedsInit = true
        handledEndOfStream = false
        // Temporarily unblock LoadControl so ExoPlayer loads at least one chunk
        // after seek. handleBuffer will re-block once it captures presentationTimeUs.
        // Without this, the LoadControl blocks ALL post-seek loading and the engine
        // never knows where to seek to.
        if (nativeEngine?.isRunning == true) {
            isNativeEngineActive = false
        }
    }

    override fun reset() {
        isPlaying = false
        handledEndOfStream = false
        super.reset()
        // USB stream survives reset — configure() manages its lifecycle.
        // ExoPlayer calls reset() frequently (track changes, seeks).
        // Killing USB here causes audio to briefly route to the speaker.
    }

    override fun release() {
        isPlaying = false
        releaseUsbStream()
        super.release()
    }

    // ── USB bit-perfect configuration ───────────────────────────────

    private fun configureUsbBitPerfect(inputSampleRate: Int, channelCount: Int, encoding: Int): Boolean {
        // NOTE: engine is NOT destroyed here. configure() returns early if engine
        // is still running. If we reach here, the engine is already dead or null.

        val usbDevice = usbAudioDevice.findUsbAudioDevice() ?: return false
        var deviceInfo = usbAudioDevice.openDevice(usbDevice)
        if (deviceInfo == null) {
            Log.e(TAG, "Failed to open USB device")
            return false
        }

        val targetRate = DirectUsbRateSelector.selectTargetRate(
            inputRateHz = inputSampleRate,
            dacSupportedRates = deviceInfo.supportedSampleRatesHz
        )
        val dopActive = isDopActiveProvider()
        if (dopActive && (targetRate != inputSampleRate || deviceInfo.bestBitDepth < 24)) {
            Log.w(
                TAG,
                "Rejecting Direct USB DoP: input=${inputSampleRate}Hz target=${targetRate}Hz " +
                    "bitDepth=${deviceInfo.bestBitDepth} supported=${deviceInfo.supportedSampleRatesHz} " +
                    "(DoP requires exact rate match & >=24-bit)"
            )
            pcmResampler = null
            return false
        }
        currentInputSampleRate = inputSampleRate
        if (targetRate != inputSampleRate) {
            val existing = pcmResampler
            if (existing == null ||
                existing.inputRateHz != inputSampleRate ||
                existing.outputRateHz != targetRate ||
                existing.channelCount != channelCount
            ) {
                pcmResampler = SincPcmResampler(inputSampleRate, targetRate, channelCount)
            } else {
                existing.reset()
            }
            Log.i(TAG, "DAC does not support ${inputSampleRate}Hz (supported=${deviceInfo.supportedSampleRatesHz}); resampling to ${targetRate}Hz S32_LE")
        } else {
            pcmResampler = null
        }

        // Cache check — avoid needless USB stream recreation when output USB rate & channels match
        if (targetRate == currentSampleRate && channelCount == currentChannelCount
            && usbAudioStream?.isAlive == true) {
            Log.d(TAG, "USB stream cached for rate=$targetRate ch=$channelCount — reusing")
            // Engine will be created lazily in handleBuffer when currentTrackPath is set
            return true
        }

        if (usbAudioStream != null) releaseUsbStream()

        // Always use the DAC's highest supported bit depth (standard practice).
        // Sources with lower bit depth are zero-padded in the LSBs.
        val bitDepth = deviceInfo.bestBitDepth
        val altSetting = deviceInfo.bestAltSetting
        Log.i(TAG, "Bit-perfect: source=${trackBitDepth}bit in=${inputSampleRate}Hz -> usb=${targetRate}Hz alt=$altSetting usb=${bitDepth}bit " +
                "clockSource=0x${deviceInfo.clockSourceId.toString(16)}")

        var stream = UsbAudioStream(
            fd = deviceInfo.fd,
            interfaceId = deviceInfo.interfaceId,
            endpointOut = deviceInfo.endpointOutAddress,
            endpointFeedback = deviceInfo.endpointFeedbackAddress,
            sampleRate = targetRate,
            channelCount = channelCount,
            bitDepth = bitDepth,
            maxPacketSize = deviceInfo.maxPacketSize
        )

        if (!stream.isReady) {
            Log.e(TAG, "USB stream creation failed")
            stream.release()
            return false
        }

        // ─── xHCI-verified transition sequence (from USB protocol analysis) ───
        //
        // 1. setAlt(0)       → xHCI Configure Endpoint (FREE old rings)
        // 2. SET_CUR          → write new sample rate to Clock Source
        // 3. GET_CUR          → verify clock accepted (CLOCK_VALID_CONTROL)
        // 4. setAlt(0) AGAIN  → defensive reset after clock change
        // 5. setAlt(N)        → xHCI Configure Endpoint (ALLOC new rings)
        // 6. wait ~47ms       → DAC PLL lock time
        // 7. start            → submit URBs

        // Step 1: setAlt(0) — FREE old ISO rings
        if (!usbAudioDevice.setAltSetting(0)) {
            Log.w(TAG, "setAlt(0) failed — stale fd, reopening device...")
            usbAudioDevice.closeDevice()
            stream.release()
            deviceInfo = usbAudioDevice.openDevice(usbDevice)
            if (deviceInfo == null) {
                Log.e(TAG, "Failed to reopen USB device")
                return false
            }
            stream = UsbAudioStream(
                fd = deviceInfo.fd,
                interfaceId = deviceInfo.interfaceId,
                endpointOut = deviceInfo.endpointOutAddress,
                endpointFeedback = deviceInfo.endpointFeedbackAddress,
                sampleRate = targetRate,
                channelCount = channelCount,
                bitDepth = bitDepth,
                maxPacketSize = deviceInfo.maxPacketSize
            )
            if (!stream.isReady) {
                Log.e(TAG, "USB stream recreation failed after reopen")
                stream.release()
                return false
            }
            Log.i(TAG, "Device reopened with fresh fd=${deviceInfo.fd}")
        }
        Log.i(TAG, "Step 1: setAlt(0) — old ISO ring freed")

        // Step 2: SET_CUR — write new sample rate
        usbAudioDevice.setSampleRate(targetRate)

        // Step 3: GET_CUR(CLOCK_VALID_CONTROL) — verify clock is locked
        val clockValid = usbAudioDevice.readClockValid()
        Log.i(TAG, "Step 2-3: SET_CUR=$targetRate, CLOCK_VALID=$clockValid")

        // Step 4: setAlt(0) AGAIN — defensive reset after clock change
        usbAudioDevice.setAltSetting(0)
        Log.i(TAG, "Step 4: setAlt(0) again — defensive reset")

        // Step 5: setAlt(N) — ALLOC new ISO rings
        val altResult = usbAudioDevice.setAltSetting(altSetting)
        Log.i(TAG, "Step 5: setAlt($altSetting): $altResult — new ISO ring allocated")

        // Step 6: wait ~47ms — DAC PLL lock time
        Thread.sleep(50)

        if (!stream.start()) {
            Log.e(TAG, "USB stream start failed")
            stream.release()
            return false
        }

        // Write ~240ms silent pre-roll on fresh stream/clock-switch only when actively playing,
        // so DACs with an analog anti-pop mute relay (e.g. CX31993) unmute before sample 0.
        if (isPlaying) {
            runCatching {
                val chunkFrames = (targetRate / 50).coerceAtLeast(1)
                val zeroChunk = ByteArray(chunkFrames * channelCount * 2)
                repeat(12) {
                    stream.writeRaw(zeroChunk, C.ENCODING_PCM_16BIT)
                }
            }
        }

        synchronized(engineLock) {
            usbAudioStream = stream
            currentSampleRate = targetRate
            currentChannelCount = channelCount
        }
        muteDelegateIfNeeded()
        onDirectUsbStateChanged?.invoke(true, targetRate, channelCount, bitDepth)

        // Try to create engine now (works for first track where onMediaItemTransition
        // fired before configure). For subsequent tracks, createEngineIfNeeded() in
        // onMediaItemTransition handles it (path is correct by then).
        startNativeEngineIfFlac(stream)

        Log.i(TAG, "USB bit-perfect stream ACTIVE: rate=$targetRate ch=$channelCount " +
                "bits=$bitDepth device=${deviceInfo.deviceName}")
        return true
    }

    /** Try to start a native FLAC engine. Falls back to ExoPlayer streaming thread. */
    private fun startNativeEngineIfFlac(stream: UsbAudioStream) {
        val oldThread = synchronized(engineLock) {
            if (nativeEngine != null || usbAudioStream !== stream) return
            val t = usbStreamingThread
            usbStreamingThread = null
            t
        }
        // Stop existing streaming thread outside engineLock (blocks on join)
        oldThread?.stop()

        val path = currentTrackPath
        if (pcmResampler == null && allowNativeEngine() && path != null && path.lowercase().endsWith(".flac")) {
            val engine = NativeAudioEngine()
            var started = false
            try {
                val fd = android.os.ParcelFileDescriptor.open(
                    File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY
                )
                val created = try {
                    engine.createFromFd(fd.fd, stream.nativeHandle)
                } finally {
                    fd.close()
                }
                if (created && engine.start()) {
                    // Verify FLAC sample rate matches USB stream — prevents distortion
                    // when ExoPlayer's queue and onMediaItemTransition disagree about
                    // which track is playing (e.g., cross-album Recently Played lists).
                    if (engine.getSampleRate() != currentSampleRate) {
                        Log.w(TAG, "Rate mismatch: FLAC=${engine.getSampleRate()} USB=$currentSampleRate" +
                                " — falling back to ExoPlayer pipeline")
                        engine.stop()
                    } else {
                        // Start paused — will resume in handleBuffer after capturing
                        // the correct seek position from ExoPlayer's presentationTimeUs.
                        engine.pause()
                        val installed = synchronized(engineLock) {
                            if (usbAudioStream === stream && nativeEngine == null) {
                                nativeEngine = engine
                                isNativeEngineActive = true
                                engineNeedsInitialSeek = true
                                engineEndNotified = false
                                activeEnginePath = path
                                trackBitDepth = engine.getBitsPerSample()
                                true
                            } else {
                                false
                            }
                        }
                        if (installed) {
                            started = true
                            Log.i(TAG, "Native FLAC engine started (paused, awaiting seek) for: ${File(path).name} ${trackBitDepth}-bit")
                            return
                        } else {
                            engine.stop()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Native engine failed: ${e.message}")
            }
            if (!started) {
                engine.destroy()
            }
        }

        // Fallback: ExoPlayer pipeline via streaming thread
        val newThread = UsbStreamingThread(
            usbStream = stream,
            sampleRateHz = currentSampleRate.coerceAtLeast(8000),
            channelCount = currentChannelCount.coerceAtLeast(1),
            startPaused = !isPlaying,
            digitalGainProvider = digitalGainProvider,
            isDopActiveProvider = isDopActiveProvider
        )
        val installed = synchronized(engineLock) {
            if (usbAudioStream === stream && nativeEngine == null && usbStreamingThread == null) {
                usbStreamingThread = newThread
                true
            } else {
                false
            }
        }
        if (installed) {
            newThread.start()
            Log.i(TAG, "Using ExoPlayer pipeline (non-FLAC or engine failed)")
        }
    }

    // ── USB stream release ──────────────────────────────────────────

    private fun releaseUsbStream() {
        var stream: UsbAudioStream? = null
        var engine: NativeAudioEngine? = null
        var thread: UsbStreamingThread? = null
        synchronized(engineLock) {
            stream = usbAudioStream
            if (stream == null) return
            usbAudioStream = null
            engine = nativeEngine
            nativeEngine = null
            isNativeEngineActive = false
            activeEnginePath = null
            thread = usbStreamingThread
            usbStreamingThread = null
            hasDeferredConfig = false
        }
        val activeStream = stream ?: return

        // Stop USB stream FIRST — sets ctx->running=false, which unblocks
        // submitPcmToUrbs inside the native engine's decode thread.
        // Without this, nativeEngine.stop() deadlocks on pthread_join.
        activeStream.stop()

        // Now safe to stop native engine (decode thread can exit)
        engine?.stop()
        engine?.destroy()

        // Stop the streaming thread (drains queue, joins thread)
        thread?.stop()

        // Drain ALL in-flight URBs — MUST complete before setAlt(0)
        val drained = activeStream.drainUrbs()
        Log.i(TAG, "USB stream drained $drained URBs")

        // Release native context
        activeStream.release()

        // Keep device connection open between tracks (standard practice)
        clearForcedRouting()
        unmuteDelegateIfNeeded()
        onDirectUsbStateChanged?.invoke(false, 0, 0, 0)
        Log.i(TAG, "USB audio stream released (device kept open)")
    }

    // ── Delegate volume management ──────────────────────────────────

    private fun muteDelegateIfNeeded() {
        if (!delegateMuted) { super.setVolume(0f); delegateMuted = true }
    }

    private fun unmuteDelegateIfNeeded() {
        if (delegateMuted) { super.setVolume(pendingVolume); delegateMuted = false }
    }

    // ── Audio routing helpers ───────────────────────────────────────

    private fun forceMediaToSpeaker() {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val speaker = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (speaker != null) {
                delegate.setPreferredDevice(speaker)
                Log.i(TAG, "Delegate routed to speaker")
            }
        } catch (e: Exception) {
            Log.w(TAG, "forceMediaToSpeaker failed: ${e.message}")
        }
    }

    private fun clearForcedRouting() {
        try { delegate.setPreferredDevice(null) } catch (_: Exception) {}
    }

    // ── Player integration (attachToPlayer) ──────────────────────

    @Volatile private var attachedPlayer: Player? = null
    private var integrationListener: Player.Listener? = null

    /**
     * Attach this sink to an ExoPlayer instance. Registers an internal
     * [Player.Listener] that handles:
     * - Extracting the file path from each [MediaItem]'s URI
     * - Cleaning up finished native engines on track transitions
     * - Creating new native engines for local FLAC files
     * - Advancing to the next track when the native engine reaches EOF
     *
     * Must be called on the main thread, after [ExoPlayer.Builder.build].
     */
    fun attachToPlayer(player: Player) {
        val oldListener = integrationListener
        val oldPlayer = attachedPlayer
        if (oldListener != null && oldPlayer != null) {
            oldPlayer.removeListener(oldListener)
        }

        val listener = PlayerIntegrationListener()
        player.addListener(listener)
        attachedPlayer = player
        integrationListener = listener
        Log.i(TAG, "attachToPlayer: integration listener registered")
    }

    /** Detach from the current player. Call before player.release(). */
    fun detachFromPlayer() {
        val listener = integrationListener
        val player = attachedPlayer
        if (listener != null && player != null) {
            player.removeListener(listener)
        }
        attachedPlayer = null
        integrationListener = null
    }

    /** Player position (us) captured in onMediaItemTransition. Used to calculate
     *  the correct window offset on restore (first handleBuffer pts is at the
     *  restored position, not at 0). */
    @Volatile
    private var initialPlayerPositionUs: Long = 0L

    private inner class PlayerIntegrationListener : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem == null) return

            currentTrackGeneration++

            // Capture player position BEFORE engine creation. On restore this is
            // the saved position (e.g., 158s). On fresh start this is 0.
            initialPlayerPositionUs = (attachedPlayer?.currentPosition ?: 0L) * 1000L
            Log.i(TAG, "onMediaItemTransition: initialPlayerPos=${initialPlayerPositionUs / 1000}ms")

            val uri = mediaItem.localConfiguration?.uri

            // 1. Clean up finished engine from previous track
            val engineFinished = cleanupFinishedEngine()

            // 2. Resolve file path from URI
            val resolvedPath = resolveTrackPath(uri)
            currentTrackPath = resolvedPath
            Log.i(TAG, "onMediaItemTransition: uri=$uri path=$resolvedPath")

            // 3. Create engine if local FLAC
            if (resolvedPath != null) {
                createEngineIfNeeded()
            }

            // 4. If previous engine finished, reset position for new track
            if (engineFinished) {
                attachedPlayer?.seekTo(0)
            }
        }
    }

    /**
     * Resolve a [MediaItem]'s URI to a local file path for the native engine.
     *
     * - `file:///path/to/song.flac` → `/path/to/song.flac`
     * - `/storage/.../song.flac` (bare path) → as-is
     * - `content://media/external/audio/123` → resolved via ContentResolver
     * - `http://` or `https://` → null (ExoPlayer pipeline handles these)
     */
    private fun resolveTrackPath(uri: Uri?): String? {
        if (uri == null) return null
        return when (uri.scheme) {
            "file" -> uri.path
            "content" -> resolveContentUri(uri)
            "http", "https" -> {
                Log.i(TAG, "resolveTrackPath: HTTP URI → ExoPlayer pipeline (no native engine)")
                null
            }
            null -> {
                // Bare path string (no scheme) — common in local music players
                val pathStr = uri.toString()
                if (pathStr.startsWith("/")) pathStr else null
            }
            else -> null
        }
    }

    private fun resolveContentUri(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "resolveContentUri failed: ${e.message}")
            null
        }
    }

    companion object {
        private const val TAG = "UsbAudioSink"

        /**
         * Wraps a [LoadControl] to suppress ExoPlayer loading when the native
         * FLAC engine is decoding directly to USB. Call BEFORE [ExoPlayer.Builder.build].
         *
         * @param delegate       Your app's LoadControl (e.g., DefaultLoadControl).
         * @param isEngineActive Lambda returning true when native engine is active.
         *                       Typical: `{ usbSink?.isNativeEngineActive == true }`
         */
        @JvmStatic
        @OptIn(UnstableApi::class)
        fun wrapLoadControl(
            delegate: LoadControl,
            isEngineActive: () -> Boolean
        ): LoadControl = NativeEngineAwareLoadControl(delegate, isEngineActive)
    }
}
