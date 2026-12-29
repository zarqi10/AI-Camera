package com.offlineaicamera.ui

import android.hardware.camera2.CameraMetadata
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.offlineaicamera.camera.CaptureMode
import com.offlineaicamera.camera.FlashOption
import com.offlineaicamera.camera.OperatingMode
import com.offlineaicamera.composition.CompositionOverlay
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenDiagnostics: () -> Unit,
    onOpenGallery: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(state.lensFacing, state.captureMode, state.aspectRatio) {
        viewModel.cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = state.lensFacing,
            captureMode = state.captureMode,
            aspectRatio = state.aspectRatio,
            flashOption = state.flashOption,
            analyzer = viewModel.frameAnalyzer,
            onError = { /* toast surfaced via viewModel */ }
        )
    }

    LaunchedEffect(state.statusToast) {
        if (state.statusToast != null) {
            delay(2200)
            viewModel.clearToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Live Camera Preview
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Optional Composition Overlay (Rule of thirds, horizon level, face boxes)
        CompositionOverlay(
            showGrid = state.showGrid,
            showGuides = state.showCompositionGuides,
            scene = state.decision?.scene ?: state.perception.primaryScene,
            faces = state.perception.faces,
            guidance = state.guidance
        )

        // Top Bar (Clean, minimal controls)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel::cycleFlash) {
                    Icon(
                        imageVector = when (state.flashOption) {
                            FlashOption.OFF -> Icons.Rounded.FlashOff
                            FlashOption.AUTO -> Icons.Rounded.FlashAuto
                            FlashOption.ON -> Icons.Rounded.FlashOn
                        },
                        contentDescription = "Flash",
                        tint = if (state.flashOption == FlashOption.ON) Color(0xFFFFD54F) else Color.White
                    )
                }
                IconButton(onClick = viewModel::cycleTimer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, contentDescription = "Timer", tint = Color.White, modifier = Modifier.size(20.dp))
                        if (state.timerSeconds > 0) {
                            Text("${state.timerSeconds}s", color = Color(0xFFFFD54F), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    text = state.aspectRatio.label,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.cycleAspectRatio() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                IconButton(onClick = viewModel::toggleGrid) {
                    Icon(
                        Icons.Rounded.GridOn,
                        contentDescription = "Grid",
                        tint = if (state.showGrid) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.6f)
                    )
                }
                IconButton(onClick = viewModel::toggleTelemetryChip) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = "AI Settings Info",
                        tint = if (state.showTelemetryChip) Color(0xFF69F0AE) else Color.White
                    )
                }
                IconButton(onClick = onOpenDiagnostics) {
                    Icon(Icons.Rounded.Info, contentDescription = "Hardware Diagnostics", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // AI Mode Indicator & Detected Scene Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sceneName = state.decision?.scene?.displayName ?: state.perception.primaryScene.displayName
                val confPct = ((state.decision?.confidence ?: state.perception.confidence) * 100).toInt()
                Row(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .clickable { viewModel.toggleCompositionGuides() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (state.operatingMode == OperatingMode.AUTO_AI) Color(0xFF69F0AE) else Color(0xFFFFD54F),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.operatingMode == OperatingMode.AUTO_AI) {
                            "AI • $sceneName ($confPct%)"
                        } else {
                            "PRO MANUAL"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Optional Automatic-Setting Telemetry Chip
            AnimatedVisibility(visible = state.showTelemetryChip && state.decision != null) {
                val d = state.decision!!
                Column(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${d.appliedModeLabel}  |  EV ${if (d.evOffsetSteps >= 0) "+" else ""}${d.evOffsetSteps}  |  WB: ${d.awbLabel}  |  ${state.perception.inferenceTimeMs} ms",
                        color = Color(0xFF69F0AE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${d.lightingNote}  •  Thermal: ${state.thermalStatusLabel}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${d.stabilityNote}  •  Engine: ${state.perception.engineSource}",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 10.sp
                    )
                }
            }

            // Subtle composition cue pill
            val cue = state.guidance.primaryCue ?: state.guidance.suggestedAngleNote
            AnimatedVisibility(visible = state.showCompositionGuides && cue != null && state.operatingMode == OperatingMode.AUTO_AI) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cue ?: "",
                        color = Color(0xFFFFE082),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Countdown Overlay
        if (state.countdownRemaining > 0) {
            Text(
                text = "${state.countdownRemaining}",
                color = Color.White,
                fontSize = 84.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Toast Feedback
        state.statusToast?.let { msg ->
            Text(
                text = msg,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 120.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Bottom Controls Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.6f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Quick Zoom selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1.0f, 1.5f, 2.0f, 3.0f).forEach { z ->
                    val selected = kotlin.math.abs(state.manualSettings.zoomRatio - z) < 0.15f
                    Text(
                        text = "${z}x",
                        color = if (selected) Color(0xFFFFD54F) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .background(
                                if (selected) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                                CircleShape
                            )
                            .clickable { viewModel.setZoom(z) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Manual Pro Mode sliders (collapsed completely in AI Auto mode)
            AnimatedVisibility(visible = state.operatingMode == OperatingMode.MANUAL_PRO) {
                val ms = state.manualSettings
                val lens = viewModel.currentLensReport
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(Color(0xFF1A1A1A).copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    val evMin = (lens?.exposureCompensationMin ?: -6).toFloat()
                    val evMax = (lens?.exposureCompensationMax ?: 6).toFloat()
                    Text("EV Compensation: ${if (ms.evOffsetSteps >= 0) "+" else ""}${ms.evOffsetSteps}", color = Color.White, fontSize = 11.sp)
                    Slider(
                        value = ms.evOffsetSteps.toFloat(),
                        onValueChange = { v -> viewModel.updateManualSettings { it.copy(evOffsetSteps = v.toInt(), autoIso = true, autoShutter = true) } },
                        valueRange = evMin..evMax
                    )
                    if (lens?.manualSensorSupported == true) {
                        Text(
                            "ISO: ${if (ms.autoIso) "AUTO" else ms.iso}",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                        Slider(
                            value = ms.iso.toFloat(),
                            onValueChange = { v -> viewModel.updateManualSettings { it.copy(iso = v.toInt(), autoIso = false, autoShutter = false) } },
                            valueRange = (lens.isoRangeMin ?: 100).toFloat()..(lens.isoRangeMax ?: 3200).toFloat()
                        )
                    } else {
                        Text(
                            "Manual ISO/Shutter unavailable (Camera2 MANUAL_SENSOR not exposed on this lens).",
                            color = Color(0xFFFFB74D),
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            CameraMetadata.CONTROL_AWB_MODE_AUTO to "AWB",
                            CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT to "Day",
                            CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT to "Cloudy",
                            CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT to "Tungsten"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = ms.awbMode == mode,
                                onClick = { viewModel.updateManualSettings { it.copy(awbMode = mode) } },
                                label = { Text(label, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Mode Switch Row (AI AUTO / PRO  |  PHOTO / VIDEO)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeTextButton("AI AUTO", state.operatingMode == OperatingMode.AUTO_AI) {
                    viewModel.setOperatingMode(OperatingMode.AUTO_AI)
                }
                ModeTextButton("PRO", state.operatingMode == OperatingMode.MANUAL_PRO) {
                    viewModel.setOperatingMode(OperatingMode.MANUAL_PRO)
                }
                Text("•", color = Color.Gray)
                ModeTextButton("PHOTO", state.captureMode == CaptureMode.PHOTO) {
                    viewModel.setCaptureMode(CaptureMode.PHOTO)
                }
                ModeTextButton("VIDEO", state.captureMode == CaptureMode.VIDEO) {
                    viewModel.setCaptureMode(CaptureMode.VIDEO)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary Shutter Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery button
                IconButton(
                    onClick = onOpenGallery,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
                }

                // Shutter / Record Button
                val isVideo = state.captureMode == CaptureMode.VIDEO
                val outerColor = if (isVideo) Color.White else Color.White
                val innerColor = when {
                    isVideo && state.isRecordingVideo -> Color(0xFFE53935)
                    isVideo -> Color(0xFFE53935)
                    else -> Color.White
                }
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .border(4.dp, outerColor, CircleShape)
                        .clickable { viewModel.onShutterPressed() }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (state.isRecordingVideo) 30.dp else 56.dp)
                            .background(
                                innerColor,
                                if (state.isRecordingVideo) RoundedCornerShape(8.dp) else CircleShape
                            )
                    )
                }

                // Front / Rear Switch
                IconButton(
                    onClick = viewModel::switchCamera,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ModeTextButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f),
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}
