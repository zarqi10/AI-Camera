package com.offlineaicamera

import com.offlineaicamera.imageanalysis.YuvImageAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YuvImageAnalyzerTest {

    @Test
    fun uniformBrightGridReportsHighlightClipping() {
        val analyzer = YuvImageAnalyzer()
        val w = 10
        val h = 10
        val grid = IntArray(w * h) { 252 }
        val sumY = (252 * w * h).toDouble()
        val sumSqY = (252.0 * 252.0) * (w * h)

        val m = analyzer.computeMetricsFromGrid(
            grid = grid,
            gridW = w,
            gridH = h,
            sumY = sumY,
            sumSqY = sumSqY,
            count = w * h,
            centerLuma = 252f,
            borderLuma = 252f,
            highlightClip = w * h,
            shadowClip = 0,
            avgU = 0f,
            avgV = 0f,
            timestampMs = 100L
        )

        assertEquals(252f, m.meanLuma, 0.1f)
        assertTrue(m.highlightClipRatio > 0.99f)
        assertEquals("Neutral", m.colorCastLabel)
    }

    @Test
    fun backlitSceneIsDetected() {
        val analyzer = YuvImageAnalyzer()
        val grid = IntArray(100) { 128 }
        val m = analyzer.computeMetricsFromGrid(
            grid = grid,
            gridW = 10,
            gridH = 10,
            sumY = 12800.0,
            sumSqY = 128.0 * 128.0 * 100,
            count = 100,
            centerLuma = 70f,
            borderLuma = 200f,
            highlightClip = 10,
            shadowClip = 5,
            avgU = -5f,
            avgV = 12f,
            timestampMs = 200L
        )
        assertTrue(m.isBacklit)
        assertEquals("Warm", m.colorCastLabel)
    }
}
