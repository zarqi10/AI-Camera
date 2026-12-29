package com.offlineaicamera.composition

import com.offlineaicamera.decision.DeviceMotionState
import com.offlineaicamera.imageanalysis.ImageAnalysisMetrics
import com.offlineaicamera.perception.PerceptionResult
import com.offlineaicamera.perception.SceneType
import kotlin.math.abs

data class CompositionGuidance(
    val primaryCue: String? = null,
    val isHorizonLevel: Boolean = true,
    val horizonRollDegrees: Float = 0f,
    val subjectEdgeWarning: Boolean = false,
    val backgroundDistractionWarning: Boolean = false,
    val suggestedAngleNote: String? = null
)

/**
 * Evaluates framing geometry, rule of thirds, headroom, horizon alignment,
 * vertical tilt, and background clutter without fabricating physical depth distances.
 */
class CompositionAnalyzer {

    fun analyze(
        perception: PerceptionResult,
        metrics: ImageAnalysisMetrics,
        motion: DeviceMotionState
    ): CompositionGuidance {
        val roll = motion.rollDegrees
        val isLevel = abs(roll) <= 2.2f
        val cues = mutableListOf<String>()
        var edgeWarning = false

        val subject = perception.primarySubjectBox
        if (subject != null) {
            if (subject.left < 0.05f || subject.right > 0.95f) {
                edgeWarning = true
                cues.add("Subject close to edge — step slightly back or re-centre")
            }
            if (perception.primaryScene == SceneType.PORTRAIT_SINGLE) {
                when {
                    subject.top < 0.06f -> cues.add("Give a little more headroom above the head")
                    subject.top > 0.36f -> cues.add("Tilt down slightly to reduce empty space overhead")
                }
                if (subject.height() > 0.58f) {
                    cues.add("Very close framing — step back for balanced portrait proportions")
                }
            }
            if (perception.primaryScene == SceneType.PORTRAIT_FULL_BODY && subject.top > 0.25f) {
                cues.add("Tilt slightly up or step back to include the full body")
            }
            if (perception.primaryScene == SceneType.PORTRAIT_GROUP && (subject.left < 0.06f || subject.right > 0.94f)) {
                cues.add("Move back slightly so everyone fits comfortably inside the frame")
            }
        }

        if (!isLevel && (perception.primaryScene == SceneType.LANDSCAPE ||
                perception.primaryScene == SceneType.ARCHITECTURE ||
                perception.primaryScene == SceneType.SUNSET_SUNRISE)
        ) {
            val dir = if (roll > 0) "counter-clockwise" else "clockwise"
            cues.add("Tilt slightly $dir (${"%.1f".format(abs(roll))}°) to level horizon")
        }

        val clutterWarning = metrics.backgroundClutterScore > 0.72f &&
            (perception.primaryScene == SceneType.PORTRAIT_SINGLE ||
                perception.primaryScene == SceneType.PRODUCT ||
                perception.primaryScene == SceneType.FOOD)

        if (clutterWarning) {
            cues.add("Busy background detected — shift angle for a cleaner backdrop")
        }

        val angleNote = when (perception.primaryScene) {
            SceneType.FOOD -> "45° or top-down angle works best"
            SceneType.DOCUMENT -> "Hold phone parallel above the page"
            SceneType.ARCHITECTURE -> if (abs(motion.pitchDegrees) > 12f) "Keep phone upright for straight verticals" else "Vertical lines look straight"
            SceneType.ANIMAL -> "Lower camera toward eye level"
            else -> null
        }

        return CompositionGuidance(
            primaryCue = cues.firstOrNull(),
            isHorizonLevel = isLevel,
            horizonRollDegrees = roll,
            subjectEdgeWarning = edgeWarning,
            backgroundDistractionWarning = clutterWarning,
            suggestedAngleNote = angleNote
        )
    }
}
