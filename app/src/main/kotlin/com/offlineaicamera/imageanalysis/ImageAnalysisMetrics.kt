package com.offlineaicamera.imageanalysis

/**
 * Mathematical image quality & lighting metrics computed strictly on-device
 * from subsampled YUV_420_888 preview buffers (zero heap churn).
 */
data class ImageAnalysisMetrics(
    val meanLuma: Float = 128f,                 // 0..255
    val centerLuma: Float = 128f,               // 0..255 (subject metering weight)
    val lumaStdDev: Float = 40f,                // Contrast proxy
    val highlightClipRatio: Float = 0f,         // Fraction of pixels >= 248
    val shadowClipRatio: Float = 0f,            // Fraction of pixels <= 12
    val estimatedColorTempKelvin: Int = 5500,   // Coarse WB estimate from U/V planes
    val colorCastLabel: String = "Neutral",     // Warm / Cool / Greenish / Magenta / Neutral
    val estimatedNoiseScore: Float = 0f,        // 0..1 (local high-frequency variance)
    val sharpnessScore: Float = 0.5f,           // 0..1 (Laplacian energy proxy)
    val motionScore: Float = 0f,                // Mean absolute frame-to-frame luma diff
    val backgroundClutterScore: Float = 0.3f,   // Edge variance outside center subject region
    val dynamicRangeHigh: Boolean = false,      // Simultaneous highlight + shadow stress
    val isBacklit: Boolean = false,             // Bright surround, darker center
    val timestampMs: Long = 0L
)
