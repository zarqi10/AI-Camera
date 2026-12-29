package com.offlineaicamera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offlineaicamera.ui.CameraScreen
import com.offlineaicamera.ui.CameraViewModel
import com.offlineaicamera.ui.DiagnosticsScreen
import com.offlineaicamera.ui.GalleryScreen
import com.offlineaicamera.ui.theme.OfflineAICameraTheme

enum class AppRoute { CAMERA, DIAGNOSTICS, GALLERY }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val requiredPermissions = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()

        setContent {
            OfflineAICameraTheme {
                var cameraGranted by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                var route by remember { mutableStateOf(AppRoute.CAMERA) }
                val viewModel: CameraViewModel = viewModel()

                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    cameraGranted = results[Manifest.permission.CAMERA] == true ||
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                }

                LaunchedEffect(Unit) {
                    if (!cameraGranted) {
                        launcher.launch(requiredPermissions)
                    }
                }

                if (!cameraGranted) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Offline AI Camera",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = getString(R.string.permission_camera_required),
                            color = Color(0xFFCCCCCC),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = { launcher.launch(requiredPermissions) }) {
                            Text(getString(R.string.grant_permissions))
                        }
                    }
                } else {
                    when (route) {
                        AppRoute.CAMERA -> CameraScreen(
                            viewModel = viewModel,
                            onOpenDiagnostics = {
                                viewModel.refreshDiagnostics()
                                route = AppRoute.DIAGNOSTICS
                            },
                            onOpenGallery = {
                                viewModel.refreshGallery()
                                route = AppRoute.GALLERY
                            }
                        )
                        AppRoute.DIAGNOSTICS -> DiagnosticsScreen(
                            viewModel = viewModel,
                            onBack = { route = AppRoute.CAMERA }
                        )
                        AppRoute.GALLERY -> GalleryScreen(
                            viewModel = viewModel,
                            onBack = { route = AppRoute.CAMERA }
                        )
                    }
                }
            }
        }
    }
}
