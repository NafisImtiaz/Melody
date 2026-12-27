package com.melody.app.ui.metro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.melody.app.R
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MetroAccent(val label: String, val color: Color) {
    LIME("lime", Color(0xFFA4C400)),
    GREEN("green", Color(0xFF60A917)),
    EMERALD("emerald", Color(0xFF008A00)),
    TEAL("teal", Color(0xFF00ABA9)),
    CYAN("cyan", Color(0xFF1BA1E2)),
    COBALT("cobalt", Color(0xFF0050EF)),
    INDIGO("indigo", Color(0xFF6A00FF)),
    VIOLET("violet", Color(0xFFAA00FF)),
    PINK("pink", Color(0xFFF472D0)),
    MAGENTA("magenta", Color(0xFFD80073)),
    CRIMSON("crimson", Color(0xFFA20025)),
    RED("red", Color(0xFFE51400)),
    ORANGE("orange", Color(0xFFFA6800)),
    AMBER("amber", Color(0xFFF0A30A)),
    YELLOW("yellow", Color(0xFFE3C800)),
    BROWN("brown", Color(0xFF825A2C)),
    OLIVE("olive", Color(0xFF6D8764)),
    STEEL("steel", Color(0xFF647687)),
    MAUVE("mauve", Color(0xFF76608A)),
    TAUPE("taupe", Color(0xFF87794E)),
    VIVA_MAGENTA("viva magenta", Color(0xFFBB2649)),
    LIVING_CORAL("living coral", Color(0xFFFF6F61)),
    PEACH_FUZZ("peach fuzz", Color(0xFFFFBE98)),
    TERRACOTTA("terracotta", Color(0xFFD4623F)),
    MOCHA_MOUSSE("mocha mousse", Color(0xFFA47864)),
    CYBER_MINT("cyber mint", Color(0xFF00D2A0)),
    SAGE("sage", Color(0xFF6B9080)),
    CLASSIC_BLUE("classic blue", Color(0xFF0F4C81)),
    VERY_PERI("very peri", Color(0xFF6667AB)),
    DIGITAL_LAVENDER("digital lavender", Color(0xFFA899E6)),
    RADIANT_ORCHID("radiant orchid", Color(0xFFB565A7))
}

fun normalizeHexColor(raw: String): String? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6) return null
    if (!clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return "#${clean.uppercase()}"
}

fun parseHexColor(hex: String?): Color? {
    val normalized = hex?.let { normalizeHexColor(it) } ?: return null
    val rgb = normalized.substring(1).toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}

fun Color.toHexString(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

fun contrastOnColor(color: Color): Color =
    if (color.luminance() > 0.52f) Color.Black else Color.White

enum class MetroThemeMode(val label: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("follow system")
}

enum class MetroStartupTab(val pageIndex: Int, val label: String) {
    NOW_PLAYING(0, "now playing"),
    COLLECTION(1, "collections"),
    RECENT(2, "recent")
}

enum class NowPlayingControlStyle(val label: String) {
    WINDOWS_PHONE_8_1("windows phone 8.1"),
    WINDOWS_PHONE_10("windows phone 10")
}

enum class Wp10ButtonPlacement(val label: String) {
    ORIGINAL("original"),
    MIDDLE("middle")
}

@Immutable
data class MetroColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val onBackground: Color,
    val onBackgroundMuted: Color,
    val onBackgroundDisabled: Color,
    val onAccent: Color,
    val onScrim: Color,
    val accent: Color,
    val border: Color,
    val appBarBackground: Color,
    val miniPlayerSurface: Color,
    val miniPlayerProgressTrack: Color,
    val miniPlayerHairline: Color,
    val miniPlayerTitle: Color,
    val miniPlayerSubtitle: Color,
    val isDark: Boolean,
    val albumGradientEnabled: Boolean,
    val ambientGradient: Brush
)

val LocalMetroColors = compositionLocalOf {
    MetroColors(
        background = Color.Black,
        surface = Color(0xFF111111),
        surfaceElevated = Color(0xFF1C1C1C),
        onBackground = Color.White,
        onBackgroundMuted = Color(0xA6FFFFFF),
        onBackgroundDisabled = Color(0x66FFFFFF),
        onAccent = Color.White,
        onScrim = Color.White,
        accent = MetroAccent.CRIMSON.color,
        border = Color(0x33FFFFFF),
        appBarBackground = Color(0xFF1F1F1F),
        miniPlayerSurface = Color(0xFF121212),
        miniPlayerProgressTrack = Color(0xFF2A2A2A),
        miniPlayerHairline = Color(0xFF242424),
        miniPlayerTitle = Color.White,
        miniPlayerSubtitle = Color(0xA6FFFFFF),
        isDark = true,
        albumGradientEnabled = true,
        ambientGradient = Brush.verticalGradient(listOf(Color.Black, Color.Black))
    )
}

@Stable
class MetroAmbientBackdropState(
    val background: Color,
    val enabled: Boolean,
    val topTintState: State<Color>,
    val midTintState: State<Color>
)

val LocalMetroAnimationsEnabled = staticCompositionLocalOf { true }
val LocalMetroHapticsEnabled = staticCompositionLocalOf { true }
val LocalMetroBackdropHosted = staticCompositionLocalOf { false }
val LocalMetroAmbientBackdrop = staticCompositionLocalOf<MetroAmbientBackdropState?> { null }

@Composable
fun Modifier.metroAmbientBackdrop(): Modifier {
    val bg = LocalMetroColors.current.background
    val backdrop = LocalMetroAmbientBackdrop.current
    return this.drawBehind {
        drawRect(color = bg)
        if (backdrop != null && backdrop.enabled) {
            val top = backdrop.topTintState.value
            val mid = backdrop.midTintState.value
            if (top != bg || mid != bg) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(top, mid, bg)
                    )
                )
            }
        }
    }
}

@Composable
fun Modifier.metroScreenBackground(): Modifier {
    if (LocalMetroBackdropHosted.current) return this
    return this.metroAmbientBackdrop()
}

val MetroShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

val MetroSemiLight = FontWeight(350)

val MetroFontFamily = FontFamily(
    Font(R.font.selawik_light, FontWeight.Light),
    Font(R.font.selawik_semilight, MetroSemiLight),
    Font(R.font.selawik_regular, FontWeight.Normal),
    Font(R.font.selawik_regular, FontWeight.Medium),
    Font(R.font.selawik_semibold, FontWeight.SemiBold),
    Font(R.font.selawik_bold, FontWeight.Bold)
)

private val MetroPlatformStyle = PlatformTextStyle(includeFontPadding = false)

val MetroTypography = Typography(
    // Panorama App Title (e.g., melody)
    displayLarge = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 78.sp,
        lineHeight = 82.sp,
        letterSpacing = (-2.0).sp,
        platformStyle = MetroPlatformStyle
    ),
    // Panorama Section Headers (now playing, collection, recently added, playlists)
    displayMedium = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = MetroSemiLight,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.6).sp,
        platformStyle = MetroPlatformStyle
    ),
    // Sub-screen Page Titles (e.g., playlist name, settings, favourites, now playing)
    headlineLarge = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = MetroSemiLight,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        platformStyle = MetroPlatformStyle
    ),
    // Primary Navigation List Items (albums, artists, tracks, genres, playlists, folders)
    headlineMedium = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = MetroSemiLight,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
        platformStyle = MetroPlatformStyle
    ),
    // Now Playing Track Title
    headlineSmall = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = MetroSemiLight,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Bottom App Bar Expanded "..." Drawer Items & Section Subheadings
    titleLarge = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        platformStyle = MetroPlatformStyle
    ),
    // List Item Title (tracks, albums, artists, playlists in lists)
    titleMedium = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Mini-Player Track Title
    titleSmall = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Body Copy / Dialog Body / Empty States
    bodyLarge = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Subtitles & Secondary Metadata (65% opacity via onBackgroundMuted)
    bodyMedium = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        platformStyle = MetroPlatformStyle
    ),
    bodySmall = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Outlined Tile / Action Buttons (e.g., FAVOURITES, MOST PLAYED, FOLDERS)
    labelLarge = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.8.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Audio / Codec Badges (ALL CAPS, accent color)
    labelMedium = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
        platformStyle = MetroPlatformStyle
    ),
    // Bottom App Bar Icon Labels (lowercase, Normal weight, 85% opacity)
    labelSmall = TextStyle(
        fontFamily = MetroFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        platformStyle = MetroPlatformStyle
    )
)

// WP8.1 Pivot Tab Headers (albums, artists, tracks, settings tabs)
val MetroPivotTabStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = MetroSemiLight,
    fontSize = 56.sp,
    lineHeight = 60.sp,
    letterSpacing = (-1.0).sp,
    platformStyle = MetroPlatformStyle
)

// Unified ALL CAPS Section & Screen Eyebrow (SemiBold, 1.2.sp tracking)
val MetroEyebrowStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 1.2.sp,
    platformStyle = MetroPlatformStyle
)

// Shared Lyrics Typography (used across LyricsScreen and NowPlayingScreen)
// Active lyric renders at 1.0x Metro SemiBold (28.sp); unfocused lines scale to ~0.78x Light (~22.sp)
val MetroLyricsSyncedStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = FontWeight.Light,
    fontSize = 28.sp,
    lineHeight = 36.sp,
    platformStyle = MetroPlatformStyle
)

val MetroLyricsSyncedActiveStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 36.sp,
    platformStyle = MetroPlatformStyle
)

val MetroLyricsStaticStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = FontWeight.Light,
    fontSize = 22.sp,
    lineHeight = 30.sp,
    platformStyle = MetroPlatformStyle
)

// Settings Row Primary Title
val MetroSettingTitleStyle = TextStyle(
    fontFamily = MetroFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    platformStyle = MetroPlatformStyle
)

private object MetroNoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MetroTheme(
    themeMode: MetroThemeMode = MetroThemeMode.SYSTEM,
    accent: MetroAccent = MetroAccent.CRIMSON,
    customAccentHex: String? = null,
    amoledPureBlack: Boolean = false,
    albumDominantColor: Color? = null,
    albumDominantColorFlow: StateFlow<Color?>? = null,
    albumGradientEnabled: Boolean = true,
    animationsEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    motionConfig: MetroMotionConfig = MetroMotionConfig(enabled = animationsEnabled),
    content: @Composable () -> Unit
) {
    val effectiveMotionConfig = remember(motionConfig, animationsEnabled) {
        motionConfig.copy(enabled = motionConfig.enabled && animationsEnabled)
    }
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        MetroThemeMode.DARK -> true
        MetroThemeMode.LIGHT -> false
        MetroThemeMode.SYSTEM -> systemDark
    }
    val targetAccent = remember(accent, customAccentHex) {
        parseHexColor(customAccentHex) ?: accent.color
    }
    val accentDurationMs = effectiveMotionConfig.scaleDuration(300)
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = if (accentDurationMs <= 0) snap() else tween(accentDurationMs),
        label = "metroAccent"
    )
    val onAccent = remember(animatedAccent) { contrastOnColor(animatedAccent) }
    val bg = when {
        !isDark -> Color.White
        amoledPureBlack -> Color.Black
        else -> Color(0xFF121212)
    }
    val isAmoledActive = isDark && amoledPureBlack
    val effectiveAlbumGradientEnabled = albumGradientEnabled && !isAmoledActive
    val tintDurationMs = effectiveMotionConfig.scaleDuration(700)
    val initialDominant = albumDominantColorFlow?.value ?: albumDominantColor
    val initialTopTint = if (effectiveAlbumGradientEnabled && initialDominant != null) {
        if (isDark) initialDominant.copy(alpha = 0.52f)
        else initialDominant.copy(alpha = 0.34f).compositeOver(Color.White)
    } else bg
    val initialMidTint = if (effectiveAlbumGradientEnabled && initialDominant != null) {
        if (isDark) initialDominant.copy(alpha = 0.18f)
        else initialDominant.copy(alpha = 0.12f).compositeOver(Color.White)
    } else bg
    val topTintAnim = remember { ColorAnimatable(initialTopTint) }
    val midTintAnim = remember { ColorAnimatable(initialMidTint) }
    val topTintState = remember(topTintAnim) { topTintAnim.asState() }
    val midTintState = remember(midTintAnim) { midTintAnim.asState() }

    LaunchedEffect(
        albumDominantColorFlow,
        albumDominantColor,
        isDark,
        bg,
        effectiveAlbumGradientEnabled,
        tintDurationMs
    ) {
        suspend fun animateTintTo(dominant: Color?) {
            val targetTop = if (effectiveAlbumGradientEnabled && dominant != null) {
                if (isDark) dominant.copy(alpha = 0.52f)
                else dominant.copy(alpha = 0.34f).compositeOver(Color.White)
            } else {
                bg
            }
            val targetMid = if (effectiveAlbumGradientEnabled && dominant != null) {
                if (isDark) dominant.copy(alpha = 0.18f)
                else dominant.copy(alpha = 0.12f).compositeOver(Color.White)
            } else {
                bg
            }
            coroutineScope {
                launch {
                    if (tintDurationMs <= 0) {
                        topTintAnim.snapTo(targetTop)
                    } else {
                        topTintAnim.animateTo(
                            targetValue = targetTop,
                            animationSpec = tween(tintDurationMs, easing = MetroEaseOut)
                        )
                    }
                }
                launch {
                    if (tintDurationMs <= 0) {
                        midTintAnim.snapTo(targetMid)
                    } else {
                        midTintAnim.animateTo(
                            targetValue = targetMid,
                            animationSpec = tween(tintDurationMs, easing = MetroEaseOut)
                        )
                    }
                }
            }
        }
        if (albumDominantColorFlow != null) {
            albumDominantColorFlow.collectLatest { dominant -> animateTintTo(dominant) }
        } else {
            animateTintTo(albumDominantColor)
        }
    }

    val ambientBackdropState = remember(bg, effectiveAlbumGradientEnabled, topTintState, midTintState) {
        MetroAmbientBackdropState(
            background = bg,
            enabled = effectiveAlbumGradientEnabled,
            topTintState = topTintState,
            midTintState = midTintState
        )
    }

    val metroColors = remember(isDark, bg, animatedAccent, onAccent, effectiveAlbumGradientEnabled) {
        MetroColors(
            background = bg,
            surface = if (isDark) Color(0xFF101010) else Color(0xFFF3F3F3),
            surfaceElevated = if (isDark) Color(0xFF1A1A1A) else Color(0xFFE6E6E6),
            onBackground = if (isDark) Color.White else Color(0xFF111111),
            onBackgroundMuted = if (isDark) Color(0xA6FFFFFF) else Color(0xA6111111),
            onBackgroundDisabled = if (isDark) Color(0x66FFFFFF) else Color(0x4D111111),
            onAccent = onAccent,
            onScrim = Color.White,
            accent = animatedAccent,
            border = if (isDark) Color(0x33FFFFFF) else Color(0x33111111),
            appBarBackground = if (isDark) Color(0xFF1F1F1F) else Color(0xFFEAEAEA),
            miniPlayerSurface = if (isDark) Color(0xFF121212) else Color(0xFFF4F4F4),
            miniPlayerProgressTrack = if (isDark) Color(0xFF2A2A2A) else Color(0xFFD6D6D6),
            miniPlayerHairline = if (isDark) Color(0xFF242424) else Color(0xFFE0E0E0),
            miniPlayerTitle = if (isDark) Color.White else Color(0xFF111111),
            miniPlayerSubtitle = if (isDark) Color(0xA6FFFFFF) else Color(0xA6111111),
            isDark = isDark,
            albumGradientEnabled = effectiveAlbumGradientEnabled,
            ambientGradient = Brush.verticalGradient(colors = listOf(bg, bg))
        )
    }

    val m3Scheme = remember(isDark, bg, animatedAccent, onAccent, metroColors.surface) {
        if (isDark) {
            darkColorScheme(
                primary = animatedAccent,
                background = bg,
                surface = metroColors.surface,
                onPrimary = onAccent,
                onBackground = Color.White,
                onSurface = Color.White
            )
        } else {
            lightColorScheme(
                primary = animatedAccent,
                background = bg,
                surface = metroColors.surface,
                onPrimary = onAccent,
                onBackground = Color(0xFF111111),
                onSurface = Color(0xFF111111)
            )
        }
    }

    CompositionLocalProvider(
        LocalMetroColors provides metroColors,
        LocalMetroAmbientBackdrop provides ambientBackdropState,
        LocalMetroAnimationsEnabled provides (motionConfig.enabled && animationsEnabled),
        LocalMetroHapticsEnabled provides hapticsEnabled,
        LocalMetroMotionConfig provides effectiveMotionConfig,
        LocalTextStyle provides MetroTypography.bodyLarge,
        LocalOverscrollConfiguration provides null
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            shapes = MetroShapes,
            typography = MetroTypography
        ) {
            // Override Material 3's default rectangular grey ripple globally so Light/Dark
            // Metro buttons never show Android square touch shadows.
            CompositionLocalProvider(
                LocalIndication provides MetroNoIndication,
                LocalRippleConfiguration provides null,
                content = content
            )
        }
    }
}

private val albumColorCache = ConcurrentHashMap<String, Color>()

/**
 * Extracts and caches the dominant accent color from an album art URI off the main thread.
 */
suspend fun extractAlbumAccentColor(context: Context, artUri: String): Color? {
    albumColorCache[artUri]?.let { return it }
    return withContext(Dispatchers.IO) {
        try {
            val request = ImageRequest.Builder(context)
                .data(artUri)
                .size(48, 48)
                .allowHardware(false)
                .build()
            val result = Coil.imageLoader(context).execute(request) as? SuccessResult ?: return@withContext null
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
            val color = computeDominantBitmapColor(bitmap)
            albumColorCache[artUri] = color
            color
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Clamps brightness so white Metro typography remains legible on bright album accents.
 */
fun Color.forMetroTileFace(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), hsv)
    hsv[2] = hsv[2].coerceIn(0.22f, 0.62f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun computeDominantBitmapColor(bitmap: Bitmap): Color {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val hsv = FloatArray(3)
    var rSum = 0f
    var gSum = 0f
    var bSum = 0f
    var weightSum = 0f
    var fallbackR = 0L
    var fallbackG = 0L
    var fallbackB = 0L
    var count = 0L

    for (px in pixels) {
        val a = (px ushr 24) and 0xFF
        if (a < 128) continue
        val r = (px ushr 16) and 0xFF
        val g = (px ushr 8) and 0xFF
        val b = px and 0xFF
        fallbackR += r
        fallbackG += g
        fallbackB += b
        count++

        android.graphics.Color.RGBToHSV(r, g, b, hsv)
        val sat = hsv[1]
        val value = hsv[2]
        if (value in 0.12f..0.92f && sat >= 0.18f) {
            val weight = sat * (1f - kotlin.math.abs(value - 0.55f))
            rSum += r * weight
            gSum += g * weight
            bSum += b * weight
            weightSum += weight
        }
    }

    if (weightSum > 0f) {
        return Color(
            red = (rSum / weightSum / 255f).coerceIn(0f, 1f),
            green = (gSum / weightSum / 255f).coerceIn(0f, 1f),
            blue = (bSum / weightSum / 255f).coerceIn(0f, 1f)
        )
    }

    if (count == 0L) return Color(0xFF1BA1E2)
    return Color(
        red = (fallbackR / count / 255f).coerceIn(0f, 1f),
        green = (fallbackG / count / 255f).coerceIn(0f, 1f),
        blue = (fallbackB / count / 255f).coerceIn(0f, 1f)
    )
}
