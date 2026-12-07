package com.melody.app.ui.metro

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import org.junit.Test

class MetroPivotMathTest {

    private val samplePositions = floatArrayOf(60f, 360f, 640f, 920f, 1200f, 1520f)

    @Test
    fun computePivotScrollTarget_returnsZeroOnFirstTab() {
        val result = computePivotScrollTarget(
            tabPositions = samplePositions,
            currentPage = 0,
            currentPageOffsetFraction = 0f,
            maxScroll = 2000
        )
        assertThat(result).isEqualTo(0)
    }

    @Test
    fun computePivotScrollTarget_interpolatesLinearlyBetweenTabs() {
        val result = computePivotScrollTarget(
            tabPositions = samplePositions,
            currentPage = 1,
            currentPageOffsetFraction = 0.5f,
            maxScroll = 2000
        )
        // x1 = 360, x2 = 640, midpoint = 500; minus baseX (60) = 440
        assertThat(result).isEqualTo(440)
    }

    @Test
    fun computePivotScrollTarget_handlesNegativeFractionDuringBackSwipe() {
        val result = computePivotScrollTarget(
            tabPositions = samplePositions,
            currentPage = 2,
            currentPageOffsetFraction = -0.25f,
            maxScroll = 2000
        )
        // offset = 1.75 -> 360 + 0.75 * (640 - 360) = 570; minus baseX (60) = 510
        assertThat(result).isEqualTo(510)
    }

    @Test
    fun computePivotScrollTarget_reachesLastTabWhenMaxScrollSufficient() {
        val result = computePivotScrollTarget(
            tabPositions = samplePositions,
            currentPage = 5,
            currentPageOffsetFraction = 0f,
            maxScroll = 1500
        )
        // 1520 - 60 = 1460 <= 1500
        assertThat(result).isEqualTo(1460)
    }

    @Test
    fun computePivotScrollTarget_returnsNullWhenUnsetOrInvalid() {
        assertThat(
            computePivotScrollTarget(floatArrayOf(), 0, 0f, 1000)
        ).isNull()
        assertThat(
            computePivotScrollTarget(floatArrayOf(60f, -1f, 640f), 1, 0f, 1000)
        ).isNull()
        assertThat(
            computePivotScrollTarget(samplePositions, 0, 0f, Int.MAX_VALUE)
        ).isNull()
    }

    @Test
    fun metroEasings_preserveEndpointsAndMonotonicDirection() {
        assertThat(MetroEaseOut.transform(0f)).isWithin(0.001f).of(0f)
        assertThat(MetroEaseOut.transform(1f)).isWithin(0.001f).of(1f)
        assertThat(MetroEaseOut.transform(0.25f)).isGreaterThan(0.5f)

        assertThat(MetroEaseIn.transform(0f)).isWithin(0.001f).of(0f)
        assertThat(MetroEaseIn.transform(1f)).isWithin(0.001f).of(1f)
        assertThat(MetroEaseIn.transform(0.5f)).isLessThan(0.5f)

        assertThat(MetroTurnstileEaseOut.transform(0f)).isWithin(0.001f).of(0f)
        assertThat(MetroTurnstileEaseOut.transform(1f)).isWithin(0.001f).of(1f)
        assertThat(MetroTurnstileEaseOut.transform(0.25f)).isLessThan(MetroEaseOut.transform(0.25f))

        assertThat(MetroTurnstileEaseIn.transform(0f)).isWithin(0.001f).of(0f)
        assertThat(MetroTurnstileEaseIn.transform(1f)).isWithin(0.001f).of(1f)
        assertThat(MetroTurnstileEaseIn.transform(0.5f)).isLessThan(0.55f)

        assertThat(MetroWp8PanoramaEaseOut.transform(0f)).isWithin(0.001f).of(0f)
        assertThat(MetroWp8PanoramaEaseOut.transform(1f)).isWithin(0.001f).of(1f)
        // Exponential WP8 deceleration covers most distance early and glides smoothly to rest
        assertThat(MetroWp8PanoramaEaseOut.transform(0.20f)).isGreaterThan(0.75f)
        assertThat(MetroWp8PanoramaEaseOut.transform(0.50f)).isGreaterThan(0.92f)
    }

    @Test
    fun metroAnimationType_fromKeyResolvesKnownAndDefaultsToTurnstileWholePage() {
        assertThat(MetroAnimationType.fromKey("turnstile")).isEqualTo(MetroAnimationType.TURNSTILE)
        assertThat(MetroAnimationType.fromKey("turnstile_whole_page"))
            .isEqualTo(MetroAnimationType.TURNSTILE_WHOLE_PAGE)
        assertThat(MetroAnimationType.fromKey("classic")).isEqualTo(MetroAnimationType.CLASSIC)
        assertThat(MetroAnimationType.fromKey("zoom")).isEqualTo(MetroAnimationType.ZOOM)
        assertThat(MetroAnimationType.fromKey("fade")).isEqualTo(MetroAnimationType.FADE)
        assertThat(MetroAnimationType.fromKey("unknown")).isEqualTo(MetroAnimationType.TURNSTILE_WHOLE_PAGE)
        assertThat(MetroAnimationType.fromKey(null)).isEqualTo(MetroAnimationType.TURNSTILE_WHOLE_PAGE)
        assertThat(MetroAnimationType.TURNSTILE_WHOLE_PAGE.label).isEqualTo("turnstile – whole page")
    }

    @Test
    fun metroParallaxStrength_fromKeyResolvesKnownAndDefaultsToStronger() {
        assertThat(MetroParallaxStrength.fromKey("normal")).isEqualTo(MetroParallaxStrength.NORMAL)
        assertThat(MetroParallaxStrength.fromKey("strong")).isEqualTo(MetroParallaxStrength.STRONG)
        assertThat(MetroParallaxStrength.fromKey("stronger")).isEqualTo(MetroParallaxStrength.STRONGER)
        assertThat(MetroParallaxStrength.fromKey("unknown")).isEqualTo(MetroParallaxStrength.STRONGER)
        assertThat(MetroParallaxStrength.fromKey(null)).isEqualTo(MetroParallaxStrength.STRONGER)
        assertThat(MetroParallaxStrength.STRONG.multiplier).isWithin(0.001f).of(1.35f)
        assertThat(MetroParallaxStrength.STRONGER.multiplier).isWithin(0.001f).of(1.70f)
    }

    @Test
    fun metroMotionConfig_scalesOnlyPageTransitionsAndKeepsLaunchAndMicroNormal() {
        val defaultCfg = MetroMotionConfig()
        assertThat(defaultCfg.effectiveOverallSpeed()).isWithin(0.001f).of(1.0f)
        assertThat(defaultCfg.effectivePageSpeed()).isWithin(0.001f).of(0.55f)
        assertThat(defaultCfg.scaleDuration(220, isPage = true)).isEqualTo(400)
        assertThat(defaultCfg.scaleDelay(11L, isPage = true)).isEqualTo(20L)
        // Launch and non-page micro-interactions stay at 1.00x
        assertThat(defaultCfg.scaleDuration(420, isLaunch = true)).isEqualTo(420)
        assertThat(defaultCfg.scaleDelay(103L, isLaunch = true)).isEqualTo(103L)
        assertThat(defaultCfg.scaleDuration(180)).isEqualTo(180)
        assertThat(defaultCfg.scaleDuration(0, isPage = true)).isEqualTo(0)
        assertThat(defaultCfg.scaleDelay(0L, isPage = true)).isEqualTo(0L)

        val disabledCfg = MetroMotionConfig(enabled = false)
        assertThat(disabledCfg.effectiveOverallSpeed()).isWithin(0.001f).of(0f)
        assertThat(disabledCfg.effectivePageSpeed()).isWithin(0.001f).of(0f)
        assertThat(disabledCfg.scaleDuration(200, isPage = true)).isEqualTo(0)
        assertThat(disabledCfg.scaleDelay(100L, isLaunch = true)).isEqualTo(0L)
    }

    @Test
    fun metroSlowBackEasing_preservesBoundariesWithAnticipationAndOvershoot() {
        val easing = MetroSlowBackEasing(anticipation = 0.08f, overshoot = 0.12f)
        assertThat(easing.transform(0f)).isWithin(0.0001f).of(0f)
        assertThat(easing.transform(1f)).isWithin(0.0001f).of(1f)

        val samples = (0..100).map { i -> easing.transform(i / 100f) }
        val minVal = samples.minOf { it }
        val maxVal = samples.maxOf { it }
        assertThat(minVal).isLessThan(0f)
        assertThat(minVal).isAtLeast(-0.0801f)
        assertThat(maxVal).isGreaterThan(1f)
        assertThat(maxVal).isAtMost(1.1201f)

        val flat = MetroSlowBackEasing(anticipation = 0f, overshoot = 0f)
        assertThat(flat.transform(0f)).isWithin(0.0001f).of(0f)
        assertThat(flat.transform(1f)).isWithin(0.0001f).of(1f)
        for (i in 0..20) {
            val v = flat.transform(i / 20f)
            assertThat(v).isAtLeast(0f)
            assertThat(v).isAtMost(1f)
        }
    }

    @Test
    fun launchEntranceTracker_playsOnColdStartAndWarmResumeAndSuppressesDuplicates() {
        val tracker = LaunchEntranceTracker()

        // Cold start (trigger 0)
        assertThat(tracker.shouldPlay(trigger = 0, animationsEnabled = true)).isTrue()
        tracker.markConsumed(0)
        assertThat(tracker.shouldPlay(trigger = 0, animationsEnabled = true)).isFalse()

        // Warm resume (trigger increments to 1)
        assertThat(tracker.shouldPlay(trigger = 1, animationsEnabled = true)).isTrue()
        tracker.markConsumed(1)
        assertThat(tracker.shouldPlay(trigger = 1, animationsEnabled = true)).isFalse()

        // Stale trigger cannot regress lastConsumedTrigger
        tracker.markConsumed(0)
        assertThat(tracker.lastConsumedTrigger).isEqualTo(1)

        // Disabled animations never play
        assertThat(tracker.shouldPlay(trigger = 2, animationsEnabled = false)).isFalse()

        // Negative trigger never plays
        assertThat(LaunchEntranceTracker().shouldPlay(trigger = -1, animationsEnabled = true)).isFalse()
    }

    @Test
    fun computePanoramaTitleSwipeOffsetPx_movesSlowlyAndKeepsLastTwoAndHalfCharsVisibleOnLastTab() {
        val title = "melody"
        val titleWidthPx = 700f
        val startPaddingPx = 60f
        val lastPageIndex = 2
        val minRequiredVisiblePx = titleWidthPx * PANORAMA_TITLE_MIN_VISIBLE_FRACTION

        for (stridePx in listOf(960f, 1100f, 1800f)) {
            for (strength in MetroParallaxStrength.entries) {
                val atPage0 = computePanoramaTitleSwipeOffsetPx(
                    pageOffset = 0f,
                    lastPageIndex = lastPageIndex,
                    pageStridePx = stridePx,
                    titleWidthPx = titleWidthPx,
                    startPaddingPx = startPaddingPx,
                    titleLength = title.length,
                    parallaxMultiplier = strength.multiplier
                )
                val atPage1 = computePanoramaTitleSwipeOffsetPx(
                    pageOffset = 1f,
                    lastPageIndex = lastPageIndex,
                    pageStridePx = stridePx,
                    titleWidthPx = titleWidthPx,
                    startPaddingPx = startPaddingPx,
                    titleLength = title.length,
                    parallaxMultiplier = strength.multiplier
                )
                val atPage2 = computePanoramaTitleSwipeOffsetPx(
                    pageOffset = 2f,
                    lastPageIndex = lastPageIndex,
                    pageStridePx = stridePx,
                    titleWidthPx = titleWidthPx,
                    startPaddingPx = startPaddingPx,
                    titleLength = title.length,
                    parallaxMultiplier = strength.multiplier
                )
                val atOverscroll = computePanoramaTitleSwipeOffsetPx(
                    pageOffset = 2.4f,
                    lastPageIndex = lastPageIndex,
                    pageStridePx = stridePx,
                    titleWidthPx = titleWidthPx,
                    startPaddingPx = startPaddingPx,
                    titleLength = title.length,
                    parallaxMultiplier = strength.multiplier
                )

                assertThat(atPage0).isWithin(0.001f).of(0f)
                assertThat(atPage1).isLessThan(0f)
                assertThat(atPage2).isWithin(0.01f).of(atPage1 * 2f)
                assertThat(atOverscroll).isWithin(0.001f).of(atPage2)

                // Visible right edge of "melody" on the last tab ("recently added") must stay >= 45% (~2.5+ chars)
                val visibleWidthOnLastTab = startPaddingPx + titleWidthPx + atPage2
                assertThat(visibleWidthOnLastTab).isAtLeast(minRequiredVisiblePx - 0.01f)
            }
        }
    }

    @Test
    fun wrapPanoramaPageIndex_handlesPositiveZeroAndNegativeVirtualPages() {
        val cases = mapOf(
            0 to 0,
            1 to 1,
            2 to 2,
            3 to 0,
            2999 to 2,
            3000 to 0,
            3001 to 1,
            3002 to 2,
            3003 to 0,
            -1 to 2,
            -2 to 1,
            -3 to 0
        )
        for ((virtualPage, expected) in cases) {
            assertThat(wrapPanoramaPageIndex(virtualPage, realPageCount = 3)).isEqualTo(expected)
        }
        assertThat(wrapPanoramaPageIndex(5, realPageCount = 0)).isEqualTo(0)
    }

    @Test
    fun computeCircularPanoramaPageOffset_isContinuousAcrossWrapAndPreservesTitleVisibility() {
        val realPageCount = 3
        assertThat(computeCircularPanoramaPageOffset(3000, 0f, realPageCount)).isWithin(0.0001f).of(0f)
        assertThat(computeCircularPanoramaPageOffset(3001, 0f, realPageCount)).isWithin(0.0001f).of(1f)
        assertThat(computeCircularPanoramaPageOffset(3002, 0f, realPageCount)).isWithin(0.0001f).of(2f)
        assertThat(computeCircularPanoramaPageOffset(3003, 0f, realPageCount)).isWithin(0.0001f).of(0f)
        assertThat(computeCircularPanoramaPageOffset(2999, 0f, realPageCount)).isWithin(0.0001f).of(2f)

        // Midpoint handoff continuity across 2 <-> 0 boundary in both directions
        val wrapForwardMid = computeCircularPanoramaPageOffset(3002, 0.5f, realPageCount)
        val wrapBackwardMid = computeCircularPanoramaPageOffset(3003, -0.5f, realPageCount)
        assertThat(wrapForwardMid).isWithin(0.0001f).of(1.0f)
        assertThat(wrapBackwardMid).isWithin(0.0001f).of(1.0f)

        val prevWrapBackMid = computeCircularPanoramaPageOffset(3000, -0.5f, realPageCount)
        val prevWrapFwdMid = computeCircularPanoramaPageOffset(2999, 0.5f, realPageCount)
        assertThat(prevWrapBackMid).isWithin(0.0001f).of(1.0f)
        assertThat(prevWrapFwdMid).isWithin(0.0001f).of(1.0f)

        // Sweep full cycle in small steps and verify boundedness, continuity, and title visibility invariant
        val title = "melody"
        val titleWidthPx = 700f
        val startPaddingPx = 60f
        val minRequiredVisiblePx = titleWidthPx * PANORAMA_TITLE_MIN_VISIBLE_FRACTION
        val stepsPerPage = 20
        var previousOffset: Float? = null

        for (virtualPage in 3000..3002) {
            for (step in 0 until stepsPerPage) {
                val fraction = step / stepsPerPage.toFloat()
                val offset = computeCircularPanoramaPageOffset(virtualPage, fraction, realPageCount)
                assertThat(offset).isAtLeast(0f)
                assertThat(offset).isAtMost(2.0001f)
                previousOffset?.let { prev ->
                    assertThat(abs(offset - prev)).isLessThan(0.20f)
                }
                previousOffset = offset

                for (stridePx in listOf(960f, 1100f, 1800f)) {
                    for (strength in MetroParallaxStrength.entries) {
                        val swipeOffset = computePanoramaTitleSwipeOffsetPx(
                            pageOffset = offset,
                            lastPageIndex = realPageCount - 1,
                            pageStridePx = stridePx,
                            titleWidthPx = titleWidthPx,
                            startPaddingPx = startPaddingPx,
                            titleLength = title.length,
                            parallaxMultiplier = strength.multiplier
                        )
                        val visibleWidth = startPaddingPx + titleWidthPx + swipeOffset
                        assertThat(visibleWidth).isAtLeast(minRequiredVisiblePx - 0.01f)
                    }
                }
            }
        }
    }

    @Test
    fun computeCircularPanoramaTitleOffsetsPx_slidesPrimaryLeftAndIncomingFromRightAcrossWrap() {
        val realPageCount = 3
        val containerWidthPx = 1080f
        val pageStridePx = 980f
        val titleWidthPx = 700f
        val startPaddingPx = 60f
        val titleLength = "melody".length
        val parallaxMultiplier = MetroParallaxStrength.NORMAL.multiplier

        for (page in 3000..3002) {
            val logicalOffset = (page - 3000).toFloat()
            val expected = computePanoramaTitleSwipeOffsetPx(
                pageOffset = logicalOffset,
                lastPageIndex = realPageCount - 1,
                pageStridePx = pageStridePx,
                titleWidthPx = titleWidthPx,
                startPaddingPx = startPaddingPx,
                titleLength = titleLength,
                parallaxMultiplier = parallaxMultiplier
            )
            val offsets = computeCircularPanoramaTitleOffsetsPx(
                currentPage = page,
                currentPageOffsetFraction = 0f,
                realPageCount = realPageCount,
                containerWidthPx = containerWidthPx,
                pageStridePx = pageStridePx,
                titleWidthPx = titleWidthPx,
                startPaddingPx = startPaddingPx,
                titleLength = titleLength,
                parallaxMultiplier = parallaxMultiplier
            )
            assertThat(offsets.showIncoming).isFalse()
            assertThat(offsets.primarySwipeOffsetPx).isWithin(0.001f).of(expected)
        }

        val lastTabOffset = computePanoramaTitleSwipeOffsetPx(
            pageOffset = 2f,
            lastPageIndex = realPageCount - 1,
            pageStridePx = pageStridePx,
            titleWidthPx = titleWidthPx,
            startPaddingPx = startPaddingPx,
            titleLength = titleLength,
            parallaxMultiplier = parallaxMultiplier
        )

        val wrapSamples = listOf(
            3002 to 0.01f,
            3002 to 0.25f,
            3002 to 0.50f,
            3003 to -0.25f,
            3003 to -0.01f
        )
        var prevPrimary = lastTabOffset
        var prevIncoming = containerWidthPx
        for ((page, fraction) in wrapSamples) {
            val offsets = computeCircularPanoramaTitleOffsetsPx(
                currentPage = page,
                currentPageOffsetFraction = fraction,
                realPageCount = realPageCount,
                containerWidthPx = containerWidthPx,
                pageStridePx = pageStridePx,
                titleWidthPx = titleWidthPx,
                startPaddingPx = startPaddingPx,
                titleLength = titleLength,
                parallaxMultiplier = parallaxMultiplier
            )
            assertThat(offsets.showIncoming).isTrue()
            assertThat(offsets.primarySwipeOffsetPx).isLessThan(prevPrimary)
            assertThat(offsets.incomingSwipeOffsetPx).isLessThan(prevIncoming)
            assertThat(offsets.incomingSwipeOffsetPx).isGreaterThan(0f)
            prevPrimary = offsets.primarySwipeOffsetPx
            prevIncoming = offsets.incomingSwipeOffsetPx
        }

        // Near wrap completion, outgoing title is off-screen left and incoming approaches 0f
        val nearEnd = computeCircularPanoramaTitleOffsetsPx(
            currentPage = 3003,
            currentPageOffsetFraction = -0.0001f,
            realPageCount = realPageCount,
            containerWidthPx = containerWidthPx,
            pageStridePx = pageStridePx,
            titleWidthPx = titleWidthPx,
            startPaddingPx = startPaddingPx,
            titleLength = titleLength,
            parallaxMultiplier = parallaxMultiplier
        )
        assertThat(startPaddingPx + titleWidthPx + nearEnd.primarySwipeOffsetPx).isAtMost(1f)
        assertThat(nearEnd.incomingSwipeOffsetPx).isWithin(1f).of(0f)

        // Midpoint handoff (3002, +0.5f) matches (3003, -0.5f)
        val fwdMid = computeCircularPanoramaTitleOffsetsPx(
            currentPage = 3002,
            currentPageOffsetFraction = 0.5f,
            realPageCount = realPageCount,
            containerWidthPx = containerWidthPx,
            pageStridePx = pageStridePx,
            titleWidthPx = titleWidthPx,
            startPaddingPx = startPaddingPx,
            titleLength = titleLength,
            parallaxMultiplier = parallaxMultiplier
        )
        val backMid = computeCircularPanoramaTitleOffsetsPx(
            currentPage = 3003,
            currentPageOffsetFraction = -0.5f,
            realPageCount = realPageCount,
            containerWidthPx = containerWidthPx,
            pageStridePx = pageStridePx,
            titleWidthPx = titleWidthPx,
            startPaddingPx = startPaddingPx,
            titleLength = titleLength,
            parallaxMultiplier = parallaxMultiplier
        )
        assertThat(fwdMid.primarySwipeOffsetPx).isWithin(0.001f).of(backMid.primarySwipeOffsetPx)
        assertThat(fwdMid.incomingSwipeOffsetPx).isWithin(0.001f).of(backMid.incomingSwipeOffsetPx)
    }
}
