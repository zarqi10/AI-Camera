package com.offlineaicamera.camera

enum class OperatingMode { AUTO_AI, MANUAL_PRO }
enum class CaptureMode { PHOTO, VIDEO }
enum class AspectRatioOption(val label: String) { RATIO_4_3("4:3"), RATIO_16_9("16:9") }
enum class FlashOption(val label: String) { OFF("OFF"), AUTO("AUTO"), ON("ON") }
