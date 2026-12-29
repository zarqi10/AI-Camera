package com.offlineaicamera.decision

import com.offlineaicamera.perception.SceneType

enum class FlashRecommendation { OFF, AUTO, ON }
enum class ExtensionRecommendation { NONE, HDR, NIGHT, BOKEH }
enum class FocusPriority { CONTINUOUS_PICTURE, CONTINUOUS_VIDEO, MACRO, FACE_EYE }
enum class MeteringPreference { CENTER_WEIGHTED, HIGHLIGHT_PROTECT, MATRIX_BALANCED, FACE_PRIORITY }

/**
 * Output of the deterministic Photography Decision Engine.
 * Only hardware-supported settings are actually applied by CameraController.
 */
data class CameraDecision(
    val scene: SceneType,
    val confidence: Float,
    val strategySummary: String,
    val evOffsetSteps: Int,
    val preferManualExposure: Boolean,
    val targetIso: Int?,
    val targetShutterNs: Long?,
    val isoCeiling: Int,
    val minShutterNs: Long,
    val focusPriority: FocusPriority,
    val awbMode: Int, // CameraMetadata.CONTROL_AWB_MODE_*
    val awbLabel: String,
    val metering: MeteringPreference,
    val suggestedZoomRatio: Float,
    val flashRecommendation: FlashRecommendation,
    val extensionRecommendation: ExtensionRecommendation,
    val preferVideoStabilization: Boolean,
    val compositionHint: String,
    val stabilityNote: String,
    val lightingNote: String,
    val appliedModeLabel: String
)
