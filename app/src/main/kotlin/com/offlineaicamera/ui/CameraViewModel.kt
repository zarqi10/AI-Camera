package com.offlineaicamera.ui

import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlineaicamera.camera.AspectRatioOption
import com.offlineaicamera.camera.CameraController
import com.offlineaicamera.camera.CaptureMode
import com.offlineaicamera.camera.FlashOption
import com.offlineaicamera.camera.ManualSettings
import com.offlineaicamera.camera.OperatingMode
import com.offlineaicamera.composition.CompositionAnalyzer
import com.offlineaicamera.composition.CompositionGuidance
import com.offlineaicamera.decision.CameraDecision
import com.offlineaicamera.decision.DeviceMotionMonitor
import com.offlineaicamera.decision.PhotographyDecisionEngine
import com.offlineaicamera.diagnostics.Camera2Diagnostics
import com.offlineaicamera.diagnostics.CameraLensReport
import com.offlineaicamera.diagnostics.DeviceCameraReport
import com.offlineaicamera.imageanalysis.ImageAnalysisMetrics
import com.offlineaicamera.imageanalysis.YuvImageAnalyzer
import com.offlineaicamera.perception.HybridPerceptionEngine
import com.offlineaicamera.perception.PerceptionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class GalleryItem(
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean
)

data class CameraUiState(
    val operatingMode: OperatingMode = OperatingMode.AUTO_AI,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val flashOption: FlashOption = FlashOption.AUTO,
    val timerSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val showGrid: Boolean = true,
    val showCompositionGuides: Boolean = true,
    val showTelemetryChip: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val thermalStatusLabel: String = "Nominal",
    val perception: PerceptionResult = PerceptionResult(),
    val metrics: ImageAnalysisMetrics = ImageAnalysisMetrics(),
    val decision: CameraDecision? = null,
    val guidance: CompositionGuidance = CompositionGuidance(),
    val manualSettings: ManualSettings = ManualSettings(),
    val diagnosticsReport: DeviceCameraReport? = null,
    val diagnosticsLoading: Boolean = false,
    val galleryItems: List<GalleryItem> = emptyList(),
    val latestThumbnailUri: Uri? = null,
    val statusToast: String? = null
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext

    val cameraController = CameraController(appContext)
    private val diagnostics = Camera2Diagnostics(appContext)
    private val yuvAnalyzer = YuvImageAnalyzer(sampleStep = 8)
    private val perceptionEngine = HybridPerceptionEngine(appContext)
    private val decisionEngine = PhotographyDecisionEngine(sceneHysteresisFrames = 3)
    private val compositionAnalyzer = CompositionAnalyzer()
    private val motionMonitor = DeviceMotionMonitor(appContext)
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val analyzingBusy = AtomicBoolean(false)
    private var lastInferenceMs = 0L
    private var timerJob: Job? = null

    init {
        motionMonitor.start()
        refreshDiagnostics()
        refreshGallery()
    }

    val currentLensReport: CameraLensReport?
        get() {
            val facingName = if (_uiState.value.lensFacing == CameraSelector.LENS_FACING_BACK) "BACK" else "FRONT"
            return _uiState.value.diagnosticsReport?.lenses?.firstOrNull { it.facing == facingName }
        }

    @OptIn(ExperimentalGetImage::class)
    val frameAnalyzer = ImageAnalysis.Analyzer { imageProxy: ImageProxy ->
        val now = SystemClock.elapsedRealtime()
        val thermalInterval = computeThermalThrottleMs()
        if (now - lastInferenceMs < thermalInterval || !analyzingBusy.compareAndSet(false, true)) {
            imageProxy.close()
            return@Analyzer
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            analyzingBusy.set(false)
            imageProxy.close()
            return@Analyzer
        }

        lastInferenceMs = now
        val rotation = imageProxy.imageInfo.rotationDegrees

        // Mathematical YUV pass runs synchronously (fast, < 2.5 ms) before ML Kit
        val metrics = runCatching { yuvAnalyzer.analyze(mediaImage, now) }.getOrDefault(ImageAnalysisMetrics())

        viewModelScope.launch {
            try {
                val isVideo = _uiState.value.captureMode == CaptureMode.VIDEO
                val perception = perceptionEngine.analyzeFrame(mediaImage, rotation, metrics, isVideo)
                val motion = motionMonitor.currentState
                val lens = currentLensReport
                val decision = decisionEngine.decide(perception, metrics, motion, lens, isVideo)
                val guidance = compositionAnalyzer.analyze(perception, metrics, motion)

                _uiState.update {
                    it.copy(
                        perception = perception,
                        metrics = metrics,
                        decision = decision,
                        guidance = guidance,
                        thermalStatusLabel = thermalLabel()
                    )
                }

                if (_uiState.value.operatingMode == OperatingMode.AUTO_AI) {
                    withContext(Dispatchers.Main) {
                        cameraController.applyAiDecision(decision, lens)
                    }
                }
            } finally {
                imageProxy.close()
                analyzingBusy.set(false)
            }
        }
    }

    private fun computeThermalThrottleMs(): Long = when (powerManager.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_SEVERE,
        PowerManager.THERMAL_STATUS_CRITICAL,
        PowerManager.THERMAL_STATUS_EMERGENCY,
        PowerManager.THERMAL_STATUS_SHUTDOWN -> 800L
        PowerManager.THERMAL_STATUS_MODERATE -> 450L
        else -> 250L
    }

    private fun thermalLabel(): String = when (powerManager.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_SEVERE,
        PowerManager.THERMAL_STATUS_CRITICAL,
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Hot (Throttled)"
        PowerManager.THERMAL_STATUS_MODERATE -> "Warm (Balanced)"
        else -> "Nominal"
    }

    fun setOperatingMode(mode: OperatingMode) {
        _uiState.update { it.copy(operatingMode = mode) }
        if (mode == OperatingMode.MANUAL_PRO) {
            cameraController.applyManualSettings(_uiState.value.manualSettings, currentLensReport)
        } else {
            _uiState.value.decision?.let { cameraController.applyAiDecision(it, currentLensReport) }
        }
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_uiState.value.isRecordingVideo) return
        _uiState.update { it.copy(captureMode = mode) }
    }

    fun switchCamera() {
        if (_uiState.value.isRecordingVideo) return
        yuvAnalyzer.reset()
        decisionEngine.reset()
        val next = if (_uiState.value.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _uiState.update { it.copy(lensFacing = next) }
    }

    fun cycleAspectRatio() {
        val next = if (_uiState.value.aspectRatio == AspectRatioOption.RATIO_4_3) {
            AspectRatioOption.RATIO_16_9
        } else {
            AspectRatioOption.RATIO_4_3
        }
        _uiState.update { it.copy(aspectRatio = next) }
    }

    fun cycleFlash() {
        val next = when (_uiState.value.flashOption) {
            FlashOption.OFF -> FlashOption.AUTO
            FlashOption.AUTO -> FlashOption.ON
            FlashOption.ON -> FlashOption.OFF
        }
        cameraController.updateFlashMode(next)
        _uiState.update { it.copy(flashOption = next) }
    }

    fun cycleTimer() {
        val next = when (_uiState.value.timerSeconds) {
            0 -> 3
            3 -> 10
            else -> 0
        }
        _uiState.update { it.copy(timerSeconds = next) }
    }

    fun toggleGrid() = _uiState.update { it.copy(showGrid = !it.showGrid) }
    fun toggleCompositionGuides() = _uiState.update { it.copy(showCompositionGuides = !it.showCompositionGuides) }
    fun toggleTelemetryChip() = _uiState.update { it.copy(showTelemetryChip = !it.showTelemetryChip) }

    fun updateManualSettings(transform: (ManualSettings) -> ManualSettings) {
        val updated = transform(_uiState.value.manualSettings)
        _uiState.update { it.copy(manualSettings = updated) }
        if (_uiState.value.operatingMode == OperatingMode.MANUAL_PRO) {
            cameraController.applyManualSettings(updated, currentLensReport)
        }
    }

    fun setZoom(ratio: Float) {
        val maxZoom = currentLensReport?.zoomRatioMax ?: 4.0f
        val clamped = ratio.coerceIn(1.0f, maxZoom)
        cameraController.setZoomRatio(clamped)
        _uiState.update { it.copy(manualSettings = it.manualSettings.copy(zoomRatio = clamped)) }
    }

    fun onShutterPressed() {
        if (_uiState.value.captureMode == CaptureMode.VIDEO) {
            val hasAudio = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            cameraController.toggleVideoRecording(includeAudio = hasAudio) { recording, message ->
                _uiState.update { it.copy(isRecordingVideo = recording, statusToast = message) }
                if (!recording) refreshGallery()
            }
            return
        }

        val timer = _uiState.value.timerSeconds
        if (timer == 0) {
            performCapture()
        } else {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (sec in timer downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = sec) }
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownRemaining = 0) }
                performCapture()
            }
        }
    }

    private fun performCapture() {
        cameraController.capturePhoto(
            onSaved = {
                _uiState.update { it.copy(statusToast = "Saved to DCIM/OfflineAICamera") }
                refreshGallery()
            },
            onError = { err ->
                _uiState.update { it.copy(statusToast = err) }
            }
        )
    }

    fun clearToast() = _uiState.update { it.copy(statusToast = null) }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(diagnosticsLoading = true) }
            val report = diagnostics.runFullInspection()
            _uiState.update { it.copy(diagnosticsReport = report, diagnosticsLoading = false) }
        }
    }

    fun exportAndShareDiagnostics(context: Context) {
        val report = _uiState.value.diagnosticsReport ?: return
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { diagnostics.exportReportToJsonFile(report) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Camera2 Diagnostic Report"))
        }
    }

    fun getDiagnosticsJson(): String {
        val report = _uiState.value.diagnosticsReport ?: return "{}"
        return diagnostics.toJsonString(report)
    }

    fun refreshGallery() {
        viewModelScope.launch(Dispatchers.IO) {
            val items = mutableListOf<GalleryItem>()
            runCatching {
                val projection = arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME
                )
                val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
                val args = arrayOf("%OfflineAICamera%")
                val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
                appContext.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    sort
                )?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    while (c.moveToNext() && items.size < 40) {
                        val id = c.getLong(idCol)
                        val name = c.getString(nameCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        items.add(GalleryItem(uri, name, isVideo = false))
                    }
                }
            }
            _uiState.update { it.copy(galleryItems = items, latestThumbnailUri = items.firstOrNull()?.uri) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        motionMonitor.stop()
        perceptionEngine.close()
        cameraController.release()
    }
}
