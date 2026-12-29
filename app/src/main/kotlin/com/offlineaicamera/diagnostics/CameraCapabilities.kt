package com.offlineaicamera.diagnostics

/**
 * Full Camera2 hardware inspection snapshot for a single logical or physical camera.
 * Every field is read directly from live [android.hardware.camera2.CameraCharacteristics].
 * Never fabricated or inferred from device marketing specs.
 */
data class CameraLensReport(
    val cameraId: String,
    val facing: String,
    val hardwareLevel: String,
    val physicalCameraIds: List<String>,
    val isLogicalMultiCamera: Boolean,
    val manualSensorSupported: Boolean,
    val manualPostProcessingSupported: Boolean,
    val rawSupported: Boolean,
    val isoRangeMin: Int?,
    val isoRangeMax: Int?,
    val exposureTimeNsMin: Long?,
    val exposureTimeNsMax: Long?,
    val maxFrameDurationNs: Long?,
    val focusModes: List<String>,
    val minimumFocusDistanceDiopters: Float?,
    val awbModes: List<String>,
    val exposureCompensationMin: Int,
    val exposureCompensationMax: Int,
    val exposureCompensationStep: Float,
    val flashAvailable: Boolean,
    val zoomRatioMin: Float?,
    val zoomRatioMax: Float?,
    val supportedJpegSizes: List<String>,
    val supportedVideoFpsRanges: List<String>,
    val availableVideoStabilizationModes: List<String>,
    val availableOpticalStabilizationModes: List<String>,
    val supportedExtensions: List<String>,
    val availableCaptureRequestKeysCount: Int,
    val focalLengthsMm: List<Float>,
    val apertures: List<Float>,
    val sensorPhysicalSizeMm: String?,
    val pixelArraySize: String?
)

data class DeviceCameraReport(
    val manufacturer: String,
    val model: String,
    val device: String,
    val hardware: String,
    val androidVersion: String,
    val sdkInt: Int,
    val generatedAtIso: String,
    val lenses: List<CameraLensReport>,
    val warnings: List<String>
)
