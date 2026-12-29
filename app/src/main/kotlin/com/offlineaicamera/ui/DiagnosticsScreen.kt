package com.offlineaicamera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineaicamera.diagnostics.CameraLensReport

@Composable
fun DiagnosticsScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val report = state.diagnosticsReport

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E0E))
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    "Camera2 Hardware Diagnostics",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row {
                IconButton(onClick = { viewModel.refreshDiagnostics() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White)
                }
                IconButton(onClick = { viewModel.exportAndShareDiagnostics(context) }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Export JSON", tint = Color(0xFFFFD54F))
                }
            }
        }

        if (state.diagnosticsLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = Color(0xFFFFD54F))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Probing live Camera2 & CameraX Extensions...", color = Color.LightGray)
            }
        } else if (report != null) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("${report.manufacturer} ${report.model}", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Device: ${report.device}  |  Hardware: ${report.hardware}", color = Color.LightGray, fontSize = 12.sp)
                            Text("Android ${report.androidVersion} (API ${report.sdkInt})", color = Color.LightGray, fontSize = 12.sp)
                            Text("Exposed Camera IDs: ${report.lenses.size}", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                if (report.warnings.isNotEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF33260F)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Compatibility Notes", color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                report.warnings.forEach { w ->
                                    Text("• $w", color = Color(0xFFFFE0B2), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                items(report.lenses) { lens ->
                    LensReportCard(lens)
                }
            }
        }
    }
}

@Composable
private fun LensReportCard(lens: CameraLensReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                "Camera ID ${lens.cameraId} — ${lens.facing} (${lens.hardwareLevel})",
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            DiagLine("Manual Sensor", if (lens.manualSensorSupported) "YES" else "NO")
            DiagLine("RAW / DNG", if (lens.rawSupported) "YES" else "NO")
            DiagLine("ISO Range", if (lens.isoRangeMin != null) "${lens.isoRangeMin} – ${lens.isoRangeMax}" else "Not exposed")
            DiagLine("Exposure Range (ns)", if (lens.exposureTimeNsMin != null) "${lens.exposureTimeNsMin} – ${lens.exposureTimeNsMax}" else "Not exposed")
            DiagLine("EV Range", "${lens.exposureCompensationMin}..${lens.exposureCompensationMax} (step ${lens.exposureCompensationStep})")
            DiagLine("Zoom Range", if (lens.zoomRatioMin != null) "${lens.zoomRatioMin}x – ${lens.zoomRatioMax}x" else "N/A")
            DiagLine("Flash", if (lens.flashAvailable) "Available" else "None")
            DiagLine("Min Focus Dist (diopters)", lens.minimumFocusDistanceDiopters?.toString() ?: "Fixed/N/A")
            DiagLine("AF Modes", lens.focusModes.joinToString(", "))
            DiagLine("AWB Modes", lens.awbModes.joinToString(", "))
            DiagLine("Video Stab", lens.availableVideoStabilizationModes.joinToString(", "))
            DiagLine("OIS", lens.availableOpticalStabilizationModes.joinToString(", "))
            DiagLine("CameraX Extensions", if (lens.supportedExtensions.isEmpty()) "None" else lens.supportedExtensions.joinToString(", "))
            DiagLine("Physical Camera IDs", if (lens.physicalCameraIds.isEmpty()) "None" else lens.physicalCameraIds.joinToString(", "))
            DiagLine("Pixel Array", lens.pixelArraySize ?: "N/A")
            DiagLine("Physical Sensor", lens.sensorPhysicalSizeMm ?: "N/A")
            DiagLine("Top JPEG Sizes", lens.supportedJpegSizes.take(5).joinToString(", "))
            DiagLine("FPS Ranges", lens.supportedVideoFpsRanges.joinToString(", "))
        }
    }
}

@Composable
private fun DiagLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("$label: ", color = Color(0xFFAAAAAA), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(value, color = Color.White, fontSize = 11.sp)
    }
}
