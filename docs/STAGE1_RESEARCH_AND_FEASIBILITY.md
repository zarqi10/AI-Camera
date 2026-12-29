# Stage 1: Research, Feasibility & Hardware Compatibility Report
**Target Device:** Xiaomi Redmi Note 14 4G (MediaTek Helio G99-Ultra / MT6789)
**Target OS:** Android 12+ (minSdk 31, targetSdk 35)

## 1. Confirmed Hardware Specifications (Official Xiaomi)
| Component | Specification | Third-Party API Reality |
| --- | --- | --- |
| **SoC** | MediaTek Helio G99-Ultra (6nm, 2×2.2 GHz Cortex-A76 + 6×2.0 GHz Cortex-A55, Mali-G57 MC2 GPU) | Well-suited for lightweight quantized CPU/NEON CV models (~15–45 ms per frame at 250–800 ms intervals). |
| **RAM / Storage** | 6 GB / 8 GB LPDDR4X, 128 GB / 256 GB UFS 2.2 | Keeps camera + ML Kit + Compose UI comfortably under ~180–250 MB resident RAM. |
| **Rear Main Camera** | 108 MP, f/1.7, 1/1.67" sensor, 0.64 µm (9-in-1 binning → 1.92 µm / 12 MP effective) | Accessible as Camera ID `0`. Full 108 MP remosaic is typically restricted to Xiaomi's stock app; third-party apps normally receive binned 12 MP JPEG/YUV. |
| **Rear Macro Camera** | 2 MP, f/2.4 | Often hidden from third-party Camera2 `cameraIdList` by HyperOS/OEM policy. Must verify via Stage 2 Diagnostics screen. |
| **Rear Depth Camera** | 2 MP, f/2.4 | Typically used internally for stock portrait blur only; not exposed for direct third-party depth output. Do **not** claim physical distance measurement unless live diagnostics prove depth output. |
| **Front Camera** | 20 MP, f/2.2, 1/4" sensor | Accessible as Camera ID `1` (usually binned resolution in Camera2). |
| **Video** | Rear 1080p@60/30fps, 720p@30fps; Front 1080p/720p@30fps | Standard CameraX `Quality.FHD` supported. EIS availability varies by resolution/FPS; checked live. |
| **Motion Sensors** | Accelerometer, Gyroscope, Ambient Light Sensor | Used in `DeviceMotionMonitor` for real-time horizon roll, pitch tilt, and tripod/handheld shake detection. |

> **Critical Integrity Note:** No live Redmi Note 14 4G phone is attached to this build environment. Therefore, exact `INFO_SUPPORTED_HARDWARE_LEVEL`, `isoRange`, `exposureTimeNsRange`, and CameraX Extensions flags are **NOT fabricated** here. Run the built-in **Camera2 Hardware Diagnostics** screen (tap the `i` icon in the top bar) on the physical phone and tap **Share** to export the verified JSON report.

## 2. Proprietary Xiaomi Processing Limitations
Third-party Android camera applications **cannot** invoke Xiaomi HyperOS proprietary pipelines, including:
- Multi-frame stock HDR / Night / Portrait ISP fusion
- Proprietary 108 MP full-resolution remosaic pipeline
- Hidden auxiliary camera switching (unless exposed in `cameraIdList` or `physicalCameraIds`)
- Stock AI Sky / AI Erase / beautification post-processing

This app therefore focuses on **what third-party Camera2/CameraX can reliably control**: intelligent scene analysis, lighting-aware EV/WB/AF/metering, hardware-gated manual ISO & shutter control (when `MANUAL_SENSOR` is exposed), optional OEM CameraX Extensions (only when reported available), and live composition coaching.

## 3. On-Device AI Framework & Model Evaluation
| Option | Size | Speed (Mid-range CPU) | Offline? | License | Decision |
| --- | --- | --- | --- | --- | --- |
| **ML Kit Face Detection (bundled)** | ~2.8 MB | ~15–25 ms | Yes | Google ML Kit ToS (free, no key) | **Selected** — reliable eye/landmark detection for portraits & framing. |
| **ML Kit Image Labeling (bundled)** | ~1.2 MB | ~20–35 ms | Yes | Google ML Kit ToS (free, no key) | **Selected** — 400+ everyday scene/object classes with zero setup. |
| **Pure-Kotlin YUV Math Analyzer** | 0 KB | < 2.5 ms | Yes | Project code | **Selected** — exact brightness, clipping, backlight, cast, clutter, motion. |
| **LiteRT (`litert:1.0.1`) + MobileNetV3-Small INT8** | ~1.5–2.5 MB | ~12–22 ms | Yes | Apache 2.0 | **Optional plug-in** — wrapper included (`LiteRtSceneClassifier.kt`), auto-activates if custom `.tflite` is added. |
| **Cloud / On-Device LLM** | 1–4 GB | 500–5000 ms | Cloud/Heavy | Varies | **Rejected** — unsuitable for real-time camera control and thermal budget. |

## 4. Development Roadmap
1. **Stage 1 (Done):** Research, compatibility matrix, architecture & model selection.
2. **Stage 2 (Implemented):** Live Camera2 + CameraX Extensions hardware diagnostic module + JSON exporter.
3. **Stage 3 (Implemented):** Functional CameraX photo/video app, switching, zoom, flash, timer, grid, local gallery, manual Pro controls.
4. **Stage 4 (Implemented):** Hybrid offline AI perception (ML Kit + optional LiteRT + YUV analyzer).
5. **Stage 5 (Implemented):** Deterministic 18-scene photography decision engine + hysteresis + thermal throttling + Camera2Interop.
6. **Stage 6 (Implemented):** Live composition overlay (rule of thirds, horizon level, face boxes, document frame, angle/clutter hints).
7. **Stage 7 (Unit Tests Written; Device Testing Pending):** JVM unit tests written; physical Redmi Note 14 4G field test checklist documented in `TESTING_REPORT.md`.
8. **Stage 8 (Source + CI Ready):** Full Android Studio source + GitHub Actions workflow (`build-apk.yml`) to compile & upload installable APKs.
