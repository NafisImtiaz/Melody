package com.melody.app.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.melody.app.audio.MelodyPlaybackService
import java.util.concurrent.atomic.AtomicBoolean

@UnstableApi
class MelodyWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val commandAction = when (action) {
            MelodyWidgetContract.ACTION_PLAY_PAUSE -> MelodyPlaybackService.COMMAND_WIDGET_PLAY_PAUSE
            MelodyWidgetContract.ACTION_PREV -> MelodyPlaybackService.COMMAND_WIDGET_PREV
            MelodyWidgetContract.ACTION_NEXT -> MelodyPlaybackService.COMMAND_WIDGET_NEXT
            else -> return
        }
        val serviceAction = when (action) {
            MelodyWidgetContract.ACTION_PLAY_PAUSE -> MelodyPlaybackService.ACTION_WIDGET_PLAY_PAUSE
            MelodyWidgetContract.ACTION_PREV -> MelodyPlaybackService.ACTION_WIDGET_PREV
            MelodyWidgetContract.ACTION_NEXT -> MelodyPlaybackService.ACTION_WIDGET_NEXT
            else -> return
        }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)
        fun finishOnce() {
            if (finished.compareAndSet(false, true)) {
                runCatching { pendingResult.finish() }
            }
        }

        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        val token = SessionToken(appContext, ComponentName(appContext, MelodyPlaybackService::class.java))
        val controllerFuture = runCatching {
            MediaController.Builder(appContext, token).buildAsync()
        }.getOrNull()

        if (controllerFuture == null) {
            dispatchViaServiceIntent(appContext, serviceAction)
            finishOnce()
            return
        }

        controllerFuture.addListener({
            val controller = runCatching { controllerFuture.get() }.getOrNull()
            if (controller != null) {
                val cmdFuture = runCatching {
                    controller.sendCustomCommand(
                        SessionCommand(commandAction, Bundle.EMPTY),
                        Bundle.EMPTY
                    )
                }.getOrNull()

                if (cmdFuture != null) {
                    cmdFuture.addListener({
                        // Keep the session bound briefly so Media3's MediaNotificationManager
                        // finishes promoting MelodyPlaybackService to foreground before unbind.
                        Handler(Looper.getMainLooper()).postDelayed({
                            runCatching { MediaController.releaseFuture(controllerFuture) }
                            finishOnce()
                        }, 300L)
                    }, mainExecutor)
                } else {
                    runCatching { MediaController.releaseFuture(controllerFuture) }
                    dispatchViaServiceIntent(appContext, serviceAction)
                    finishOnce()
                }
            } else {
                runCatching { MediaController.releaseFuture(controllerFuture) }
                dispatchViaServiceIntent(appContext, serviceAction)
                finishOnce()
            }
        }, mainExecutor)
    }

    private fun dispatchViaServiceIntent(context: Context, serviceAction: String) {
        val serviceIntent = Intent(context, MelodyPlaybackService::class.java).apply {
            action = serviceAction
        }
        val started = runCatching {
            context.startService(serviceIntent)
            true
        }.getOrDefault(false)

        if (!started) {
            runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
        }
    }
}
