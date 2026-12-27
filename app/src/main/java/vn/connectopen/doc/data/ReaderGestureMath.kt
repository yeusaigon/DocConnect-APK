package vn.connectopen.doc.data

import kotlin.math.roundToInt

/**
 * Pure Kotlin gesture & zoom math shared across PDF, Word, Excel, PowerPoint, and Text readers.
 * Ensures focal-point pinch/double-tap zoom with exact viewport bounds and crisp HD PDF steps.
 */
object ReaderGestureMath {

    data class ZoomState(
        val scale: Float,
        val offsetX: Float,
        val offsetY: Float
    )

    fun clampHorizontalOffset(
        offsetX: Float,
        scale: Float,
        viewportWidthPx: Float
    ): Float {
        if (scale <= 1.01f || viewportWidthPx <= 0f) return 0f
        val maxX = ((scale - 1f) * viewportWidthPx) / 2f
        return offsetX.coerceIn(-maxX, maxX)
    }

    fun clampVerticalOffset(
        offsetY: Float,
        scale: Float,
        viewportHeightPx: Float
    ): Float {
        if (scale <= 1.01f || viewportHeightPx <= 0f) return 0f
        val maxY = ((scale - 1f) * viewportHeightPx) / 2f
        return offsetY.coerceIn(-maxY, maxY)
    }

    /**
     * Zooms toward [focusX]/[focusY] inside a viewport of [viewportW] x [viewportH]
     * while clamping offsets cleanly so the document never drifts off-screen.
     */
    fun applyFocalZoom(
        current: ZoomState,
        zoomFactor: Float,
        panX: Float = 0f,
        panY: Float = 0f,
        focusX: Float = viewportWOrZero(0f),
        focusY: Float = 0f,
        viewportW: Float,
        viewportH: Float,
        minScale: Float = 1f,
        maxScale: Float = 5f,
        lockHorizontal: Boolean = false
    ): ZoomState {
        val nextScale = (current.scale * zoomFactor).coerceIn(minScale, maxScale)
        if (nextScale <= minScale + 0.01f) {
            return ZoomState(scale = minScale, offsetX = 0f, offsetY = 0f)
        }
        val ratio = nextScale / current.scale.coerceAtLeast(0.01f)
        val cx = viewportW / 2f
        val cy = viewportH / 2f
        val fx = focusX - cx
        val fy = focusY - cy

        val rawX = if (lockHorizontal) {
            0f
        } else {
            (current.offsetX - fx) * ratio + fx + panX
        }
        val rawY = (current.offsetY - fy) * ratio + fy + panY

        return ZoomState(
            scale = nextScale,
            offsetX = clampHorizontalOffset(rawX, nextScale, viewportW),
            offsetY = clampVerticalOffset(rawY, nextScale, viewportH)
        )
    }

    private fun viewportWOrZero(v: Float): Float = v

    /**
     * Quantizes PDF render resolution to crisp step buckets (1.0x, 1.5x, 2.0x, 2.6x)
     * capped at [maxWidthPx] so pinch-zoom stays razor-sharp without thrashing memory.
     */
    fun computePdfRenderWidthPx(
        baseWidthPx: Int,
        scale: Float,
        maxWidthPx: Int = 3000
    ): Int {
        val bucket = when {
            scale >= 2.35f -> 2.6f
            scale >= 1.7f -> 2.0f
            scale >= 1.25f -> 1.5f
            else -> 1.0f
        }
        return (baseWidthPx.coerceAtLeast(720) * bucket).roundToInt().coerceIn(720, maxWidthPx)
    }

    fun computePinchedFontSizeSp(
        currentSp: Float,
        zoomFactor: Float,
        minSp: Float = 11f,
        maxSp: Float = 32f
    ): Float = (currentSp * zoomFactor).coerceIn(minSp, maxSp)

    fun computeSpreadsheetScale(
        currentScale: Float,
        zoomFactor: Float,
        minScale: Float = 0.65f,
        maxScale: Float = 2.2f
    ): Float = (currentScale * zoomFactor).coerceIn(minScale, maxScale)
}

/**
 * Hysteresis + cooldown scroll-direction detector that prevents auto-hiding TopAppBars from
 * oscillating/jittering during fast swipes, landscape layout changes, or short-document overscroll.
 */
class ScrollChromeGuard(
    private val hideThresholdPx: Int = 96,
    private val showThresholdPx: Int = 72,
    private val topShowZonePx: Int = 20,
    private val cooldownMs: Long = 380L
) {
    private var lastScrollY: Int = 0
    private var accumulatedDelta: Int = 0
    private var lastToggleTimeMs: Long = 0L
    private var lastHiddenState: Boolean? = null

    enum class Decision {
        NONE,
        HIDE_CHROME,
        SHOW_CHROME
    }

    fun reset(initialScrollY: Int = 0) {
        lastScrollY = initialScrollY
        accumulatedDelta = 0
        lastHiddenState = null
        lastToggleTimeMs = 0L
    }

    /**
     * Evaluates a scroll event.
     * @param scrollY Current vertical scroll offset in pixels (>= 0)
     * @param maxScrollY Maximum scrollable vertical offset (contentHeight - viewportHeight); pass Int.MAX_VALUE if unknown
     * @param nowMs Monotonic timestamp in milliseconds
     */
    fun onScroll(scrollY: Int, maxScrollY: Int, nowMs: Long): Decision {
        val safeY = scrollY.coerceAtLeast(0)
        val delta = safeY - lastScrollY
        lastScrollY = safeY

        // Always restore chrome smoothly at the very top of the document
        if (safeY <= topShowZonePx) {
            accumulatedDelta = 0
            return if (lastHiddenState == true) {
                lastHiddenState = false
                lastToggleTimeMs = nowMs
                Decision.SHOW_CHROME
            } else {
                Decision.NONE
            }
        }

        // Do not auto-hide on short documents that barely scroll (prevents bounce/flicker!)
        if (maxScrollY < hideThresholdPx + 80) {
            accumulatedDelta = 0
            return Decision.NONE
        }

        // Ignore bottom-edge clamping / bounce overscroll (common cause of false SHOW triggers on swipe-up)
        if (safeY >= maxScrollY - 36 && delta < 0) {
            accumulatedDelta = 0
            return Decision.NONE
        }

        // Enforce cooldown window after each state transition so animation frames never bounce chrome back
        if (lastToggleTimeMs > 0L && (nowMs - lastToggleTimeMs) < cooldownMs) {
            accumulatedDelta = 0
            return Decision.NONE
        }

        if (delta == 0) return Decision.NONE

        // Reset accumulator cleanly whenever scroll direction reverses
        if ((delta > 0 && accumulatedDelta < 0) || (delta < 0 && accumulatedDelta > 0)) {
            accumulatedDelta = delta
        } else {
            accumulatedDelta += delta
        }

        if (accumulatedDelta >= hideThresholdPx && safeY > hideThresholdPx) {
            accumulatedDelta = 0
            if (lastHiddenState != true) {
                lastHiddenState = true
                lastToggleTimeMs = nowMs
                return Decision.HIDE_CHROME
            }
        } else if (accumulatedDelta <= -showThresholdPx) {
            accumulatedDelta = 0
            if (lastHiddenState != false) {
                lastHiddenState = false
                lastToggleTimeMs = nowMs
                return Decision.SHOW_CHROME
            }
        }
        return Decision.NONE
    }
}
