# Technical Architecture

## End-to-End Offline Pipeline

```mermaid
flowchart LR
    A["CameraX ImageAnalysis (YUV_420_888)"] --> B["Thermal Throttler (250 / 450 / 800 ms)"]
    B --> C["YuvImageAnalyzer (Math: Luma, Clip, Cast, Motion, Clutter)"]
    B --> D["HybridPerceptionEngine (ML Kit Face + Labeling + Optional LiteRT)"]
    E["DeviceMotionMonitor (Accel: Roll, Pitch, Stability)"] --> F["PhotographyDecisionEngine (18 Scenes + Hysteresis)"]
    C --> F
    D --> F
    G["Camera2Diagnostics (Live Hardware Caps)"] --> F
    F --> H["CameraController (CameraX + Camera2Interop)"]
    C --> I["CompositionAnalyzer"]
    D --> I
    E --> I
    I --> J["CompositionOverlay (Canvas: Grid, Level, Face Box)"]
```

## Module Separation
- **`diagnostics/`**: Probes live `CameraCharacteristics` & CameraX `ExtensionsManager`, exports JSON reports via `FileProvider`.
- **`imageanalysis/`**: Zero-allocation strided `YUV_420_888` sampling for brightness, center/border weighting, highlight/shadow clipping, coarse CCT (Kelvin), color cast, Laplacian sharpness/noise, background clutter, and frame-to-frame motion.
- **`perception/`**: Hybrid offline perception (`HybridPerceptionEngine`) fusing bundled ML Kit Face Detection, bundled ML Kit Image Labeling, optional custom INT8 LiteRT classifier (`LiteRtSceneClassifier`), and YUV heuristics into 18 `SceneType` categories.
- **`decision/`**: Deterministic `SceneStrategies` (18 distinct profiles), `DeviceMotionMonitor` (accelerometer tilt/shake), and `PhotographyDecisionEngine` (hysteresis, EV deadband, hardware-gated manual shutter/ISO, conservative flash, extension selection).
- **`composition/`**: `CompositionAnalyzer` + Jetpack Compose `CompositionOverlay` for rule of thirds, horizon level, face boxes, headroom, edge warnings, and document guide.
- **`camera/`**: `CameraController` bridging CameraX (`Preview`, `ImageCapture`, `VideoCapture`, `ImageAnalysis`) with `Camera2Interop` for safe, clamped parameter writes.
- **`ui/`**: Clean dark-theme Jetpack Compose UI (`CameraScreen`, `DiagnosticsScreen`, `GalleryScreen`, `CameraViewModel`).

## Thermal & Battery Safeguards
`CameraViewModel.computeThermalThrottleMs()` reads `PowerManager.currentThermalStatus`:
- **Nominal / Light:** 250 ms minimum interval (~4 Hz max AI analysis)
- **Moderate:** 450 ms (~2.2 Hz)
- **Severe / Critical:** 800 ms (~1.25 Hz)
- Camera preview stays smooth at native frame rate because `ImageAnalysis` uses `STRATEGY_KEEP_ONLY_LATEST` on a single background executor.
