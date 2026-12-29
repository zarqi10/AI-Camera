# Known Limitations & Troubleshooting Guide

## Common Xiaomi / Redmi Note 14 4G Limitations
1. **2 MP Macro or Depth Lens Missing:** HyperOS frequently hides auxiliary 2 MP sensors from third-party Camera2 `cameraIdList`. If only ID `0` (rear main) and ID `1` (front) appear in Diagnostics, third-party apps cannot physically select the 2 MP macro lens.
2. **Manual ISO / Shutter Disabled in Pro Mode:** If Diagnostics reports `Manual Sensor: NO` (`LIMITED` hardware level), the Pro screen displays a clear notice and keeps EV Compensation and White Balance active instead of crashing.
3. **108 MP Full-Res Output Unavailable:** Xiaomi restricts full 108 MP remosaic capture to the stock camera app; third-party apps capture binned 12 MP frames (better low-light signal-to-noise ratio anyway).
4. **No True Physical Distance:** Without exposed Camera2 depth output, composition cues use normalized face/subject framing ratios rather than claiming centimetre/metre distances.

## Troubleshooting
- **Gradle sync fails in Android Studio:** Ensure JDK 17 is selected under *Settings → Build, Execution, Deployment → Build Tools → Gradle*.
- **Black preview on first launch:** Verify `CAMERA` permission is granted in Android Settings → Apps → Offline AI Camera.
- **Gallery appears empty:** Confirm `READ_MEDIA_IMAGES` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 12) permission is granted and at least one photo has been captured to `DCIM/OfflineAICamera`.
