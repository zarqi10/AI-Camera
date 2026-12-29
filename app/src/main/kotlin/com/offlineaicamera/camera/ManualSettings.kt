package com.offlineaicamera.camera

import android.hardware.camera2.CameraMetadata

/**
 * User-controlled values for Manual Professional mode.
 * Only hardware-supported settings are sent to Camera2Interop.
 */
data class ManualSettings(
    val iso: Int = 200,
    val autoIso: Boolean = true,
    val shutterSpeedNs: Long = 1_000_000_000L / 125L,
    val autoShutter: Boolean = true,
    val evOffsetSteps: Int = 0,
    val focusDistanceDiopters: Float = 0f,
    val autoFocus: Boolean = true,
    val awbMode: Int = CameraMetadata.CONTROL_AWB_MODE_AUTO,
    val zoomRatio: Float = 1.0f
)
