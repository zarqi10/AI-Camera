package com.offlineaicamera.diagnostics

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Live hardware diagnostic probe for Android Camera2 + CameraX Extensions.
 * Designed specifically to reveal what Xiaomi HyperOS / MediaTek Helio G99
 * actually exposes to third-party apps on the Redmi Note 14 4G.
 */
class Camera2Diagnostics(private val context: Context) {

    suspend fun runFullInspection(): DeviceCameraReport = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val warnings = mutableListOf<String>()
        val lenses = mutableListOf<CameraLensReport>()

        val extensionSupport = probeExtensionsSafely()

        val cameraIds = runCatching { manager.cameraIdList }.getOrElse { err ->
            warnings.add("Failed to query cameraIdList: ${err.message}")
            emptyArray()
        }

        for (id in cameraIds) {
            runCatching {
                val c = manager.getCameraCharacteristics(id)
                lenses.add(inspectCamera(id, c, extensionSupport))
            }.onFailure { err ->
                warnings.add("Camera ID '$id' inspection failed: ${err.message}")
            }
        }

        if (lenses.none { it.facing == "BACK" && it.manualSensorSupported }) {
            warnings.add(
                "No rear camera reports REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR. " +
                    "Auto AI mode will safely rely on EV compensation, metering, focus, and CameraX auto AE/AWB."
            )
        }
        if (lenses.size <= 2) {
            warnings.add(
                "Only ${lenses.size} logical camera IDs exposed. Auxiliary rear lenses " +
                    "(e.g., 2MP macro / 2MP depth) may be hidden from third-party Camera2 APIs by OEM policy."
            )
        }

        DeviceCameraReport(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            device = Build.DEVICE,
            hardware = Build.HARDWARE,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            generatedAtIso = Instant.now().toString(),
            lenses = lenses,
            warnings = warnings
        )
    }

    private fun inspectCamera(
        id: String,
        c: CameraCharacteristics,
        extensionSupport: Map<Int, List<String>>
    ): CameraLensReport {
        val facingInt = c.get(CameraCharacteristics.LENS_FACING)
        val facing = when (facingInt) {
            CameraCharacteristics.LENS_FACING_BACK -> "BACK"
            CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
            CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN($facingInt)"
        }

        val hwLevel = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN"
        }

        val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val hasManualSensor = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val hasManualPost = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
        val hasRaw = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val isLogicalMulti = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)

        val physicalIds = c.physicalCameraIds.toList().sorted()
        val isoRange = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val maxFrameDuration = c.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)

        val focusModes = (c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0))
            .map { afModeName(it) }
        val minFocusDistance = c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val awbModes = (c.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: IntArray(0))
            .map { awbModeName(it) }

        val evRange = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val evStep = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0f

        val flashAvailable = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
        val zoomRange = c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)

        val streamMap = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            ?.take(12)
            ?.map { "${it.width}x${it.height}" }
            ?: emptyList()

        val fpsRanges = (c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray())
            .map { "[${it.lower}, ${it.upper}]" }

        val videoStabModes = (c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0))
            .map {
                when (it) {
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF -> "OFF"
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON -> "ON"
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION -> "PREVIEW_STABILIZATION"
                    else -> "MODE_$it"
                }
            }

        val oisModes = (c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0))
            .map {
                when (it) {
                    CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF -> "OFF"
                    CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON -> "ON"
                    else -> "MODE_$it"
                }
            }

        val focalLengths = (c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: FloatArray(0)).toList()
        val apertures = (c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES) ?: FloatArray(0)).toList()
        val physicalSize = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.let {
            "${"%.2f".format(it.width)} x ${"%.2f".format(it.height)} mm"
        }
        val pixelArray = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.let {
            "${it.width}x${it.height}"
        }

        val exts = when (facingInt) {
            CameraCharacteristics.LENS_FACING_BACK -> extensionSupport[CameraSelector.LENS_FACING_BACK] ?: emptyList()
            CameraCharacteristics.LENS_FACING_FRONT -> extensionSupport[CameraSelector.LENS_FACING_FRONT] ?: emptyList()
            else -> emptyList()
        }

        return CameraLensReport(
            cameraId = id,
            facing = facing,
            hardwareLevel = hwLevel,
            physicalCameraIds = physicalIds,
            isLogicalMultiCamera = isLogicalMulti,
            manualSensorSupported = hasManualSensor,
            manualPostProcessingSupported = hasManualPost,
            rawSupported = hasRaw,
            isoRangeMin = isoRange?.lower,
            isoRangeMax = isoRange?.upper,
            exposureTimeNsMin = expRange?.lower,
            exposureTimeNsMax = expRange?.upper,
            maxFrameDurationNs = maxFrameDuration,
            focusModes = focusModes,
            minimumFocusDistanceDiopters = minFocusDistance,
            awbModes = awbModes,
            exposureCompensationMin = evRange?.lower ?: 0,
            exposureCompensationMax = evRange?.upper ?: 0,
            exposureCompensationStep = evStep,
            flashAvailable = flashAvailable,
            zoomRatioMin = zoomRange?.lower,
            zoomRatioMax = zoomRange?.upper,
            supportedJpegSizes = jpegSizes,
            supportedVideoFpsRanges = fpsRanges,
            availableVideoStabilizationModes = videoStabModes,
            availableOpticalStabilizationModes = oisModes,
            supportedExtensions = exts,
            availableCaptureRequestKeysCount = c.availableCaptureRequestKeys.size,
            focalLengthsMm = focalLengths,
            apertures = apertures,
            sensorPhysicalSizeMm = physicalSize,
            pixelArraySize = pixelArray
        )
    }

    private fun probeExtensionsSafely(): Map<Int, List<String>> {
        val result = mutableMapOf<Int, MutableList<String>>()
        runCatching {
            val provider = ProcessCameraProvider.getInstance(context).get(3, TimeUnit.SECONDS)
            val extManager = ExtensionsManager.getInstanceAsync(context, provider).get(3, TimeUnit.SECONDS)
            val modes = listOf(
                ExtensionMode.BOKEH to "BOKEH",
                ExtensionMode.HDR to "HDR",
                ExtensionMode.NIGHT to "NIGHT",
                ExtensionMode.FACE_RETOUCH to "FACE_RETOUCH",
                ExtensionMode.AUTO to "AUTO"
            )
            listOf(
                CameraSelector.LENS_FACING_BACK to CameraSelector.DEFAULT_BACK_CAMERA,
                CameraSelector.LENS_FACING_FRONT to CameraSelector.DEFAULT_FRONT_CAMERA
            ).forEach { (facing, selector) ->
                val list = mutableListOf<String>()
                modes.forEach { (mode, label) ->
                    if (extManager.isExtensionAvailable(selector, mode)) {
                        list.add(label)
                    }
                }
                result[facing] = list
            }
        }
        return result
    }

    fun exportReportToJsonFile(report: DeviceCameraReport): File {
        val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val file = File(dir, "camera2_report_${report.device}_${System.currentTimeMillis()}.json")
        file.writeText(toJsonString(report))
        return file
    }

    fun toJsonString(report: DeviceCameraReport): String {
        val root = JSONObject().apply {
            put("manufacturer", report.manufacturer)
            put("model", report.model)
            put("device", report.device)
            put("hardware", report.hardware)
            put("androidVersion", report.androidVersion)
            put("sdkInt", report.sdkInt)
            put("generatedAtIso", report.generatedAtIso)
            put("warnings", JSONArray(report.warnings))
            val lensArr = JSONArray()
            report.lenses.forEach { lens ->
                lensArr.put(
                    JSONObject().apply {
                        put("cameraId", lens.cameraId)
                        put("facing", lens.facing)
                        put("hardwareLevel", lens.hardwareLevel)
                        put("physicalCameraIds", JSONArray(lens.physicalCameraIds))
                        put("isLogicalMultiCamera", lens.isLogicalMultiCamera)
                        put("manualSensorSupported", lens.manualSensorSupported)
                        put("manualPostProcessingSupported", lens.manualPostProcessingSupported)
                        put("rawSupported", lens.rawSupported)
                        put("isoRange", if (lens.isoRangeMin != null) "${lens.isoRangeMin}-${lens.isoRangeMax}" else JSONObject.NULL)
                        put("exposureTimeNsRange", if (lens.exposureTimeNsMin != null) "${lens.exposureTimeNsMin}-${lens.exposureTimeNsMax}" else JSONObject.NULL)
                        put("maxFrameDurationNs", lens.maxFrameDurationNs ?: JSONObject.NULL)
                        put("focusModes", JSONArray(lens.focusModes))
                        put("minimumFocusDistanceDiopters", lens.minimumFocusDistanceDiopters ?: JSONObject.NULL)
                        put("awbModes", JSONArray(lens.awbModes))
                        put("evRange", "${lens.exposureCompensationMin}..${lens.exposureCompensationMax} (step ${lens.exposureCompensationStep})")
                        put("flashAvailable", lens.flashAvailable)
                        put("zoomRange", if (lens.zoomRatioMin != null) "${lens.zoomRatioMin}-${lens.zoomRatioMax}" else JSONObject.NULL)
                        put("topJpegSizes", JSONArray(lens.supportedJpegSizes))
                        put("fpsRanges", JSONArray(lens.supportedVideoFpsRanges))
                        put("videoStabilizationModes", JSONArray(lens.availableVideoStabilizationModes))
                        put("opticalStabilizationModes", JSONArray(lens.availableOpticalStabilizationModes))
                        put("supportedExtensions", JSONArray(lens.supportedExtensions))
                        put("availableCaptureRequestKeysCount", lens.availableCaptureRequestKeysCount)
                        put("focalLengthsMm", JSONArray(lens.focalLengthsMm))
                        put("apertures", JSONArray(lens.apertures))
                        put("sensorPhysicalSizeMm", lens.sensorPhysicalSizeMm ?: JSONObject.NULL)
                        put("pixelArraySize", lens.pixelArraySize ?: JSONObject.NULL)
                    }
                )
            }
            put("lenses", lensArr)
        }
        return root.toString(2)
    }

    private fun afModeName(mode: Int): String = when (mode) {
        CameraMetadata.CONTROL_AF_MODE_OFF -> "OFF"
        CameraMetadata.CONTROL_AF_MODE_AUTO -> "AUTO"
        CameraMetadata.CONTROL_AF_MODE_MACRO -> "MACRO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO -> "CONTINUOUS_VIDEO"
        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE -> "CONTINUOUS_PICTURE"
        CameraMetadata.CONTROL_AF_MODE_EDOF -> "EDOF"
        else -> "AF_$mode"
    }

    private fun awbModeName(mode: Int): String = when (mode) {
        CameraMetadata.CONTROL_AWB_MODE_OFF -> "OFF"
        CameraMetadata.CONTROL_AWB_MODE_AUTO -> "AUTO"
        CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT -> "INCANDESCENT"
        CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT -> "FLUORESCENT"
        CameraMetadata.CONTROL_AWB_MODE_WARM_FLUORESCENT -> "WARM_FLUORESCENT"
        CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT -> "DAYLIGHT"
        CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "CLOUDY_DAYLIGHT"
        CameraMetadata.CONTROL_AWB_MODE_TWILIGHT -> "TWILIGHT"
        CameraMetadata.CONTROL_AWB_MODE_SHADE -> "SHADE"
        else -> "AWB_$mode"
    }
}
