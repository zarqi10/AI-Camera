package com.offlineaicamera.decision

import com.offlineaicamera.diagnostics.CameraLensReport
import com.offlineaicamera.imageanalysis.ImageAnalysisMetrics
import com.offlineaicamera.perception.PerceptionResult
import com.offlineaicamera.perception.SceneType

/**
 * Deterministic Photography Decision & Feedback Engine.
 *
 * Key engineering principles:
 * - No LLM in the real-time loop.
 * - Hysteresis prevents scene flickering and exposure hunting.
 * - Never blindly pushes ISO or slow shutter to maximise brightness.
 * - Never emits unsupported Camera2 settings; falls back cleanly to CameraX auto AE/AWB.
 */
class PhotographyDecisionEngine(
    private val sceneHysteresisFrames: Int = 3
) {
    private var stableScene: SceneType = SceneType.GENERAL
    private var candidateScene: SceneType = SceneType.GENERAL
    private var candidateCount: Int = 0
    private var lastEvSteps: Int = 0

    fun decide(
        perception: PerceptionResult,
        metrics: ImageAnalysisMetrics,
        motion: DeviceMotionState,
        lens: CameraLensReport?,
        isVideoMode: Boolean
    ): CameraDecision {
        // 1. Scene hysteresis so rapid frame flicker doesn't oscillate settings
        val incomingScene = if (isVideoMode) SceneType.VIDEO else perception.primaryScene
        if (incomingScene == stableScene) {
            candidateScene = incomingScene
            candidateCount = 0
        } else if (incomingScene == candidateScene) {
            candidateCount++
            if (candidateCount >= sceneHysteresisFrames || incomingScene == SceneType.VIDEO) {
                stableScene = incomingScene
                candidateCount = 0
            }
        } else {
            candidateScene = incomingScene
            candidateCount = 1
        }

        val strategy = SceneStrategies.forScene(stableScene)

        // 2. Adaptive EV offset from live highlight/shadow/backlight feedback
        var targetEv = strategy.baseEvSteps
        val lightingNote = when {
            metrics.highlightClipRatio > 0.04f -> {
                targetEv -= 1
                "Bright highlights detected — reducing EV to protect detail"
            }
            metrics.isBacklit -> {
                targetEv += 1
                "Backlit subject detected — lifting exposure slightly"
            }
            metrics.meanLuma < 36f && stableScene == SceneType.NIGHT -> {
                "Very dim scene — balancing noise & stability"
            }
            metrics.meanLuma < 58f -> {
                "Low light — keeping ISO controlled"
            }
            metrics.meanLuma > 195f && metrics.highlightClipRatio > 0.02f -> {
                targetEv -= 1
                "Strong daylight — protecting highlights"
            }
            else -> "Balanced lighting (${metrics.colorCastLabel}, ~${metrics.estimatedColorTempKelvin}K)"
        }

        // Clamp to real hardware EV range
        val hwMinEv = lens?.exposureCompensationMin ?: -6
        val hwMaxEv = lens?.exposureCompensationMax ?: 6
        targetEv = targetEv.coerceIn(hwMinEv, hwMaxEv)

        // Smooth EV deadband to prevent jitter
        if (kotlin.math.abs(targetEv - lastEvSteps) >= 1) {
            lastEvSteps = lastEvSteps + (targetEv - lastEvSteps).coerceIn(-1, 1)
        }

        // 3. Hardware-aware manual shutter/ISO decision
        // Only intervene manually when hardware supports MANUAL_SENSOR AND scene strongly benefits
        // (e.g., fast-moving subject or tripod night shot). Otherwise let Camera2 AE/AWB excel.
        val supportsManual = lens?.manualSensorSupported == true &&
            lens.isoRangeMin != null && lens.isoRangeMax != null &&
            lens.exposureTimeNsMin != null && lens.exposureTimeNsMax != null

        var preferManual = false
        var targetIso: Int? = null
        var targetShutterNs: Long? = null
        var appliedLabel = "Auto AE/AWB + AI EV"

        if (supportsManual && !isVideoMode) {
            when {
                stableScene == SceneType.ACTION_MOVING && metrics.meanLuma >= 65f -> {
                    preferManual = true
                    targetShutterNs = (1_000_000_000L / 250L).coerceIn(
                        lens!!.exposureTimeNsMin!!,
                        lens.exposureTimeNsMax!!
                    )
                    targetIso = 800.coerceIn(lens.isoRangeMin!!, lens.isoRangeMax!!)
                    appliedLabel = "AI Fast Shutter (1/250s)"
                }
                stableScene == SceneType.NIGHT && motion.isTripodStable -> {
                    preferManual = true
                    targetShutterNs = 200_000_000L.coerceIn( // 1/5s when tripod-steady
                        lens!!.exposureTimeNsMin!!,
                        lens.exposureTimeNsMax!!
                    )
                    targetIso = 400.coerceIn(lens.isoRangeMin!!, lens.isoRangeMax!!)
                    appliedLabel = "AI Tripod Night (1/5s)"
                }
            }
        }

        val stabilityNote = when {
            motion.isTripodStable -> "Rock steady (tripod/braced)"
            motion.isHandheldStable -> "Handheld steady"
            else -> "Hand shake detected — hold still for sharper photo"
        }

        // 4. Flash recommendation (conservative: avoid harsh direct flash in portraits/food/docs)
        val flash = when {
            isVideoMode -> FlashRecommendation.OFF
            stableScene == SceneType.DOCUMENT && metrics.meanLuma < 80f -> FlashRecommendation.AUTO
            metrics.meanLuma < 26f && stableScene == SceneType.GENERAL -> FlashRecommendation.AUTO
            else -> FlashRecommendation.OFF
        }

        // 5. CameraX Extension recommendation (only if device actually exposes it)
        val availableExts = lens?.supportedExtensions ?: emptyList()
        val ext = when {
            isVideoMode -> ExtensionRecommendation.NONE
            strategy.preferNight && "NIGHT" in availableExts -> ExtensionRecommendation.NIGHT
            strategy.preferBokeh && "BOKEH" in availableExts -> ExtensionRecommendation.BOKEH
            (strategy.preferHdr || metrics.dynamicRangeHigh) && "HDR" in availableExts -> ExtensionRecommendation.HDR
            else -> ExtensionRecommendation.NONE
        }

        val zoom = strategy.suggestedZoom.coerceIn(
            lens?.zoomRatioMin ?: 1.0f,
            (lens?.zoomRatioMax ?: 4.0f).coerceAtMost(3.0f)
        )

        return CameraDecision(
            scene = stableScene,
            confidence = perception.confidence,
            strategySummary = strategy.summary,
            evOffsetSteps = lastEvSteps,
            preferManualExposure = preferManual,
            targetIso = targetIso,
            targetShutterNs = targetShutterNs,
            isoCeiling = strategy.isoCeiling,
            minShutterNs = strategy.minShutterNs,
            focusPriority = strategy.focusPriority,
            awbMode = strategy.defaultAwbMode,
            awbLabel = strategy.awbLabel,
            metering = strategy.metering,
            suggestedZoomRatio = zoom,
            flashRecommendation = flash,
            extensionRecommendation = ext,
            preferVideoStabilization = isVideoMode,
            compositionHint = strategy.compositionAdvice,
            stabilityNote = stabilityNote,
            lightingNote = lightingNote,
            appliedModeLabel = appliedLabel
        )
    }

    fun reset() {
        stableScene = SceneType.GENERAL
        candidateScene = SceneType.GENERAL
        candidateCount = 0
        lastEvSteps = 0
    }
}
