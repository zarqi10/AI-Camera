# Privacy Policy — Offline AI Camera

**Effective Date:** December 2026

1. **100% On-Device Processing:** All live camera analysis, scene detection, face detection, lighting math, and composition guidance run locally on your smartphone.
2. **No Internet Permission:** This application does not request `android.permission.INTERNET` in `AndroidManifest.xml`. It cannot transmit data over Wi-Fi or mobile data.
3. **No Uploads, Accounts, or API Keys:** Photos, videos, camera frames, and diagnostic reports never leave your device unless you explicitly press the **Share** button inside the Diagnostics screen.
4. **No Analytics or Tracking:** Zero third-party analytics, crash telemetry, or advertising SDKs are included.
5. **Minimal Permissions:**
   - `CAMERA`: Capture photos, record video, and run local preview analysis.
   - `RECORD_AUDIO`: Optional audio recording during video capture.
   - `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 12): Display your local captures inside the in-app gallery.
6. **Local Storage:** Photos and videos are saved exclusively to `DCIM/OfflineAICamera` on your device.
