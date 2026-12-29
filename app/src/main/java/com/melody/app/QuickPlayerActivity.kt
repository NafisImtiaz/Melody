package com.melody.app

import android.content.ClipData
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.melody.app.quickplayer.QuickPlayerContract
import com.melody.app.quickplayer.QuickPlayerIntentParser
import com.melody.app.quickplayer.QuickPlayerOverlay
import com.melody.app.quickplayer.QuickPlayerViewModel
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.MetroTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class QuickPlayerActivity : ComponentActivity() {

    private val viewModel: QuickPlayerViewModel by viewModels()

    private fun applyTransparentSystemBars(isDark: Boolean) {
        if (isDark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                ),
                navigationBarStyle = SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isSystemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        applyTransparentSystemBars(isDark = isSystemNight)

        if (!handleViewIntent(intent)) {
            finish()
            return
        }

        setContent {
            val themePrefs by viewModel.themePrefs.collectAsState()
            val uiState by viewModel.uiState.collectAsState()

            BackHandler {
                finish()
            }

            MetroTheme(
                themeMode = themePrefs.themeMode,
                accent = themePrefs.accent,
                customAccentHex = themePrefs.customAccentHex,
                amoledPureBlack = themePrefs.amoledPureBlack,
                albumGradientEnabled = false,
                animationsEnabled = themePrefs.animationsEnabled,
                hapticsEnabled = themePrefs.hapticFeedback
            ) {
                val colors = LocalMetroColors.current
                LaunchedEffect(colors.isDark) {
                    applyTransparentSystemBars(isDark = colors.isDark)
                }

                QuickPlayerOverlay(
                    uiState = uiState,
                    controlStyle = themePrefs.nowPlayingControlStyle,
                    onToggleExpand = viewModel::toggleExpanded,
                    onClose = {
                        viewModel.pauseForClose()
                        finish()
                    },
                    onDismiss = {
                        finish()
                    },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekBack10 = { viewModel.seekBy(-10_000L) },
                    onSeekForward10 = { viewModel.seekBy(10_000L) },
                    onSeekTo = viewModel::seekTo,
                    onOpenInMelody = {
                        val openIntent = Intent(this@QuickPlayerActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            putExtra(QuickPlayerContract.EXTRA_OPEN_NOW_PLAYING, true)
                            uiState.metadata?.uri?.let { activeUri ->
                                clipData = ClipData.newRawUri(null, activeUri)
                            }
                        }
                        startActivity(openIntent)
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!handleViewIntent(intent)) {
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setOverlayVisible(true)
    }

    override fun onStop() {
        viewModel.setOverlayVisible(false)
        super.onStop()
    }

    private fun handleViewIntent(intent: Intent?): Boolean {
        val uri = QuickPlayerIntentParser.extractPlayableUri(intent) ?: return false
        viewModel.loadAndPlay(uri)
        return true
    }
}
