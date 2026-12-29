package com.offlineaicamera

import com.offlineaicamera.composition.CompositionAnalyzer
import com.offlineaicamera.decision.DeviceMotionState
import com.offlineaicamera.imageanalysis.ImageAnalysisMetrics
import com.offlineaicamera.perception.PerceptionResult
import com.offlineaicamera.perception.SceneType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionAnalyzerTest {

    private val analyzer = CompositionAnalyzer()

    @Test
    fun tiltedLandscapeTriggersHorizonLevelCue() {
        val perception = PerceptionResult(primaryScene = SceneType.LANDSCAPE, confidence = 0.85f)
        val motion = DeviceMotionState(rollDegrees = 6.5f)
        val guidance = analyzer.analyze(perception, ImageAnalysisMetrics(), motion)

        assertFalse(guidance.isHorizonLevel)
        assertNotNull(guidance.primaryCue)
        assertTrue(guidance.primaryCue!!.contains("level horizon"))
    }

    @Test
    fun clutteredPortraitTriggersBackgroundWarning() {
        val perception = PerceptionResult(primaryScene = SceneType.PORTRAIT_SINGLE, confidence = 0.9f)
        val metrics = ImageAnalysisMetrics(backgroundClutterScore = 0.85f)
        val guidance = analyzer.analyze(perception, metrics, DeviceMotionState())

        assertTrue(guidance.backgroundDistractionWarning)
    }
}
