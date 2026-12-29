package com.offlineaicamera.perception

import android.graphics.RectF

data class DetectedFaceInfo(
    /** Normalized [0..1] bounding box in preview coordinates (portrait-oriented). */
    val box: RectF,
    val confidence: Float,
    val leftEyeVisible: Boolean,
    val rightEyeVisible: Boolean,
    val headEulerY: Float = 0f,
    val headEulerZ: Float = 0f
)

data class LabelScore(
    val text: String,
    val confidence: Float
)

data class PerceptionResult(
    val primaryScene: SceneType = SceneType.GENERAL,
    val confidence: Float = 0.5f,
    val faces: List<DetectedFaceInfo> = emptyList(),
    val labels: List<LabelScore> = emptyList(),
    val isLowLight: Boolean = false,
    val isMovingSubject: Boolean = false,
    val isCloseUpEstimated: Boolean = false,
    val primarySubjectBox: RectF? = null,
    val inferenceTimeMs: Long = 0L,
    val engineSource: String = "Hybrid (ML Kit + YUV)"
)
