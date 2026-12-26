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
