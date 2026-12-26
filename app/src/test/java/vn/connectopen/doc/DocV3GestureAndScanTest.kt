package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DeviceDocumentScanner
import vn.connectopen.doc.data.ReaderGestureMath

class DocV3GestureAndScanTest {

    @Test
    fun focalZoom_clampsScaleAndResetsOffsetAt1x() {
        val start = ReaderGestureMath.ZoomState(scale = 2.0f, offsetX = 180f, offsetY = -90f)
        val reset = ReaderGestureMath.applyFocalZoom(
            current = start,
            zoomFactor = 0.2f,
            focusX = 500f,
            focusY = 800f,
            viewportW = 1000f,
            viewportH = 2000f,
            minScale = 1f,
            maxScale = 5f
        )
        assertEquals(1f, reset.scale, 0.001f)
        assertEquals(0f, reset.offsetX, 0.001f)
        assertEquals(0f, reset.offsetY, 0.001f)
    }

    @Test
    fun focalZoom_keepsOffsetStrictlyInsideViewportBounds() {
        val zoomed = ReaderGestureMath.applyFocalZoom(
            current = ReaderGestureMath.ZoomState(1f, 0f, 0f),
            zoomFactor = 3.0f,
            focusX = 950f,
            focusY = 1950f,
            viewportW = 1000f,
            viewportH = 2000f,
            minScale = 1f,
            maxScale = 5f
        )
        assertEquals(3.0f, zoomed.scale, 0.001f)
        // maxX = (3 - 1) * 1000 / 2 = 1000, maxY = (3 - 1) * 2000 / 2 = 2000
        assertTrue(zoomed.offsetX in -1000f..1000f)
        assertTrue(zoomed.offsetY in -2000f..2000f)
        // Focusing near right edge shifts content left (negative offsetX)
        assertTrue(zoomed.offsetX < 0f)
    }

    @Test
    fun focalZoom_lockHorizontalForcesZeroX() {
        val zoomed = ReaderGestureMath.applyFocalZoom(
            current = ReaderGestureMath.ZoomState(1f, 0f, 0f),
            zoomFactor = 2.4f,
            panX = 350f,
            focusX = 800f,
            focusY = 600f,
            viewportW = 1000f,
            viewportH = 2000f,
            lockHorizontal = true
        )
        assertEquals(0f, zoomed.offsetX, 0.001f)
    }

    @Test
    fun pdfRenderWidth_quantizesAndCapsAt3000() {
        assertEquals(1080, ReaderGestureMath.computePdfRenderWidthPx(1080, 1.0f))
        assertEquals(1620, ReaderGestureMath.computePdfRenderWidthPx(1080, 1.4f))
        assertEquals(2160, ReaderGestureMath.computePdfRenderWidthPx(1080, 2.0f))
        assertEquals(2808, ReaderGestureMath.computePdfRenderWidthPx(1080, 3.0f))
        assertEquals(3000, ReaderGestureMath.computePdfRenderWidthPx(1600, 4.0f))
    }

    @Test
    fun wordAndSpreadsheetPinch_clampCorrectly() {
        assertEquals(32f, ReaderGestureMath.computePinchedFontSizeSp(28f, 1.5f), 0.001f)
        assertEquals(11f, ReaderGestureMath.computePinchedFontSizeSp(12f, 0.5f), 0.001f)
        assertEquals(2.2f, ReaderGestureMath.computeSpreadsheetScale(2.0f, 1.4f), 0.001f)
        assertEquals(0.65f, ReaderGestureMath.computeSpreadsheetScale(0.8f, 0.5f), 0.001f)
    }

    @Test
    fun deviceScanner_skipsSystemAndHiddenDirectoriesAndFormatsLabels() {
        assertTrue(DeviceDocumentScanner.shouldSkipDirectoryName("Android", 0))
        assertTrue(DeviceDocumentScanner.shouldSkipDirectoryName("DCIM", 0))
        assertTrue(DeviceDocumentScanner.shouldSkipDirectoryName(".thumbnails", 2))
        assertFalse(DeviceDocumentScanner.shouldSkipDirectoryName("Download", 0))
        assertFalse(DeviceDocumentScanner.shouldSkipDirectoryName("Zalo", 0))
        assertFalse(DeviceDocumentScanner.shouldSkipDirectoryName("Documents", 1))

        assertEquals("Download", DeviceDocumentScanner.formatSourceLabel("Download/bao-cao.pdf"))
        assertEquals("Zalo", DeviceDocumentScanner.formatSourceLabel("Download/Zalo/hop-dong.docx"))
        assertEquals("Bộ nhớ", DeviceDocumentScanner.formatSourceLabel("ghi-chu.txt"))
    }
}
