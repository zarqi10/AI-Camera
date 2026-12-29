package com.offlineaicamera

import com.offlineaicamera.decision.DeviceMotionState
import com.offlineaicamera.decision.PhotographyDecisionEngine
import com.offlineaicamera.diagnostics.CameraLensReport
import com.offlineaicamera.imageanalysis.ImageAnalysisMetrics
import com.offlineaicamera.perception.PerceptionResult
import com.offlineaicamera.perception.SceneType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotographyDecisionEngineTest {

    private fun fakeLens(manualSensor: Boolean = true): CameraLensReport = CameraLensReport(
        cameraId = "0",
        facing = "BACK",
        hardwareLevel = if (manualSensor) "FULL" else "LIMITED",
        physicalCameraIds = emptyList(),
        isLogicalMultiCamera = false,
        manualSensorSupported = manualSensor,
        manualPostProcessingSupported = false,
        rawSupported = manualSensor,
        isoRangeMin = if (manualSensor) 100 else null,
        isoRangeMax = if (manualSensor) 3200 else null,
        exposureTimeNsMin = if (manualSensor) 100_000L else null,
        exposureTimeNsMax = if (manualSensor) 1_000_000_000L else null,
        maxFrameDurationNs = null,
        focusModes = listOf("CONTINUOUS_PICTURE", "AUTO", "MACRO"),
        minimumFocusDistanceDiopters = 10f,
        awbModes = listOf("AUTO", "DAYLIGHT", "CLOUDY_DAYLIGHT"),
        exposureCompensationMin = -6,
        exposureCompensationMax = 6,
        exposureCompensationStep = 0.33f,
        flashAvailable = true,
        zoomRatioMin = 1.0f,
        zoomRatioMax = 10.0f,
        supportedJpegSizes = listOf("4000x3000"),
        supportedVideoFpsRanges = listOf("[30, 30]"),
        availableVideoStabilizationModes = listOf("ON"),
        availableOpticalStabilizationModes = emptyList(),
        supportedExtensions = listOf("HDR", "NIGHT"),
        availableCaptureRequestKeysCount = 40,
        focalLengthsMm = listOf(5.4f),
        apertures = listOf(1.7f),
        sensorPhysicalSizeMm = "8.0 x 6.0 mm",
        pixelArraySize = "4000x3000"
    )

    @Test
    fun hysteresisPreventsSingleFrameSceneFlicker() {
        val engine = PhotographyDecisionEngine(sceneHysteresisFrames = 3)
        val food = PerceptionResult(primaryScene = SceneType.FOOD, confidence = 0.8f)
        val metrics = ImageAnalysisMetrics(meanLuma = 120f)
        val motion = DeviceMotionState()
        val lens = fakeLens()

        // First two frames should stay on GENERAL
        assertEquals(SceneType.GENERAL, engine.decide(food, metrics, motion, lens, false).scene)
        assertEquals(SceneType.GENERAL, engine.decide(food, metrics, motion, lens, false).scene)
        // Third consecutive frame promotes candidate to stable
        engine.decide(food, metrics, motion, lens, false)
        assertEquals(SceneType.FOOD, engine.decide(food, metrics, motion, lens, false).scene)
    }

    @Test
    fun movingSubjectPrefersFastShutterWhenManualSensorSupported() {
        val engine = PhotographyDecisionEngine(sceneHysteresisFrames = 1)
        val action = PerceptionResult(primaryScene = SceneType.ACTION_MOVING, confidence = 0.9f, isMovingSubject = true)
        val metrics = ImageAnalysisMetrics(meanLuma = 140f, motionScore = 30f)
        val lens = fakeLens(manualSensor = true)

        engine.decide(action, metrics, DeviceMotionState(), lens, false)
        val decision = engine.decide(action, metrics, DeviceMotionState(), lens, false)

        assertTrue(decision.preferManualExposure)
        assertEquals(1_000_000_000L / 250L, decision.targetShutterNs)
    }

    @Test
    fun unsupportedManualSensorFallsBackToAutoAe() {
        val engine = PhotographyDecisionEngine(sceneHysteresisFrames = 1)
        val action = PerceptionResult(primaryScene = SceneType.ACTION_MOVING, confidence = 0.9f, isMovingSubject = true)
        val metrics = ImageAnalysisMetrics(meanLuma = 140f, motionScore = 30f)
        val lens = fakeLens(manualSensor = false)

        engine.decide(action, metrics, DeviceMotionState(), lens, false)
        val decision = engine.decide(action, metrics, DeviceMotionState(), lens, false)

        assertFalse(decision.preferManualExposure)
    }
}
