package com.offlineaicamera.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.MotionEvent
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.offlineaicamera.decision.CameraDecision
import com.offlineaicamera.diagnostics.CameraLensReport
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Hardware-aware CameraX + Camera2Interop controller.
 * - Uses CameraX for rock-solid preview, photo capture, and video recording.
 * - Uses Camera2Interop to apply EV, AF mode, AWB, manual ISO/shutter, and video stabilisation
 *   strictly gated by the live [CameraLensReport].
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var imageAnalysis: ImageAnalysis? = null

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var currentLensFacing: Int = CameraSelector.LENS_FACING_BACK
    private var lastAppliedZoom = 1.0f
    private var lastAppliedEv = 0
    private var lastAppliedManual = false

    val isRecordingVideo: Boolean
        get() = activeRecording != null

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        captureMode: CaptureMode,
        aspectRatio: AspectRatioOption,
        flashOption: FlashOption,
        analyzer: ImageAnalysis.Analyzer,
        onError: (String) -> Unit
    ) {
        currentLensFacing = lensFacing
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                provider.unbindAll()

                val targetAspect = when (aspectRatio) {
                    AspectRatioOption.RATIO_4_3 -> AspectRatio.RATIO_4_3
                    AspectRatioOption.RATIO_16_9 -> AspectRatio.RATIO_16_9
                }
                val resSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(targetAspect, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, analyzer) }
                imageAnalysis = analysis

                if (captureMode == CaptureMode.PHOTO) {
                    val imgCap = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setFlashMode(toImageCaptureFlash(flashOption))
                        .setResolutionSelector(resSelector)
                        .build()
                    imageCapture = imgCap
                    videoCapture = null
                    camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCap, analysis)
                } else {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.FHD))
                        .build()
                    val vidCap = VideoCapture.withOutput(recorder)
                    videoCapture = vidCap
                    imageCapture = null
                    camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCap, analysis)
                }

                // Enable tap-to-focus & metering
                previewView.setOnTouchListener { v, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        camera?.cameraControl?.startFocusAndMetering(action)
                        v.performClick()
                    }
                    true
                }

                lastAppliedEv = Int.MIN_VALUE
                lastAppliedManual = false
                lastAppliedZoom = -1f
            }.onFailure { err ->
                Log.e(TAG, "Camera bind failed", err)
                onError("Camera error: ${err.message}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Smoothly applies an AI decision using only hardware-supported Camera2 keys.
     */
    fun applyAiDecision(decision: CameraDecision, lens: CameraLensReport?) {
        val cam = camera ?: return
        val cam2 = Camera2CameraControl.from(cam.cameraControl)

        if (decision.evOffsetSteps != lastAppliedEv && !decision.preferManualExposure) {
            cam.cameraControl.setExposureCompensationIndex(decision.evOffsetSteps)
            lastAppliedEv = decision.evOffsetSteps
        }

        val optionsBuilder = CaptureRequestOptions.Builder()

        // Apply AWB mode only if reported as supported
        if (lens != null && awbModeSupported(decision.awbMode, lens.awbModes)) {
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, decision.awbMode)
        }

        // Video stabilization if supported
        if (decision.preferVideoStabilization && lens?.availableVideoStabilizationModes?.contains("ON") == true) {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
            )
        }

        if (decision.preferManualExposure && lens?.manualSensorSupported == true &&
            decision.targetIso != null && decision.targetShutterNs != null
        ) {
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, decision.targetIso)
                .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, decision.targetShutterNs)
            lastAppliedManual = true
        } else if (lastAppliedManual) {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CameraMetadata.CONTROL_AE_MODE_ON
            )
            lastAppliedManual = false
        }

        cam2.setCaptureRequestOptions(optionsBuilder.build())
    }

    /**
     * Applies user Manual Pro settings with strict hardware range clamping.
     */
    fun applyManualSettings(manual: ManualSettings, lens: CameraLensReport?) {
        val cam = camera ?: return
        val cam2 = Camera2CameraControl.from(cam.cameraControl)
        val options = CaptureRequestOptions.Builder()

        val clampedZoom = manual.zoomRatio.coerceIn(
            lens?.zoomRatioMin ?: 1.0f,
            lens?.zoomRatioMax ?: 4.0f
        )
        if (kotlin.math.abs(clampedZoom - lastAppliedZoom) > 0.02f) {
            cam.cameraControl.setZoomRatio(clampedZoom)
            lastAppliedZoom = clampedZoom
        }

        if (manual.autoIso && manual.autoShutter) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            val ev = manual.evOffsetSteps.coerceIn(
                lens?.exposureCompensationMin ?: -6,
                lens?.exposureCompensationMax ?: 6
            )
            cam.cameraControl.setExposureCompensationIndex(ev)
            lastAppliedManual = false
        } else if (lens?.manualSensorSupported == true) {
            val iso = manual.iso.coerceIn(lens.isoRangeMin ?: 100, lens.isoRangeMax ?: 3200)
            val exp = manual.shutterSpeedNs.coerceIn(
                lens.exposureTimeNsMin ?: 100_000L,
                lens.exposureTimeNsMax ?: 1_000_000_000L
            )
            options
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
            lastAppliedManual = true
        }

        if (manual.autoFocus) {
            options.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        } else if ((lens?.minimumFocusDistanceDiopters ?: 0f) > 0f) {
            val maxD = lens!!.minimumFocusDistanceDiopters!!
            options
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, manual.focusDistanceDiopters.coerceIn(0f, maxD))
        }

        options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, manual.awbMode)
        cam2.setCaptureRequestOptions(options.build())
    }

    fun setZoomRatio(ratio: Float) {
        camera?.cameraControl?.setZoomRatio(ratio)
        lastAppliedZoom = ratio
    }

    fun updateFlashMode(flashOption: FlashOption) {
        imageCapture?.flashMode = toImageCaptureFlash(flashOption)
    }

    fun capturePhoto(
        onSaved: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val imgCap = imageCapture ?: run {
            onError("Photo capture not ready")
            return
        }
        val name = "OAI_${timestamp()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/OfflineAICamera")
            }
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        imgCap.takePicture(
            output,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onSaved(outputFileResults.savedUri?.toString() ?: name)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError("Capture failed: ${exception.message}")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun toggleVideoRecording(
        includeAudio: Boolean,
        onStateChanged: (Boolean, String?) -> Unit
    ) {
        val active = activeRecording
        if (active != null) {
            active.stop()
            activeRecording = null
            onStateChanged(false, null)
            return
        }
        val vidCap = videoCapture ?: run {
            onStateChanged(false, "Video mode not ready")
            return
        }
        val name = "OAI_${timestamp()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/OfflineAICamera")
            }
        }
        val options = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        var pending = vidCap.output.prepareRecording(context, options)
        if (includeAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStateChanged(true, null)
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onStateChanged(false, "Video error: ${event.error}")
                    } else {
                        onStateChanged(false, "Saved video to DCIM/OfflineAICamera")
                    }
                }
            }
        }
    }

    fun release() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
        cameraProvider?.unbindAll()
        analysisExecutor.shutdown()
    }

    private fun toImageCaptureFlash(opt: FlashOption): Int = when (opt) {
        FlashOption.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashOption.ON -> ImageCapture.FLASH_MODE_ON
    }

    private fun awbModeSupported(mode: Int, supportedNames: List<String>): Boolean {
        val name = when (mode) {
            CameraMetadata.CONTROL_AWB_MODE_AUTO -> "AUTO"
            CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT -> "DAYLIGHT"
            CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "CLOUDY_DAYLIGHT"
            CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT -> "INCANDESCENT"
            CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT -> "FLUORESCENT"
            CameraMetadata.CONTROL_AWB_MODE_SHADE -> "SHADE"
            else -> return false
        }
        return name in supportedNames
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())

    companion object {
        private const val TAG = "CameraController"
    }
}
