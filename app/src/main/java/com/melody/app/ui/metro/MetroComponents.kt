package com.melody.app.ui.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun rememberIsCompactLandscape(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp > config.screenHeightDp && config.screenHeightDp < 520
}

/**
 * Windows Phone Panorama container with unified 3-layer parallax for both
 * the two-stage WP8 launch entrance and interactive horizontal swiping:
 * - Background artwork & watermark move at 0.25x swipe (0.18x launch glide)
 * - Oversized lowercase Panorama title moves at 0.60x swipe (0.85x launch glide)
 * - Pager panes move at 1.0x swipe (0.55x launch glide)
 */
@Composable
fun MetroPanoramaScaffold(
    title: String,
    pagerState: PagerState,
    backgroundArtUrl: String? = null,
    watermarkText: String? = null,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    entranceScaleAlpha: () -> Float = { 1f },
    entranceGlide: () -> Float = { 1f },
    realPageCount: Int = pagerState.pageCount,
    circular: Boolean = false,
    landscapeTabs: List<String> = emptyList(),
    onSelectLandscapeTab: ((Int) -> Unit)? = null,
    titleTrailingContent: (@Composable () -> Unit)? = null,
    bottomOverlay: @Composable () -> Unit = {},
    pageContent: @Composable (page: Int) -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val isCompactLandscape = rememberIsCompactLandscape()
    val effectiveRealPageCount = realPageCount.coerceAtLeast(1)
    val parallaxMultiplier = WP8_DEFAULT_PARALLAX_MULTIPLIER
    val swipeSettleMs = motionConfig.scaleDuration(WP8_PANORAMA_SWIPE_SETTLE_MS, isPage = true)
    val panoramaFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = if (motionConfig.enabled && swipeSettleMs > 0) {
            tween(
                durationMillis = swipeSettleMs,
                easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)
            )
        } else {
            snap()
        }
    )
    val context = LocalContext.current
    val localDensity = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val fallbackWidthPx = with(localDensity) { screenWidthDp.dp.toPx() }
    val viewportWidthPx = remember(fallbackWidthPx) { floatArrayOf(fallbackWidthPx) }

    val bgAnimationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val bgFadeMs = motionConfig.scaleDuration(700)
    val effectiveBgArtUrl = if (colors.albumGradientEnabled) backgroundArtUrl else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportWidthPx[0] = it.width.toFloat() }
            .graphicsLayer {
                val sa = entranceScaleAlpha()
                val scale = WP8_ENTRANCE_INITIAL_SCALE + (1f - WP8_ENTRANCE_INITIAL_SCALE) * sa
                scaleX = scale
                scaleY = scale
                alpha = sa
                transformOrigin = TransformOrigin.Center
            }
            .metroScreenBackground()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            AnimatedContent(
                targetState = effectiveBgArtUrl,
                transitionSpec = {
                    if (!bgAnimationsActive || bgFadeMs <= 0) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(bgFadeMs, easing = MetroEaseOut)) togetherWith
                            fadeOut(tween(bgFadeMs, easing = MetroEaseOut))
                    } using SizeTransform(clip = false)
                },
                label = "panoramaBackdropArtCrossfade",
                modifier = Modifier.fillMaxSize()
            ) { artUrl ->
                if (artUrl != null) {
                    val artReq = remember(artUrl, context) {
                        ImageRequest.Builder(context)
                            .data(artUrl)
                            .size(512)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = artReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .layout { measurable, constraints ->
                                val extraWidth = (constraints.maxWidth * 2.6f).roundToInt()
                                val placeable = measurable.measure(
                                    constraints.copy(
                                        minWidth = extraWidth,
                                        maxWidth = extraWidth
                                    )
                                )
                                layout(constraints.maxWidth, placeable.height) {
                                    placeable.placeRelative(
                                        x = -(constraints.maxWidth * 0.35f).roundToInt(),
                                        y = 0
                                    )
                                }
                            }
                            .graphicsLayer {
                                val containerW = viewportWidthPx[0].coerceAtLeast(1f)
                                val pageStride = (containerW - 36.dp.toPx()).coerceAtLeast(1f)
                                val pageOffset = if (circular && effectiveRealPageCount > 1) {
                                    computeCircularPanoramaPageOffset(
                                        currentPage = pagerState.currentPage,
                                        currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                                        realPageCount = effectiveRealPageCount
                                    )
                                } else {
                                    pagerState.currentPage + pagerState.currentPageOffsetFraction
                                }
                                val glideOffset = (1f - entranceGlide()) * (containerW * WP8_PARALLAX_BACKGROUND_GLIDE_RATIO * parallaxMultiplier)
                                val swipeOffset = -pageOffset * (pageStride * WP8_PARALLAX_BACKGROUND_SWIPE_RATIO * parallaxMultiplier)
                                alpha = if (colors.isDark) 0.16f else 0.10f
                                translationX = glideOffset + swipeOffset
                            }
                    )
                }
            }

            if (!watermarkText.isNullOrBlank()) {
                Text(
                    text = watermarkText.lowercase(),
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 84.dp)
                        .metroTurnstileItem()
                        .graphicsLayer {
                            val containerW = viewportWidthPx[0].coerceAtLeast(1f)
                            val pageStride = (containerW - 36.dp.toPx()).coerceAtLeast(1f)
                            val pageOffset = if (circular && effectiveRealPageCount > 1) {
                                computeCircularPanoramaPageOffset(
                                    currentPage = pagerState.currentPage,
                                    currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                                    realPageCount = effectiveRealPageCount
                                )
                            } else {
                                pagerState.currentPage + pagerState.currentPageOffsetFraction
                            }
                            val glideOffset = (1f - entranceGlide()) * (containerW * WP8_PARALLAX_BACKGROUND_GLIDE_RATIO * parallaxMultiplier)
                            val swipeOffset = -pageOffset * (pageStride * WP8_PARALLAX_BACKGROUND_SWIPE_RATIO * parallaxMultiplier)
                            alpha = if (colors.isDark) 0.055f else 0.045f
                            translationX = 16.dp.toPx() + glideOffset + swipeOffset
                            scaleX = 2.1f
                            scaleY = 2.1f
                        }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .statusBarsPadding()
            ) {
                // Panorama header: stationary title + top-right active tab in landscape;
                // classic WP8 parallax title in portrait (invariant preserved).
                val lowerTitle = title.lowercase()
                if (isCompactLandscape && landscapeTabs.isNotEmpty()) {
                    val activeTabIndex = if (circular && effectiveRealPageCount > 1) {
                        wrapPanoramaPageIndex(pagerState.currentPage, effectiveRealPageCount)
                    } else {
                        pagerState.currentPage.coerceIn(0, landscapeTabs.lastIndex)
                    }
                    MetroLandscapeTopHeader(
                        title = lowerTitle,
                        tabs = landscapeTabs,
                        activeTabIndex = activeTabIndex,
                        onSelectTab = { idx -> onSelectLandscapeTab?.invoke(idx) },
                        titleTrailingContent = titleTrailingContent,
                        modifier = headerModifier
                    )
                } else {
                val titleStyle = if (isCompactLandscape) {
                    MaterialTheme.typography.displayLarge.copy(
                        fontSize = 46.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.2).sp
                    )
                } else {
                    MaterialTheme.typography.displayLarge
                }
                val titleTopPad = if (isCompactLandscape) 2.dp else 8.dp
                val titleBottomPad = if (isCompactLandscape) 0.dp else 4.dp
                val measuredTitleWidthPx = remember(lowerTitle, isCompactLandscape) { floatArrayOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = headerModifier
                            .padding(start = 20.dp, top = titleTopPad, bottom = titleBottomPad)
                            .graphicsLayer {
                                val containerW = viewportWidthPx[0].coerceAtLeast(1f)
                                val pageStride = (containerW - 36.dp.toPx()).coerceAtLeast(1f)
                                val effectiveTitleW = if (measuredTitleWidthPx[0] > 0f) measuredTitleWidthPx[0] else size.width
                                val glideOffset = (1f - entranceGlide()) * (containerW * WP8_PARALLAX_TITLE_GLIDE_RATIO * parallaxMultiplier)
                                val swipeOffset = if (circular && effectiveRealPageCount > 1) {
                                    computeCircularPanoramaTitleOffsetsPx(
                                        currentPage = pagerState.currentPage,
                                        currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                                        realPageCount = effectiveRealPageCount,
                                        containerWidthPx = containerW,
                                        pageStridePx = pageStride,
                                        titleWidthPx = effectiveTitleW,
                                        startPaddingPx = 20.dp.toPx(),
                                        titleLength = title.length,
                                        parallaxMultiplier = parallaxMultiplier
                                    ).primarySwipeOffsetPx
                                } else {
                                    val pageOffset = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                    computePanoramaTitleSwipeOffsetPx(
                                        pageOffset = pageOffset,
                                        lastPageIndex = (effectiveRealPageCount - 1).coerceAtLeast(0),
                                        pageStridePx = pageStride,
                                        titleWidthPx = effectiveTitleW,
                                        startPaddingPx = 20.dp.toPx(),
                                        titleLength = title.length,
                                        parallaxMultiplier = parallaxMultiplier
                                    )
                                }
                                translationX = glideOffset + swipeOffset
                            }
                    ) {
                        Text(
                            text = lowerTitle,
                            style = titleStyle,
                            color = colors.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .metroTurnstileItem()
                                .onSizeChanged { measuredTitleWidthPx[0] = it.width.toFloat() }
                        )
                        titleTrailingContent?.invoke()
                    }
                    if (circular && effectiveRealPageCount > 1) {
                        Text(
                            text = lowerTitle,
                            style = titleStyle,
                            color = colors.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .metroTurnstileItem()
                                .padding(start = 20.dp, top = titleTopPad, bottom = titleBottomPad)
                                .graphicsLayer {
                                    val containerW = viewportWidthPx[0].coerceAtLeast(1f)
                                    val pageStride = (containerW - 36.dp.toPx()).coerceAtLeast(1f)
                                    val glideOffset = (1f - entranceGlide()) * (containerW * WP8_PARALLAX_TITLE_GLIDE_RATIO * parallaxMultiplier)
                                    val offsets = computeCircularPanoramaTitleOffsetsPx(
                                        currentPage = pagerState.currentPage,
                                        currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                                        realPageCount = effectiveRealPageCount,
                                        containerWidthPx = containerW,
                                        pageStridePx = pageStride,
                                        titleWidthPx = size.width,
                                        startPaddingPx = 20.dp.toPx(),
                                        titleLength = title.length,
                                        parallaxMultiplier = parallaxMultiplier
                                    )
                                    alpha = if (offsets.showIncoming) 1f else 0f
                                    translationX = glideOffset + offsets.incomingSwipeOffsetPx
                                }
                        )
                    }
                }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    flingBehavior = panoramaFlingBehavior,
                    contentPadding = PaddingValues(end = 36.dp),
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            val containerW = viewportWidthPx[0].coerceAtLeast(1f)
                            translationX = (1f - entranceGlide()) * (containerW * WP8_PARALLAX_FOREGROUND_GLIDE_RATIO)
                        }
                ) { page ->
                    pageContent(page)
                }
            }

            bottomOverlay()
        }
    }
}

internal const val PANORAMA_TITLE_MIN_VISIBLE_CHARS = 2.5f
internal const val PANORAMA_TITLE_MIN_VISIBLE_FRACTION = 0.45f

internal fun wrapPanoramaPageIndex(virtualPage: Int, realPageCount: Int): Int {
    if (realPageCount <= 0) return 0
    val mod = virtualPage % realPageCount
    return if (mod < 0) mod + realPageCount else mod
}

internal fun computeCircularPanoramaPageOffset(
    currentPage: Int,
    currentPageOffsetFraction: Float,
    realPageCount: Int
): Float {
    if (realPageCount <= 1) return 0f
    val logicalPage = wrapPanoramaPageIndex(currentPage, realPageCount)
    val raw = logicalPage.toFloat() + currentPageOffsetFraction
    val n = realPageCount.toFloat()
    val wrapped = ((raw % n) + n) % n
    val lastPageIndex = (realPageCount - 1).toFloat()
    if (wrapped <= lastPageIndex) return wrapped
    val t = (wrapped - lastPageIndex).coerceIn(0f, 1f)
    val smooth = t * t * (3f - 2f * t)
    return lastPageIndex * (1f - smooth)
}

internal data class CircularPanoramaTitleOffsets(
    val primarySwipeOffsetPx: Float,
    val incomingSwipeOffsetPx: Float,
    val showIncoming: Boolean
)

internal fun computeCircularPanoramaTitleOffsetsPx(
    currentPage: Int,
    currentPageOffsetFraction: Float,
    realPageCount: Int,
    containerWidthPx: Float,
    pageStridePx: Float,
    titleWidthPx: Float,
    startPaddingPx: Float,
    titleLength: Int,
    parallaxMultiplier: Float
): CircularPanoramaTitleOffsets {
    val lastPageIndex = (realPageCount - 1).coerceAtLeast(0)
    if (realPageCount <= 1 || containerWidthPx <= 0f) {
        return CircularPanoramaTitleOffsets(0f, 0f, showIncoming = false)
    }
    val logicalPage = wrapPanoramaPageIndex(currentPage, realPageCount)
    val raw = logicalPage.toFloat() + currentPageOffsetFraction
    val n = realPageCount.toFloat()
    val wrapped = ((raw % n) + n) % n
    val lastPageFloat = lastPageIndex.toFloat()
    if (wrapped <= lastPageFloat) {
        val primary = computePanoramaTitleSwipeOffsetPx(
            pageOffset = wrapped,
            lastPageIndex = lastPageIndex,
            pageStridePx = pageStridePx,
            titleWidthPx = titleWidthPx,
            startPaddingPx = startPaddingPx,
            titleLength = titleLength,
            parallaxMultiplier = parallaxMultiplier
        )
        return CircularPanoramaTitleOffsets(
            primarySwipeOffsetPx = primary,
            incomingSwipeOffsetPx = containerWidthPx,
            showIncoming = false
        )
    }
    val wrapFraction = (wrapped - lastPageFloat).coerceIn(0f, 1f)
    val lastTabSwipeOffsetPx = computePanoramaTitleSwipeOffsetPx(
        pageOffset = lastPageFloat,
        lastPageIndex = lastPageIndex,
        pageStridePx = pageStridePx,
        titleWidthPx = titleWidthPx,
        startPaddingPx = startPaddingPx,
        titleLength = titleLength,
        parallaxMultiplier = parallaxMultiplier
    )
    val exitTravelPx = maxOf(containerWidthPx, startPaddingPx + titleWidthPx + lastTabSwipeOffsetPx)
    val primary = lastTabSwipeOffsetPx - wrapFraction * exitTravelPx
    val incoming = (1f - wrapFraction) * containerWidthPx
    return CircularPanoramaTitleOffsets(
        primarySwipeOffsetPx = primary,
        incomingSwipeOffsetPx = incoming,
        showIncoming = true
    )
}

/**
 * Computes the horizontal swipe parallax offset for the Home Panorama title ("melody").
 * Moves slowly left across panorama pages while mathematically guaranteeing that at least
 * the last 2.5 characters (>= 45% of measured width) remain visible on the last panorama tab
 * regardless of screen width or parallax multiplier.
 */
internal fun computePanoramaTitleSwipeOffsetPx(
    pageOffset: Float,
    lastPageIndex: Int,
    pageStridePx: Float,
    titleWidthPx: Float,
    startPaddingPx: Float,
    titleLength: Int,
    parallaxMultiplier: Float
): Float {
    if (titleWidthPx <= 0f || lastPageIndex <= 0) return 0f
    val charBasedFraction = if (titleLength > 0) {
        (PANORAMA_TITLE_MIN_VISIBLE_CHARS / titleLength.toFloat()).coerceIn(0f, 1f)
    } else {
        PANORAMA_TITLE_MIN_VISIBLE_FRACTION
    }
    val minVisibleFraction = maxOf(charBasedFraction, PANORAMA_TITLE_MIN_VISIBLE_FRACTION)
    val minVisibleWidthPx = titleWidthPx * minVisibleFraction
    val maxLeftTravelPx = (startPaddingPx + titleWidthPx - minVisibleWidthPx).coerceAtLeast(0f)
    val rawTravelPerPage = pageStridePx * WP8_PARALLAX_TITLE_SWIPE_RATIO * parallaxMultiplier.coerceAtLeast(0f)
    val cappedTravelPerPage = (maxLeftTravelPx / lastPageIndex.toFloat()).coerceAtMost(rawTravelPerPage)
    val clampedOffset = pageOffset.coerceIn(0f, lastPageIndex.toFloat())
    return -clampedOffset * cappedTravelPerPage
}

internal fun computePivotScrollTarget(
    tabPositions: FloatArray,
    currentPage: Int,
    currentPageOffsetFraction: Float,
    maxScroll: Int
): Int? {
    if (tabPositions.isEmpty() || maxScroll == Int.MAX_VALUE || maxScroll < 0) return null
    val baseX = tabPositions[0]
    if (baseX < 0f) return null
    val lastIdx = tabPositions.lastIndex
    val offset = (currentPage + currentPageOffsetFraction).coerceIn(0f, lastIdx.toFloat())
    val floorIdx = floor(offset).toInt().coerceIn(0, lastIdx)
    val ceilIdx = ceil(offset).toInt().coerceIn(0, lastIdx)
    val x0 = tabPositions[floorIdx]
    val x1 = tabPositions[ceilIdx]
    if (x0 < 0f || x1 < 0f) return null
    val frac = offset - floorIdx
    val targetX = x0 + (x1 - x0) * frac
    return (targetX - baseX).roundToInt().coerceIn(0, maxScroll)
}

@Composable
fun rememberMetroPivotFlingBehavior(
    pagerState: PagerState,
    motionConfig: MetroMotionConfig = LocalMetroMotionConfig.current
): TargetedFlingBehavior {
    val settleMs = motionConfig.scaleDuration(WP8_PIVOT_SWIPE_SETTLE_MS, isPage = true)
    return PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = if (motionConfig.enabled && settleMs > 0) {
            tween(durationMillis = settleMs, easing = MetroPivotEaseOut)
        } else {
            snap()
        }
    )
}

/**
 * Windows Phone 8.1 Pivot header strip:
 * - Optional small uppercase header label (11.sp SemiBold) above the tabs
 * - Classic 56.sp SemiLight lowercase typography
 * - Finger-tracked opacity (100% active -> 40% inactive) in graphicsLayer phase
 * - Smooth horizontal scroll glide synchronized with PagerState
 * - Trailing spacer sized to at least viewport width so even the last tabs align cleanly to the left edge
 */
@Composable
private fun MetroLandscapeTopHeader(
    title: String,
    tabs: List<String>,
    activeTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    onBack: (() -> Unit)? = null,
    titleTrailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val tabAnimMs = motionConfig.scaleDuration(220)
    var tabMenuOpen by remember { mutableStateOf(false) }
    val safeIndex = activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val activeLabel = tabs.getOrElse(safeIndex) { "" }.lowercase()

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .metroTurnstileItem()
            .padding(
                start = if (onBack != null) 8.dp else 20.dp,
                end = 16.dp,
                top = 2.dp,
                bottom = 2.dp
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackgroundMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (title.isNotBlank()) {
                Text(
                    text = title.lowercase(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 36.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.0).sp
                    ),
                    color = colors.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (titleTrailingContent != null) {
                Spacer(Modifier.width(10.dp))
                titleTrailingContent()
            }
        }

        if (tabs.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            val popupOffsetYPx = with(LocalDensity.current) { 34.dp.roundToPx() }
            Box(contentAlignment = Alignment.BottomEnd) {
                AnimatedContent(
                    targetState = activeLabel,
                    transitionSpec = {
                        if (!animationsActive || tabAnimMs <= 0) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(tabAnimMs, easing = MetroEaseOut)) +
                                slideInVertically(tween(tabAnimMs, easing = MetroEaseOut)) { it / 3 }) togetherWith
                                (fadeOut(tween((tabAnimMs * 0.75f).roundToInt().coerceAtLeast(1), easing = MetroEaseIn)) +
                                    slideOutVertically(tween((tabAnimMs * 0.75f).roundToInt().coerceAtLeast(1), easing = MetroEaseIn)) { -it / 3 })
                        } using SizeTransform(clip = false)
                    },
                    label = "landscapeTopRightTab",
                    modifier = Modifier
                        .clipToBounds()
                        .clickable { tabMenuOpen = !tabMenuOpen }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) { tabText ->
                    Text(
                        text = tabText,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = MetroSemiLight,
                            letterSpacing = 0.sp
                        ),
                        color = if (tabMenuOpen) colors.accent else colors.onBackground,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (tabMenuOpen) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, popupOffsetYPx),
                        onDismissRequest = { tabMenuOpen = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(196.dp)
                                .border(2.dp, colors.accent, RectangleShape)
                                .background(colors.background)
                        ) {
                            tabs.forEachIndexed { idx, tab ->
                                val isSelected = idx == safeIndex
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isSelected) colors.accent else Color.Transparent)
                                        .clickable {
                                            tabMenuOpen = false
                                            onSelectTab(idx)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = tab.lowercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) colors.onAccent else colors.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetroPivotHeader(
    tabs: List<String>,
    pagerState: PagerState,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    circular: Boolean = false
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val isCircular = circular && tabs.size > 1

    if (isCompactLandscape && tabs.isNotEmpty()) {
        val activeTabIndex = if (isCircular) {
            wrapPanoramaPageIndex(pagerState.currentPage, tabs.size)
        } else {
            pagerState.currentPage.coerceIn(0, tabs.lastIndex)
        }
        MetroLandscapeTopHeader(
            title = (title ?: "").lowercase(),
            tabs = tabs,
            activeTabIndex = activeTabIndex,
            onSelectTab = onSelectTab,
            onBack = onBack,
            modifier = modifier
        )
        return
    }

    val totalSlots = if (isCircular) tabs.size * 3 else tabs.size
    val tabPositions = remember(tabs, isCircular) { FloatArray(totalSlots) { -1f } }
    val maxScrollPx = remember(tabs, isCircular) { FloatArray(1) }

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        if (title != null || onBack != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .metroTurnstileItem()
                    .padding(
                        start = if (onBack != null) 8.dp else 20.dp,
                        top = if (isCompactLandscape) 2.dp else 6.dp,
                        bottom = if (isCompactLandscape) 0.dp else 2.dp
                    )
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onBackgroundMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (title != null) {
                    Text(
                        text = title.uppercase(),
                        style = MetroEyebrowStyle,
                        color = colors.onBackground
                    )
                }
            }
        }

        val pivotTabStyle = if (isCompactLandscape) {
            MetroPivotTabStyle.copy(fontSize = 32.sp, lineHeight = 36.sp)
        } else {
            MetroPivotTabStyle
        }
        val horizontalPaddingDp = 20.dp
        val verticalPaddingDp = if (isCompactLandscape) 0.dp else 2.dp
        val tabSpacingDp = if (isCompactLandscape) 18.dp else 24.dp
        // Compute all tab positions synchronously during Layout and translate strictly inside
        // graphicsLayer so Frame 0 (including Turnstile pre-composition) renders the active tab
        // aligned at 20.dp with zero coroutine scroll lag, zero MutableState churn, and zero flicker.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .metroTurnstileItem()
                .clipToBounds()
                .padding(vertical = verticalPaddingDp)
        ) {
            Layout(
                content = {
                    for (slotIndex in 0 until totalSlots) {
                        val logicalIndex = if (isCircular) slotIndex % tabs.size else slotIndex
                        val tab = tabs[logicalIndex]
                        Text(
                            text = tab.lowercase(),
                            style = pivotTabStyle,
                            color = colors.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .graphicsLayer {
                                    val distance = if (isCircular) {
                                        val logicalBase = wrapPanoramaPageIndex(pagerState.currentPage, tabs.size)
                                        val raw = logicalBase.toFloat() + pagerState.currentPageOffsetFraction
                                        val n = tabs.size.toFloat()
                                        val wrapped = ((raw % n) + n) % n
                                        val targetIndex = tabs.size.toFloat() + wrapped
                                        minOf(
                                            abs(targetIndex - slotIndex),
                                            abs((targetIndex - tabs.size) - slotIndex)
                                        ).coerceIn(0f, 1f)
                                    } else {
                                        val pageOffset = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                        abs(pageOffset - slotIndex).coerceIn(0f, 1f)
                                    }
                                    alpha = 1f - 0.62f * distance
                                }
                                .clickable { onSelectTab(logicalIndex) }
                                .padding(vertical = 2.dp)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        clip = false
                        val targetScroll = if (tabs.isEmpty()) {
                            0f
                        } else if (isCircular) {
                            val logicalBase = wrapPanoramaPageIndex(pagerState.currentPage, tabs.size)
                            val raw = logicalBase.toFloat() + pagerState.currentPageOffsetFraction
                            val n = tabs.size.toFloat()
                            val wrapped = ((raw % n) + n) % n
                            val targetIndex = tabs.size.toFloat() + wrapped
                            val floorIdx = floor(targetIndex).toInt().coerceIn(0, totalSlots - 1)
                            val ceilIdx = ceil(targetIndex).toInt().coerceIn(0, totalSlots - 1)
                            val x0 = tabPositions[floorIdx]
                            val x1 = tabPositions[ceilIdx]
                            if (x0 < 0f || x1 < 0f) {
                                0f
                            } else {
                                val frac = targetIndex - floorIdx
                                (x0 + (x1 - x0) * frac).coerceIn(0f, maxScrollPx[0])
                            }
                        } else {
                            computePivotScrollTarget(
                                tabPositions = tabPositions,
                                currentPage = pagerState.currentPage,
                                currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                                maxScroll = maxScrollPx[0].roundToInt()
                            )?.toFloat() ?: 0f
                        }
                        translationX = -targetScroll
                    }
            ) { measurables, constraints ->
                val startPadPx = horizontalPaddingDp.roundToPx()
                val endPadPx = horizontalPaddingDp.roundToPx()
                val spacingPx = tabSpacingDp.roundToPx()
                val childConstraints = constraints.copy(
                    minWidth = 0,
                    maxWidth = androidx.compose.ui.unit.Constraints.Infinity,
                    minHeight = 0
                )
                val placeables = ArrayList<androidx.compose.ui.layout.Placeable>(measurables.size)
                var cursorX = 0
                var maxHeight = 0
                measurables.forEachIndexed { index, measurable ->
                    val p = measurable.measure(childConstraints)
                    placeables.add(p)
                    if (index < tabPositions.size) {
                        tabPositions[index] = cursorX.toFloat()
                    }
                    cursorX += p.width
                    if (index < measurables.lastIndex) {
                        cursorX += spacingPx
                    }
                    if (p.height > maxHeight) {
                        maxHeight = p.height
                    }
                }
                val totalContentWidth = startPadPx + cursorX + endPadPx
                val viewportWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else totalContentWidth
                maxScrollPx[0] = (totalContentWidth - viewportWidth).coerceAtLeast(0).toFloat()
                layout(viewportWidth, maxHeight) {
                    placeables.forEachIndexed { index, placeable ->
                        val x = startPadPx + (tabPositions.getOrNull(index)?.roundToInt() ?: 0)
                        val y = (maxHeight - placeable.height) / 2
                        placeable.placeRelative(x = x, y = y)
                    }
                }
            }
        }
    }
}

/**
 * Classic Windows Phone 8.1 outlined button:
 * Sharp 0dp corners, 2dp border, transparent background, 44dp min height,
 * and dead-centered text with font padding trimmed for exact vertical alignment.
 */
@Composable
fun MetroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    accent: Boolean = false,
    uppercase: Boolean = false,
    maxLines: Int = 2,
    enabled: Boolean = true
) {
    val colors = LocalMetroColors.current
    val borderColor = when {
        !enabled -> colors.onBackgroundMuted.copy(alpha = 0.45f)
        selected || accent -> colors.accent
        else -> colors.onBackground
    }
    val contentColor = when {
        !enabled -> colors.onBackgroundMuted
        selected || accent -> colors.accent
        else -> colors.onBackground
    }
    val bgColor = if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent
    val buttonTextStyle = if (uppercase) {
        MaterialTheme.typography.labelLarge
    } else {
        MaterialTheme.typography.titleMedium
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .border(2.dp, borderColor, RectangleShape)
            .background(bgColor)
            .metroTilt(enabled = enabled, onClick = if (enabled) onClick else null)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = if (uppercase) text.uppercase() else text.lowercase(),
                style = buttonTextStyle,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class MetroAppBarAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val active: Boolean = false
)

data class MetroBottomBarConfig(
    val primaryActions: List<MetroAppBarAction> = emptyList(),
    val secondaryActions: List<MetroAppBarAction> = emptyList(),
    val hideOverflow: Boolean = false
)

val LocalMetroBottomBarRegistrar = androidx.compose.runtime.staticCompositionLocalOf<((MetroBottomBarConfig) -> Unit)?> { null }

/**
 * Thin-stroke geometric Windows Phone Metro icons for AppBar circular buttons.
 */
object MetroIcons {
    val Lyrics: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetroLyrics",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                // Top short quote bar + 3 crisp lyric lines
                moveTo(4f, 6f); lineTo(12f, 6f)
                moveTo(4f, 10.5f); lineTo(20f, 10.5f)
                moveTo(4f, 14.5f); lineTo(17f, 14.5f)
                moveTo(4f, 18.5f); lineTo(13f, 18.5f)
            }
        }.build()
    }

    val SleepTimer: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetroSleepTimer",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                // Minimal geometric crescent
                moveTo(14.5f, 4.5f)
                arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, x1 = 19.5f, y1 = 15.0f)
                arcTo(6.0f, 6.0f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 14.5f, y1 = 4.5f)
                close()
            }
        }.build()
    }

    val TrackInfo: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetroTrackInfo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Crisp Metro 'i' dot
                moveTo(11f, 5f)
                lineTo(13f, 5f)
                lineTo(13f, 7.2f)
                lineTo(11f, 7.2f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Butt
            ) {
                // Crisp Metro 'i' stem
                moveTo(12f, 10f)
                lineTo(12f, 19f)
            }
        }.build()
    }

    val Wp10Previous: ImageVector by lazy {
        ImageVector.Builder(
            name = "Wp10Previous",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                moveTo(5.5f, 5.5f)
                lineTo(5.5f, 18.5f)
                moveTo(18.5f, 5.5f)
                lineTo(8.5f, 12f)
                lineTo(18.5f, 18.5f)
                close()
            }
        }.build()
    }

    val Wp10Play: ImageVector by lazy {
        ImageVector.Builder(
            name = "Wp10Play",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                moveTo(7f, 4.5f)
                lineTo(19.5f, 12f)
                lineTo(7f, 19.5f)
                close()
            }
        }.build()
    }

    val Wp10Pause: ImageVector by lazy {
        ImageVector.Builder(
            name = "Wp10Pause",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Square
            ) {
                moveTo(7.5f, 5f)
                lineTo(7.5f, 19f)
                moveTo(16.5f, 5f)
                lineTo(16.5f, 19f)
            }
        }.build()
    }

    val Wp10Next: ImageVector by lazy {
        ImageVector.Builder(
            name = "Wp10Next",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                moveTo(5.5f, 5.5f)
                lineTo(15.5f, 12f)
                lineTo(5.5f, 18.5f)
                close()
                moveTo(18.5f, 5.5f)
                lineTo(18.5f, 18.5f)
            }
        }.build()
    }

    val Recents: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetroRecents",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                // Counter-clockwise history arc (~285 deg) + crisp 90-deg Metro arrow
                moveTo(7.0f, 7.8f)
                arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 6.7f, y1 = 15.7f)
                moveTo(6.8f, 4.9f)
                lineTo(6.8f, 8.0f)
                lineTo(9.9f, 8.0f)
                // Crisp geometric clock hands
                moveTo(12f, 8.2f)
                lineTo(12f, 12.2f)
                lineTo(15.2f, 14.0f)
            }
        }.build()
    }

    val Favorites: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetroFavorites",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter
            ) {
                // Crisp geometric WP8 outlined heart
                moveTo(12f, 18.6f)
                lineTo(5.8f, 12.4f)
                curveTo(4.0f, 10.6f, 4.0f, 7.6f, 5.9f, 5.9f)
                curveTo(7.6f, 4.4f, 10.3f, 4.6f, 12f, 6.8f)
                curveTo(13.7f, 4.6f, 16.4f, 4.4f, 18.1f, 5.9f)
                curveTo(20.0f, 7.6f, 20.0f, 10.6f, 18.2f, 12.4f)
                close()
            }
        }.build()
    }
}

/**
 * Classic Windows Phone 8.1 bottom Application Bar:
 * - Circular 1.5dp outline icon buttons stay pinned at the top of the bar
 * - "..." button is always visible on the right
 * - Tapping "..." expands the bar cleanly downward to reveal centered lowercase labels and secondary actions
 */
@Composable
fun MetroAppBar(
    primaryActions: List<MetroAppBarAction>,
    secondaryActions: List<MetroAppBarAction> = emptyList(),
    hideOverflow: Boolean = false,
    iconAlpha: () -> Float = { 1f },
    iconTranslationYDp: () -> Float = { 0f },
    collapseSignal: Int = 0,
    onExpandedChange: (Boolean) -> Unit = {},
    vertical: Boolean = false,
    suppressSlotTransitions: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val isCompactLandscape = rememberIsCompactLandscape()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val iconOutMs = motionConfig.scaleDuration(140, isPage = false)
    val iconInDelayMs = motionConfig.scaleDelay(70L, isPage = false)
    val iconInMs = motionConfig.scaleDuration(230, isPage = false)
    val iconFadeInMs = motionConfig.scaleDuration(130, isPage = false)
    val iconBounceEasing = remember { MetroSlowBackEasing(anticipation = 0f, overshoot = 0.16f) }
    val labelExpandMs = motionConfig.scaleDuration(260, isPage = false)
    val labelFadeInMs = motionConfig.scaleDuration(200, isPage = false)
    val labelShrinkMs = motionConfig.scaleDuration(220, isPage = false)
    val labelFadeOutMs = motionConfig.scaleDuration(160, isPage = false)
    val drawerExpandMs = motionConfig.scaleDuration(260, isPage = false)
    val drawerFadeInMs = motionConfig.scaleDuration(220, isPage = false)
    val drawerShrinkMs = motionConfig.scaleDuration(220, isPage = false)
    val drawerFadeOutMs = motionConfig.scaleDuration(180, isPage = false)
    val dragThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    var expanded by remember { mutableStateOf(false) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(collapseSignal) {
        if (collapseSignal > 0) {
            expanded = false
        }
    }

    LaunchedEffect(expanded) {
        onExpandedChange(expanded)
    }

    BackHandler(enabled = expanded) {
        expanded = false
    }

    val showOverflow = !hideOverflow && secondaryActions.isNotEmpty()
    val visiblePrimary = primaryActions.take(4)

    if (vertical) {
        val expandedBarWidth = if (showOverflow) 268.dp else 80.dp
        val barWidth by animateDpAsState(
            targetValue = if (expanded) expandedBarWidth else 56.dp,
            animationSpec = if (!animationsActive || (drawerExpandMs <= 0 && drawerShrinkMs <= 0)) {
                snap()
            } else {
                tween(
                    durationMillis = if (expanded) drawerExpandMs else drawerShrinkMs,
                    easing = if (expanded) MetroEaseOut else MetroEaseIn
                )
            },
            label = "verticalMetroAppBarWidth"
        )
        val railWidth by animateDpAsState(
            targetValue = if (expanded) 76.dp else 56.dp,
            animationSpec = if (!animationsActive || (drawerExpandMs <= 0 && drawerShrinkMs <= 0)) {
                snap()
            } else {
                tween(
                    durationMillis = if (expanded) drawerExpandMs else drawerShrinkMs,
                    easing = if (expanded) MetroEaseOut else MetroEaseIn
                )
            },
            label = "verticalMetroAppBarRailWidth"
        )
        var dragDeltaX by remember { mutableFloatStateOf(0f) }

        Box(
            modifier = modifier
                .fillMaxHeight()
                .background(colors.appBarBackground)
                .pointerInput(dragThresholdPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragDeltaX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragDeltaX += dragAmount
                        },
                        onDragEnd = {
                            if (dragDeltaX < -dragThresholdPx) {
                                expanded = true
                            } else if (dragDeltaX > dragThresholdPx) {
                                expanded = false
                            }
                            dragDeltaX = 0f
                        },
                        onDragCancel = { dragDeltaX = 0f }
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
        ) {
            Row(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight()
            ) {
                // Left rail: "..." button at top + vertically centered primary icons (with small labels underneath when expanded)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                ) {
                    if (showOverflow) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 8.dp, bottom = 4.dp)
                                .size(width = 40.dp, height = 28.dp)
                                .graphicsLayer {
                                    alpha = iconAlpha()
                                    translationX = iconTranslationYDp().dp.toPx()
                                }
                                .metroTilt(enabled = animationsActive, onClick = { expanded = !expanded })
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .background(colors.onBackground, CircleShape)
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (expanded) 10.dp else 14.dp, Alignment.CenterVertically),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                                .graphicsLayer {
                                    alpha = iconAlpha()
                                    translationX = iconTranslationYDp().dp.toPx()
                                }
                        ) {
                            visiblePrimary.forEachIndexed { idx, action ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clipToBounds()
                                ) {
                                    AnimatedContent(
                                        targetState = action,
                                        contentKey = { it.label },
                                        transitionSpec = {
                                            if (!animationsActive || suppressSlotTransitions || (iconOutMs <= 0 && iconInMs <= 0)) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                (slideInVertically(
                                                    animationSpec = tween(
                                                        durationMillis = iconInMs,
                                                        delayMillis = iconInDelayMs.toInt(),
                                                        easing = iconBounceEasing
                                                    ),
                                                    initialOffsetY = { (it * 1.15f).roundToInt() }
                                                ) + fadeIn(
                                                    animationSpec = tween(
                                                        durationMillis = iconFadeInMs,
                                                        delayMillis = iconInDelayMs.toInt(),
                                                        easing = MetroEaseOut
                                                    )
                                                )) togetherWith (slideOutVertically(
                                                    animationSpec = tween(
                                                        durationMillis = iconOutMs,
                                                        easing = MetroEaseIn
                                                    ),
                                                    targetOffsetY = { -(it * 0.85f).roundToInt() }
                                                ) + fadeOut(
                                                    animationSpec = tween(
                                                        durationMillis = iconOutMs,
                                                        easing = MetroEaseIn
                                                    )
                                                )) using SizeTransform(clip = false)
                                            }
                                        },
                                        label = "verticalAppBarSlot_$idx"
                                    ) { item ->
                                        val tint = if (item.active) colors.accent else colors.onBackground
                                        val btnInteraction = remember { MutableInteractionSource() }
                                        val isBtnPressed by btnInteraction.collectIsPressedAsState()
                                        val btnPress = remember { Animatable(0f) }
                                        LaunchedEffect(btnInteraction, animationsActive) {
                                            if (!animationsActive) {
                                                btnPress.snapTo(0f)
                                                return@LaunchedEffect
                                            }
                                            btnInteraction.interactions.collect { interaction ->
                                                when (interaction) {
                                                    is PressInteraction.Press -> {
                                                        val d = motionConfig.scaleDuration(80)
                                                        if (d <= 0) btnPress.snapTo(1f)
                                                        else btnPress.animateTo(1f, tween(d, easing = MetroEaseOut))
                                                    }
                                                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                                                        val d = motionConfig.scaleDuration(135)
                                                        if (d <= 0) btnPress.snapTo(0f)
                                                        else btnPress.animateTo(0f, tween(d, easing = MetroEaseOut))
                                                    }
                                                }
                                            }
                                        }
                                        val iconTint = if (isBtnPressed) colors.onAccent else tint
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    interactionSource = btnInteraction,
                                                    indication = null
                                                ) {
                                                    haptics.tap()
                                                    expanded = false
                                                    item.onClick()
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .graphicsLayer {
                                                        val s = 1f - 0.08f * btnPress.value
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                    .drawBehind {
                                                        val p = if (animationsActive) btnPress.value else if (isBtnPressed) 1f else 0f
                                                        val strokePx = 1.5.dp.toPx()
                                                        val radius = (size.minDimension - strokePx) * 0.5f
                                                        if (p > 0.005f) {
                                                            drawCircle(
                                                                color = colors.accent.copy(alpha = p),
                                                                radius = radius
                                                            )
                                                        }
                                                        drawCircle(
                                                            color = lerp(tint, colors.accent, p),
                                                            radius = radius,
                                                            style = Stroke(width = strokePx)
                                                        )
                                                    }
                                            ) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = item.label,
                                                    tint = iconTint,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            AnimatedVisibility(
                                                visible = expanded,
                                                enter = if (!animationsActive || labelExpandMs <= 0) {
                                                    EnterTransition.None
                                                } else {
                                                    expandVertically(
                                                        animationSpec = tween(labelExpandMs, easing = MetroEaseOut),
                                                        expandFrom = Alignment.Top
                                                    ) + fadeIn(tween(labelFadeInMs, easing = MetroEaseOut))
                                                },
                                                exit = if (!animationsActive || labelShrinkMs <= 0) {
                                                    ExitTransition.None
                                                } else {
                                                    shrinkVertically(
                                                        animationSpec = tween(labelShrinkMs, easing = MetroEaseIn),
                                                        shrinkTowards = Alignment.Top
                                                    ) + fadeOut(tween(labelFadeOutMs, easing = MetroEaseIn))
                                                }
                                            ) {
                                                Text(
                                                    text = item.label.lowercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    color = tint.copy(alpha = 0.85f),
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(top = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Right column: hidden secondary actions revealed to the right of the primary icons
                AnimatedVisibility(
                    visible = expanded && showOverflow,
                    enter = if (!animationsActive || drawerExpandMs <= 0) {
                        EnterTransition.None
                    } else {
                        expandHorizontally(
                            animationSpec = tween(drawerExpandMs, easing = MetroEaseOut),
                            expandFrom = Alignment.Start
                        ) + fadeIn(tween(drawerFadeInMs, easing = MetroEaseOut))
                    },
                    exit = if (!animationsActive || drawerShrinkMs <= 0) {
                        ExitTransition.None
                    } else {
                        shrinkHorizontally(
                            animationSpec = tween(drawerShrinkMs, easing = MetroEaseIn),
                            shrinkTowards = Alignment.Start
                        ) + fadeOut(tween(drawerFadeOutMs, easing = MetroEaseIn))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(vertical = 12.dp)
                                .width(1.dp)
                                .background(colors.border)
                        )
                        Column(
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            secondaryActions.forEach { item ->
                                Text(
                                    text = item.label.lowercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expanded = false
                                            item.onClick()
                                        }
                                        .padding(vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.appBarBackground)
            .pointerInput(dragThresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = { dragDeltaY = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragDeltaY += dragAmount
                    },
                    onDragEnd = {
                        if (dragDeltaY < -dragThresholdPx) {
                            expanded = true
                        } else if (dragDeltaY > dragThresholdPx) {
                            expanded = false
                        }
                        dragDeltaY = 0f
                    },
                    onDragCancel = { dragDeltaY = 0f }
                )
            }
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        val useWeightedSlots = visiblePrimary.size >= 4
        val slotWidth = 64.dp
        val slotSpacing = if (useWeightedSlots) 4.dp else 16.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .padding(horizontal = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .then(if (useWeightedSlots) Modifier.fillMaxWidth() else Modifier)
                    .align(Alignment.TopCenter)
                    .padding(
                        horizontal = if (showOverflow) 44.dp else if (useWeightedSlots) 8.dp else 16.dp,
                        vertical = if (isCompactLandscape) 6.dp else 11.dp
                    )
                    .graphicsLayer {
                        alpha = iconAlpha()
                        translationY = iconTranslationYDp().dp.toPx()
                    },
                horizontalArrangement = Arrangement.spacedBy(slotSpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                visiblePrimary.forEachIndexed { idx, action ->
                    Box(
                        modifier = if (useWeightedSlots) Modifier.weight(1f) else Modifier.width(slotWidth),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        AnimatedContent(
                            targetState = action,
                            contentKey = { it.label },
                            transitionSpec = {
                                if (!animationsActive || suppressSlotTransitions || (iconOutMs <= 0 && iconInMs <= 0)) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    (slideInVertically(
                                        animationSpec = tween(
                                            durationMillis = iconInMs,
                                            delayMillis = iconInDelayMs.toInt(),
                                            easing = iconBounceEasing
                                        ),
                                        initialOffsetY = { (it * 1.15f).roundToInt() }
                                    ) + fadeIn(
                                        animationSpec = tween(
                                            durationMillis = iconFadeInMs,
                                            delayMillis = iconInDelayMs.toInt(),
                                            easing = MetroEaseOut
                                        )
                                    )) togetherWith (slideOutVertically(
                                        animationSpec = tween(
                                            durationMillis = iconOutMs,
                                            easing = MetroEaseIn
                                        ),
                                        targetOffsetY = { -(it * 0.85f).roundToInt() }
                                    ) + fadeOut(
                                        animationSpec = tween(
                                            durationMillis = iconOutMs,
                                            easing = MetroEaseIn
                                        )
                                    )) using SizeTransform(clip = false)
                                }
                            },
                            label = "appBarSlot_$idx"
                        ) { item ->
                            val tint = if (item.active) colors.accent else colors.onBackground
                            val btnInteraction = remember { MutableInteractionSource() }
                            val isBtnPressed by btnInteraction.collectIsPressedAsState()
                            val btnPress = remember { Animatable(0f) }
                            LaunchedEffect(btnInteraction, animationsActive) {
                                if (!animationsActive) {
                                    btnPress.snapTo(0f)
                                    return@LaunchedEffect
                                }
                                btnInteraction.interactions.collect { interaction ->
                                    when (interaction) {
                                        is PressInteraction.Press -> {
                                            val d = motionConfig.scaleDuration(80)
                                            if (d <= 0) btnPress.snapTo(1f)
                                            else btnPress.animateTo(1f, tween(d, easing = MetroEaseOut))
                                        }
                                        is PressInteraction.Release, is PressInteraction.Cancel -> {
                                            val d = motionConfig.scaleDuration(135)
                                            if (d <= 0) btnPress.snapTo(0f)
                                            else btnPress.animateTo(0f, tween(d, easing = MetroEaseOut))
                                        }
                                    }
                                }
                            }
                            val iconTint = if (isBtnPressed) colors.onAccent else tint
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = btnInteraction,
                                        indication = null
                                    ) {
                                        haptics.tap()
                                        expanded = false
                                        item.onClick()
                                    }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (isCompactLandscape) 30.dp else 34.dp)
                                        .graphicsLayer {
                                            val s = 1f - 0.08f * btnPress.value
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .drawBehind {
                                            val p = if (animationsActive) btnPress.value else if (isBtnPressed) 1f else 0f
                                            val strokePx = 1.5.dp.toPx()
                                            val radius = (size.minDimension - strokePx) * 0.5f
                                            if (p > 0.005f) {
                                                drawCircle(
                                                    color = colors.accent.copy(alpha = p),
                                                    radius = radius
                                                )
                                            }
                                            drawCircle(
                                                color = lerp(tint, colors.accent, p),
                                                radius = radius,
                                                style = Stroke(width = strokePx)
                                            )
                                        }
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                        tint = iconTint,
                                        modifier = Modifier.size(if (isCompactLandscape) 16.dp else 18.dp)
                                    )
                                }
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = if (!animationsActive || labelExpandMs <= 0) {
                                        EnterTransition.None
                                    } else {
                                        expandVertically(
                                            animationSpec = tween(labelExpandMs, easing = MetroEaseOut),
                                            expandFrom = Alignment.Top
                                        ) + fadeIn(tween(labelFadeInMs, easing = MetroEaseOut))
                                    },
                                    exit = if (!animationsActive || labelShrinkMs <= 0) {
                                        ExitTransition.None
                                    } else {
                                        shrinkVertically(
                                            animationSpec = tween(labelShrinkMs, easing = MetroEaseIn),
                                            shrinkTowards = Alignment.Top
                                        ) + fadeOut(tween(labelFadeOutMs, easing = MetroEaseIn))
                                    }
                                ) {
                                    Text(
                                        text = item.label.lowercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        color = tint.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showOverflow) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (isCompactLandscape) 4.dp else 7.dp, end = 4.dp)
                        .size(width = 40.dp, height = 24.dp)
                        .graphicsLayer {
                            alpha = iconAlpha()
                            translationY = iconTranslationYDp().dp.toPx()
                        }
                        .metroTilt(enabled = animationsActive, onClick = { expanded = !expanded })
                        .padding(top = 2.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(colors.onBackground, CircleShape)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && showOverflow,
            enter = if (!animationsActive || drawerExpandMs <= 0) {
                EnterTransition.None
            } else {
                expandVertically(
                    animationSpec = tween(drawerExpandMs, easing = MetroEaseOut),
                    expandFrom = Alignment.Top
                ) + fadeIn(tween(drawerFadeInMs, easing = MetroEaseOut))
            },
            exit = if (!animationsActive || drawerShrinkMs <= 0) {
                ExitTransition.None
            } else {
                shrinkVertically(
                    animationSpec = tween(drawerShrinkMs, easing = MetroEaseIn),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(tween(drawerFadeOutMs, easing = MetroEaseIn))
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (isCompactLandscape) 160.dp else 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = if (isCompactLandscape) 4.dp else 8.dp)
            ) {
                secondaryActions.forEach { item ->
                    Text(
                        text = item.label.lowercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded = false
                                item.onClick()
                            }
                            .padding(vertical = if (isCompactLandscape) 8.dp else 12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Windows Phone 8.1 Album Live Tile ("Peek" cycle):
 * - Album Name sits cleanly below the square tile.
 * - Inside the tile:
 *   1. Full square album cover (0%)
 *   2. Cover slides up slightly (~36%) to peek the Album Artist on the album-art accent face
 *   3. Cover slides all the way up (100%) to reveal the full Album Artist & track count
 *   4. Cover slides back down (0%) to show the full album cover
 * Each tile uses an independent randomized schedule so tiles never synchronize.
 */
internal const val LIVE_TILE_SLIDE_MS = 1100
internal const val LIVE_TILE_FADE_MS = 600
internal const val LIVE_TILE_INITIAL_DELAY_MIN_MS = 600L
internal const val LIVE_TILE_INITIAL_DELAY_MAX_MS = 4800L
internal const val LIVE_TILE_PEEK_HOLD_MIN_MS = 2500L
internal const val LIVE_TILE_PEEK_HOLD_MAX_MS = 4500L
internal const val LIVE_TILE_REST_HOLD_MIN_MS = 3500L
internal const val LIVE_TILE_REST_HOLD_MAX_MS = 6500L
internal const val LIVE_TILE_FLIP_HOLD_MS = 4500L

/**
 * Crisp Windows Phone 8 / Metro angled pin icon (flat geometric thumbtack at 45°).
 */
val MetroPinIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MetroPinIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            // Angled flat top bar
            moveTo(14.5f, 2.5f)
            lineTo(21.5f, 9.5f)
            lineTo(19.8f, 11.2f)
            lineTo(18.5f, 9.9f)
            lineTo(14.2f, 14.2f)
            // Wide flat flange
            lineTo(15.6f, 15.6f)
            lineTo(14.0f, 17.2f)
            lineTo(10.6f, 13.8f)
            // Sharp needle shaft to bottom-left tip
            lineTo(4.0f, 20.4f)
            lineTo(3.6f, 20.0f)
            lineTo(10.2f, 13.4f)
            lineTo(6.8f, 10.0f)
            lineTo(8.4f, 8.4f)
            lineTo(9.8f, 9.8f)
            lineTo(14.1f, 5.5f)
            lineTo(12.8f, 4.2f)
            close()
        }
    }.build()
}

@Composable
fun MetroAlbumLiveTile(
    albumTitle: String,
    albumArtist: String,
    trackCount: Int,
    artUri: String?,
    animationsEnabled: Boolean,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val activeAnimations = animationsEnabled && LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val context = LocalContext.current
    var tileAccent by remember(artUri, colors.accent) { mutableStateOf(colors.accent.forMetroTileFace()) }
    LaunchedEffect(artUri, isTransitionIdle) {
        if (!isTransitionIdle || artUri == null) return@LaunchedEffect
        val extracted = extractAlbumAccentColor(context, artUri)
        if (extracted != null) {
            tileAccent = extracted.forMetroTileFace()
        }
    }

    val slideProgress = remember(albumTitle, albumArtist, artUri) { Animatable(0f) }

    LaunchedEffect(albumTitle, albumArtist, artUri, activeAnimations, isTransitionIdle) {
        if (!activeAnimations) {
            slideProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (!isTransitionIdle) return@LaunchedEffect
        val rng = Random(System.nanoTime() xor albumTitle.hashCode().toLong())
        slideProgress.snapTo(0f)
        // Randomize initial offset so neighboring tiles never animate together
        delay(rng.nextLong(LIVE_TILE_INITIAL_DELAY_MIN_MS, LIVE_TILE_INITIAL_DELAY_MAX_MS))
        while (true) {
            // 1. Peek up (38%) to reveal album artist
            val peekDurationMs = motionConfig.scaleDuration(LIVE_TILE_SLIDE_MS)
            if (peekDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0.38f,
                    animationSpec = tween(durationMillis = peekDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0.38f)
            }
            delay(rng.nextLong(LIVE_TILE_PEEK_HOLD_MIN_MS, LIVE_TILE_PEEK_HOLD_MAX_MS))

            // 2. Slide back down (0%) to show full album cover
            val resetDurationMs = motionConfig.scaleDuration(LIVE_TILE_SLIDE_MS)
            if (resetDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = resetDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0f)
            }
            delay(rng.nextLong(LIVE_TILE_REST_HOLD_MIN_MS, LIVE_TILE_REST_HOLD_MAX_MS))
        }
    }

    val artReq = remember(artUri, context) {
        ImageRequest.Builder(context).data(artUri).size(360).crossfade(false).build()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .metroTilt(enabled = activeAnimations, onLongClick = onLongClick, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clipToBounds()
                .background(tileAccent)
        ) {
            // Full-tile artist view (fades in as cover slides past 25% up)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .graphicsLayer {
                        alpha = ((slideProgress.value - 0.25f) / 0.35f).coerceIn(0f, 1f)
                    }
            ) {
                Text(
                    text = albumArtist,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onAccent,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom peek band revealed smoothly across 0%..25% so artist stays crisp at 38% peek
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .graphicsLayer {
                        alpha = (slideProgress.value / 0.25f).coerceIn(0f, 1f)
                    }
            ) {
                Text(
                    text = albumArtist,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Sliding square album cover on top
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = -slideProgress.value * size.height
                    }
                    .background(colors.surfaceElevated)
            ) {
                AsyncImage(
                    model = artReq,
                    contentDescription = albumTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = albumTitle,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Windows Phone Live Tile for Artists and Genres grids:
 * - When album artwork exists, slides slowly up/down to reveal [subtitle] and cycles through
 *   distinct covers between peeks.
 * - When no artwork exists, renders a sharp accent Metro tile with bold lowercase [title].
 */
@Composable
fun MetroCollectionLiveTile(
    title: String,
    subtitle: String,
    artUris: List<String>,
    animationsEnabled: Boolean,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val activeAnimations = animationsEnabled && LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val context = LocalContext.current
    val hasArt = artUris.isNotEmpty()
    var artIndex by remember(artUris) { mutableIntStateOf(0) }
    val currentArtUri = if (hasArt) artUris[artIndex % artUris.size] else null

    var tileAccent by remember(currentArtUri, colors.accent) { mutableStateOf(colors.accent.forMetroTileFace()) }
    LaunchedEffect(currentArtUri, isTransitionIdle) {
        if (!isTransitionIdle || currentArtUri == null) return@LaunchedEffect
        val extracted = extractAlbumAccentColor(context, currentArtUri)
        if (extracted != null) {
            tileAccent = extracted.forMetroTileFace()
        }
    }

    val slideProgress = remember(title, hasArt) { Animatable(0f) }

    LaunchedEffect(title, artUris, activeAnimations, isTransitionIdle) {
        if (!activeAnimations || !hasArt) {
            slideProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (!isTransitionIdle) return@LaunchedEffect
        val rng = Random(System.nanoTime() xor title.hashCode().toLong())
        slideProgress.snapTo(0f)
        delay(rng.nextLong(LIVE_TILE_INITIAL_DELAY_MIN_MS, LIVE_TILE_INITIAL_DELAY_MAX_MS))
        while (true) {
            // 1. Peek up (38%) smoothly to reveal subtitle
            val peekDurationMs = motionConfig.scaleDuration(LIVE_TILE_SLIDE_MS)
            if (peekDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0.38f,
                    animationSpec = tween(durationMillis = peekDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0.38f)
            }
            delay(rng.nextLong(LIVE_TILE_PEEK_HOLD_MIN_MS, LIVE_TILE_PEEK_HOLD_MAX_MS))

            // 2. Slide back down (0%) smoothly
            val resetDurationMs = motionConfig.scaleDuration(LIVE_TILE_SLIDE_MS)
            if (resetDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = resetDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0f)
            }

            // Advance to next cover while resting closed
            if (artUris.size > 1) {
                delay(450L)
                artIndex = (artIndex + 1) % artUris.size
            }
            delay(rng.nextLong(LIVE_TILE_REST_HOLD_MIN_MS, LIVE_TILE_REST_HOLD_MAX_MS))
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .metroTilt(enabled = activeAnimations, onLongClick = onLongClick, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clipToBounds()
                .background(if (hasArt) tileAccent else colors.accent)
        ) {
            if (hasArt && currentArtUri != null) {
                // Bottom peek band revealed smoothly across 0%..25%
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .graphicsLayer {
                            alpha = (slideProgress.value / 0.25f).coerceIn(0f, 1f)
                        }
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onAccent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Sliding artwork face on top
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = -slideProgress.value * size.height
                        }
                        .background(colors.surfaceElevated)
                ) {
                    if (activeAnimations && artUris.size > 1) {
                        val fadeMs = motionConfig.scaleDuration(LIVE_TILE_FADE_MS).coerceAtLeast(1)
                        AnimatedContent(
                            targetState = currentArtUri,
                            transitionSpec = {
                                fadeIn(tween(fadeMs)) togetherWith fadeOut(tween(fadeMs))
                            },
                            label = "collectionLiveTileArt"
                        ) { uri ->
                            val req = remember(uri, context) {
                                ImageRequest.Builder(context).data(uri).size(360).crossfade(false).build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        val req = remember(currentArtUri, context) {
                            ImageRequest.Builder(context).data(currentArtUri).size(360).crossfade(false).build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                // Sharp accent Metro fallback tile with bold lowercase name
                Box(
                    contentAlignment = Alignment.BottomStart,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    Text(
                        text = title.lowercase(),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onAccent,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasArt) title else subtitle,
            style = if (hasArt) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (hasArt) colors.onBackground else colors.onBackgroundMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Windows Phone Live Tile that periodically cycles through artwork/headlines with a slide transition.
 */
@Composable
fun MetroLiveTile(
    title: String,
    subtitle: String,
    artUrls: List<String>,
    accentBackground: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val motionConfig = LocalMetroMotionConfig.current
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val animationsEnabled = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val flipDurationMs = motionConfig.scaleDuration(LIVE_TILE_SLIDE_MS)
    val fadeDurationMs = motionConfig.scaleDuration(LIVE_TILE_FADE_MS)
    var artIndex by remember(artUrls) { mutableIntStateOf(0) }

    LaunchedEffect(artUrls, animationsEnabled, isTransitionIdle) {
        if (animationsEnabled && isTransitionIdle && artUrls.size > 1) {
            while (true) {
                delay(LIVE_TILE_FLIP_HOLD_MS)
                artIndex = (artIndex + 1) % artUrls.size
            }
        }
    }

    val tileBg = if (accentBackground) colors.accent else colors.surfaceElevated

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .metroTilt(enabled = animationsEnabled, onClick = onClick)
            .background(tileBg)
    ) {
        if (artUrls.isNotEmpty()) {
            val currentUrl = artUrls[artIndex % artUrls.size]
            if (animationsEnabled && flipDurationMs > 0) {
                AnimatedContent(
                    targetState = currentUrl,
                    transitionSpec = {
                        (slideInVertically(tween(flipDurationMs, easing = MetroEaseOut)) { it } + fadeIn(tween(fadeDurationMs))) togetherWith
                            (slideOutVertically(tween(flipDurationMs, easing = MetroEaseIn)) { -it } + fadeOut(tween(fadeDurationMs)))
                    },
                    label = "liveTileArt"
                ) { url ->
                    val req = remember(url, context) {
                        ImageRequest.Builder(context).data(url).size(360).crossfade(false).build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                val req = remember(currentUrl, context) {
                    ImageRequest.Builder(context).data(currentUrl).size(360).crossfade(false).build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onScrim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onScrim.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Classic Windows Phone 4x7 Alphabet Jump List overlay with two-layer Semantic Zoom.
 */
@Composable
fun MetroAlphabetJumpList(
    availableLetters: Set<Char>,
    onSelectLetter: (Char) -> Unit,
    onDismiss: () -> Unit,
    zoomProgress: () -> Float = { 1f },
    isClosing: Boolean = false,
    pivotOrigin: TransformOrigin = TransformOrigin.Center,
    onSelectLetterWithOrigin: ((Char, TransformOrigin) -> Unit)? = null
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val alphabet = remember { listOf('#') + ('A'..'Z').toList() }
    var gridRootPos by remember { mutableStateOf(Offset.Zero) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
    val tileCentersInRoot = remember(alphabet.size) { arrayOfNulls<Offset>(alphabet.size) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (zoomProgress() * 0.96f).coerceIn(0f, 1f)
                }
                .background(colors.background)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .onGloballyPositioned { coords ->
                        gridRootPos = coords.positionInRoot()
                        gridSize = coords.size
                    }
                    .graphicsLayer {
                        val p = zoomProgress()
                        if (isClosing) {
                            val s = 1f + 0.36f * (1f - p)
                            scaleX = s
                            scaleY = s
                            alpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)
                            transformOrigin = pivotOrigin
                        } else {
                            val s = 1.24f - 0.24f * p
                            scaleX = s
                            scaleY = s
                            alpha = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin.Center
                        }
                    }
            ) {
                itemsIndexed(
                    items = alphabet,
                    key = { _, letter -> letter.code },
                    contentType = { _, _ -> "jump_letter" }
                ) { idx, letter ->
                    val enabled = letter in availableLetters
                    Box(
                        contentAlignment = Alignment.BottomStart,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                val sz = coords.size
                                tileCentersInRoot[idx] = Offset(
                                    x = pos.x + sz.width * 0.5f,
                                    y = pos.y + sz.height * 0.5f
                                )
                            }
                            .background(if (enabled) colors.accent else colors.surfaceElevated)
                            .then(
                                if (enabled) {
                                    Modifier.metroTilt(
                                        enabled = animationsActive,
                                        onClick = {
                                            val origin = tileCentersInRoot[idx]?.let { center ->
                                                if (gridSize.width > 0 && gridSize.height > 0) {
                                                    TransformOrigin(
                                                        pivotFractionX = ((center.x - gridRootPos.x) / gridSize.width.toFloat()).coerceIn(0f, 1f),
                                                        pivotFractionY = ((center.y - gridRootPos.y) / gridSize.height.toFloat()).coerceIn(0f, 1f)
                                                    )
                                                } else {
                                                    TransformOrigin.Center
                                                }
                                            } ?: TransformOrigin.Center
                                            if (onSelectLetterWithOrigin != null) {
                                                onSelectLetterWithOrigin(letter, origin)
                                            } else {
                                                onSelectLetter(letter)
                                                onDismiss()
                                            }
                                        }
                                    )
                                } else {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { }
                                }
                            )
                            .padding(10.dp)
                    ) {
                        Text(
                            text = letter.lowercaseChar().toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            color = if (enabled) colors.onAccent else colors.onBackgroundMuted
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sharp-cornered Windows Phone Metro slider with rectangular track and thumb.
 */
@Composable
fun MetroSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    hapticSteps: Int = 32,
    detentValue: Float? = null
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val haptics = rememberMetroHaptics()
    val scope = rememberCoroutineScope()
    val dragProgress = remember { Animatable(0f) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val currentFraction by rememberUpdatedState(fraction)
    val detentFraction = remember(detentValue, valueRange) {
        detentValue?.let { ((it - valueRange.start) / span).coerceIn(0f, 1f) }
    }
    val hapticTracker = remember { SliderHapticTracker() }
    val thumbWidthDp = 10.dp
    val thumbHeightDp = 22.dp

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(enabled, valueRange, hapticSteps, detentFraction) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    if (detentFraction != null && kotlin.math.abs(f - detentFraction) <= 0.03f) {
                        haptics.detent()
                    } else {
                        haptics.tap()
                    }
                    currentOnValueChange(valueRange.start + f * span)
                }
            }
            .pointerInput(enabled, valueRange, hapticSteps, detentFraction, animationsActive) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        hapticTracker.reset(currentFraction, hapticSteps, detentFraction)
                        scope.launch {
                            val d = if (animationsActive) motionConfig.scaleDuration(110) else 0
                            if (d <= 0) dragProgress.snapTo(1f)
                            else dragProgress.animateTo(1f, tween(d, easing = MetroEaseOut))
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (change.position.x / w).coerceIn(0f, 1f)
                        hapticTracker.onDragFraction(f, hapticSteps, detentFraction, haptics)
                        currentOnValueChange(valueRange.start + f * span)
                    },
                    onDragEnd = {
                        scope.launch {
                            val d = if (animationsActive) motionConfig.scaleDuration(140) else 0
                            if (d <= 0) dragProgress.snapTo(0f)
                            else dragProgress.animateTo(0f, tween(d, easing = MetroTurnstileEaseOut))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            val d = if (animationsActive) motionConfig.scaleDuration(140) else 0
                            if (d <= 0) dragProgress.snapTo(0f)
                            else dragProgress.animateTo(0f, tween(d, easing = MetroTurnstileEaseOut))
                        }
                    }
                )
            }
    ) {
        // Background track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(colors.border)
        )
        // Active track
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .background(if (enabled) colors.accent else colors.onBackgroundMuted)
        )
        // Sharp rectangular thumb placed directly from layout constraints (no frame-0 jump)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val thumbW = thumbWidthDp.roundToPx()
                    val thumbH = thumbHeightDp.roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = thumbW,
                            maxWidth = thumbW,
                            minHeight = thumbH,
                            maxHeight = thumbH
                        )
                    )
                    val usableW = (constraints.maxWidth - thumbW).coerceAtLeast(0)
                    val x = (fraction * usableW).roundToInt()
                    layout(constraints.maxWidth, thumbH) {
                        placeable.placeRelative(x = x, y = 0)
                    }
                }
                .graphicsLayer {
                    val p = dragProgress.value
                    scaleX = 1f + 0.30f * p
                    scaleY = 1f + 0.18f * p
                }
                .drawBehind {
                    val p = dragProgress.value
                    if (p > 0.005f) {
                        val haloPad = 3.dp.toPx()
                        drawRect(
                            color = colors.accent.copy(alpha = 0.28f * p),
                            topLeft = Offset(-haloPad, -haloPad),
                            size = Size(size.width + haloPad * 2f, size.height + haloPad * 2f)
                        )
                    }
                }
                .background(if (enabled) colors.onBackground else colors.onBackgroundMuted)
        )
    }
}

/**
 * Sharp-cornered Windows Phone Metro toggle switch.
 */
@Composable
fun MetroToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val animationsEnabled = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val toggleDurationMs = if (animationsEnabled) motionConfig.scaleDuration(180) else 0
    val density = LocalDensity.current
    val targetTrackColor = when {
        !enabled -> colors.surfaceElevated
        checked -> colors.accent
        else -> Color.Transparent
    }
    val trackColorState = animateColorAsState(
        targetValue = targetTrackColor,
        animationSpec = tween(durationMillis = toggleDurationMs, easing = MetroEaseOut),
        label = "toggleTrack"
    )
    val thumbProgressState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = toggleDurationMs, easing = MetroEaseOut),
        label = "toggleThumb"
    )
    val borderColor = if (enabled) colors.onBackground else colors.onBackgroundMuted
    val travelPx = with(density) { 30.dp.toPx() }

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 24.dp)
            .border(2.dp, borderColor, RectangleShape)
            .padding(3.dp)
            .clickable(enabled = enabled) {
                val next = !checked
                haptics.toggle(next)
                onCheckedChange(next)
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(color = trackColorState.value)
                }
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    translationX = thumbProgressState.value * travelPx
                }
                .size(width = 14.dp, height = 18.dp)
                .background(if (enabled) colors.onBackground else colors.onBackgroundMuted)
        )
    }
}

/**
 * Authentic WP8 / WP10 Metro playback transport button (Previous / Next / generic transport):
 * - Tactile draw-phase press depression + circular accent fill/border flash (WP8.1) or soft accent halo (WP10).
 * - Optional directional glyph nudge (-1 for Previous, +1 for Next) on tap.
 * - Zero per-frame recompositions; respects [LocalMetroAnimationsEnabled] and [LocalMetroMotionConfig].
 */
@Composable
fun MetroTransportButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    circularBorder: Boolean = false,
    borderWidth: Dp = 1.5.dp,
    nudgeDirection: Int = 0,
    isPrimaryAction: Boolean = false
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val haptics = rememberMetroHaptics()
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress = remember { Animatable(0f) }
    val nudgeAnim = remember { Animatable(0f) }

    LaunchedEffect(interactionSource, animationsActive) {
        if (!animationsActive) {
            pressProgress.snapTo(0f)
            return@LaunchedEffect
        }
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    val d = motionConfig.scaleDuration(80)
                    if (d <= 0) pressProgress.snapTo(1f)
                    else pressProgress.animateTo(1f, tween(d, easing = MetroEaseOut))
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val d = motionConfig.scaleDuration(140)
                    if (d <= 0) pressProgress.snapTo(0f)
                    else pressProgress.animateTo(0f, tween(d, easing = MetroEaseOut))
                }
            }
        }
    }

    val iconTint = if (circularBorder && isPressed) colors.onAccent else colors.onBackground

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = 1f - (if (circularBorder) 0.08f else 0.10f) * pressProgress.value
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val p = if (animationsActive) pressProgress.value else if (isPressed) 1f else 0f
                if (circularBorder) {
                    val strokePx = borderWidth.toPx()
                    val radius = (this.size.minDimension - strokePx) * 0.5f
                    if (p > 0.005f) {
                        drawCircle(
                            color = colors.accent.copy(alpha = p),
                            radius = radius
                        )
                    }
                    drawCircle(
                        color = lerp(colors.onBackground, colors.accent, p),
                        radius = radius,
                        style = Stroke(width = strokePx)
                    )
                } else if (p > 0.005f) {
                    drawCircle(
                        color = colors.accent.copy(alpha = 0.16f * p),
                        radius = this.size.minDimension * 0.48f
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (isPrimaryAction) haptics.confirm() else haptics.tap()
                    if (animationsActive && nudgeDirection != 0) {
                        scope.launch {
                            val outMs = motionConfig.scaleDuration(65)
                            val backMs = motionConfig.scaleDuration(160)
                            if (outMs > 0 && backMs > 0) {
                                nudgeAnim.snapTo(0f)
                                nudgeAnim.animateTo(1f, tween(outMs, easing = MetroEaseOut))
                                nudgeAnim.animateTo(0f, tween(backMs, easing = MetroTurnstileEaseOut))
                            }
                        }
                    }
                    onClick()
                }
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    if (nudgeDirection != 0) {
                        translationX = nudgeDirection * 4.dp.toPx() * nudgeAnim.value
                    }
                }
        )
    }
}

/**
 * Authentic WP8 / WP10 Metro Play ↔ Pause button with tactile press depression, circular accent flash,
 * and crisp 140ms Metro cross-scale + fade glyph transition.
 */
@Composable
fun MetroPlayPauseButton(
    isPlaying: Boolean,
    playIcon: ImageVector,
    pauseIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    iconSize: Dp = 26.dp,
    circularBorder: Boolean = false,
    borderWidth: Dp = 2.dp
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val haptics = rememberMetroHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress = remember { Animatable(0f) }
    val morphMs = if (animationsActive) motionConfig.scaleDuration(140) else 0

    LaunchedEffect(interactionSource, animationsActive) {
        if (!animationsActive) {
            pressProgress.snapTo(0f)
            return@LaunchedEffect
        }
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    val d = motionConfig.scaleDuration(80)
                    if (d <= 0) pressProgress.snapTo(1f)
                    else pressProgress.animateTo(1f, tween(d, easing = MetroEaseOut))
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val d = motionConfig.scaleDuration(140)
                    if (d <= 0) pressProgress.snapTo(0f)
                    else pressProgress.animateTo(0f, tween(d, easing = MetroEaseOut))
                }
            }
        }
    }

    val iconTint = if (circularBorder && isPressed) colors.onAccent else colors.onBackground

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = 1f - (if (circularBorder) 0.08f else 0.10f) * pressProgress.value
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val p = if (animationsActive) pressProgress.value else if (isPressed) 1f else 0f
                if (circularBorder) {
                    val strokePx = borderWidth.toPx()
                    val radius = (this.size.minDimension - strokePx) * 0.5f
                    if (p > 0.005f) {
                        drawCircle(
                            color = colors.accent.copy(alpha = p),
                            radius = radius
                        )
                    }
                    drawCircle(
                        color = lerp(colors.onBackground, colors.accent, p),
                        radius = radius,
                        style = Stroke(width = strokePx)
                    )
                } else if (p > 0.005f) {
                    drawCircle(
                        color = colors.accent.copy(alpha = 0.16f * p),
                        radius = this.size.minDimension * 0.48f
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.confirm()
                    onClick()
                }
            )
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                if (!animationsActive || morphMs <= 0) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val outMs = (morphMs * 0.8f).roundToInt().coerceAtLeast(1)
                    (scaleIn(
                        animationSpec = tween(morphMs, easing = MetroTurnstileEaseOut),
                        initialScale = 0.72f
                    ) + fadeIn(tween(morphMs, easing = MetroTurnstileEaseOut))) togetherWith
                        (scaleOut(
                            animationSpec = tween(outMs, easing = MetroEaseIn),
                            targetScale = 0.72f
                        ) + fadeOut(tween(outMs, easing = MetroEaseIn)))
                }
            },
            label = "metroPlayPauseGlyph"
        ) { playing ->
            Icon(
                imageVector = if (playing) pauseIcon else playIcon,
                contentDescription = if (playing) "Pause" else "Play",
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Metro toggle action button (Favourite heart, Shuffle, Repeat):
 * - Tactile draw-phase press depression + subtle active-state pulse when toggled on/cycled.
 * - Skips initial composition so Frame 0 never pops on screen entry.
 */
@Composable
fun MetroToggleActionButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    pulseKey: Any = active,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 24.dp,
    inactiveTint: Color = LocalMetroColors.current.onBackgroundMuted,
    activeTint: Color = LocalMetroColors.current.accent,
    hapticOnActive: Boolean = !active
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val haptics = rememberMetroHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress = remember { Animatable(0f) }
    val pulseAnim = remember { Animatable(0f) }
    var hasInitialized by remember { mutableStateOf(false) }

    val tintDurationMs = if (animationsActive) motionConfig.scaleDuration(140) else 0
    val iconTint by animateColorAsState(
        targetValue = if (active) activeTint else inactiveTint,
        animationSpec = if (tintDurationMs <= 0) snap() else tween(tintDurationMs, easing = MetroEaseOut),
        label = "metroToggleActionTint"
    )

    LaunchedEffect(interactionSource, animationsActive) {
        if (!animationsActive) {
            pressProgress.snapTo(0f)
            return@LaunchedEffect
        }
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    val d = motionConfig.scaleDuration(80)
                    if (d <= 0) pressProgress.snapTo(1f)
                    else pressProgress.animateTo(1f, tween(d, easing = MetroEaseOut))
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val d = motionConfig.scaleDuration(140)
                    if (d <= 0) pressProgress.snapTo(0f)
                    else pressProgress.animateTo(0f, tween(d, easing = MetroEaseOut))
                }
            }
        }
    }

    LaunchedEffect(pulseKey) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (animationsActive && active) {
            val upMs = motionConfig.scaleDuration(70)
            val downMs = motionConfig.scaleDuration(150)
            if (upMs > 0 && downMs > 0) {
                pulseAnim.snapTo(0f)
                pulseAnim.animateTo(1f, tween(upMs, easing = MetroEaseOut))
                pulseAnim.animateTo(0f, tween(downMs, easing = MetroTurnstileEaseOut))
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = (1f - 0.10f * pressProgress.value) * (1f + 0.18f * pulseAnim.value)
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val p = pressProgress.value
                if (p > 0.005f) {
                    drawCircle(
                        color = colors.accent.copy(alpha = 0.16f * p),
                        radius = this.size.minDimension * 0.46f
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.toggle(hapticOnActive)
                    onClick()
                }
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Sharp-edged 3-bar Metro EQ indicator for the currently playing track row.
 * - Drawn strictly inside [Canvas] (zero per-frame recompositions).
 * - Automatically rests flat when paused, when Metro animations are off, or during Turnstile transitions.
 */
@Composable
fun MetroPlayingEqIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = LocalMetroColors.current.accent
) {
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val isAnimating = isPlaying && animationsActive && isTransitionIdle

    val phaseState: State<Float>? = if (isAnimating) {
        val transition = rememberInfiniteTransition(label = "metroEqBars")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (kotlin.math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "metroEqPhase"
        )
    } else {
        null
    }

    Canvas(modifier = modifier.size(width = 14.dp, height = 13.dp)) {
        val barCount = 3
        val gapPx = 2.dp.toPx()
        val barW = ((size.width - gapPx * (barCount - 1)) / barCount).coerceAtLeast(1.5.dp.toPx())
        val h = size.height
        val heights = if (phaseState != null) {
            val ph = phaseState.value.toDouble()
            val h0 = (0.24 + 0.76 * (0.5 + 0.5 * kotlin.math.sin(ph))).toFloat()
            val h1 = (0.24 + 0.76 * (0.5 + 0.5 * kotlin.math.sin(ph * 1.5 + 1.9))).toFloat()
            val h2 = (0.24 + 0.76 * (0.5 + 0.5 * kotlin.math.sin(ph + 3.8))).toFloat()
            floatArrayOf(h0, h1, h2)
        } else {
            floatArrayOf(0.28f, 0.52f, 0.24f)
        }
        for (i in 0 until barCount) {
            val barH = (h * heights[i]).coerceAtLeast(2.dp.toPx())
            drawRect(
                color = color,
                topLeft = Offset(x = i * (barW + gapPx), y = h - barH),
                size = Size(width = barW, height = barH)
            )
        }
    }
}
