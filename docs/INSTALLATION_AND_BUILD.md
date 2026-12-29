# Installation & Reproducible Build Instructions

## Option 1: Build APK Automatically with GitHub Actions (No Local SDK Needed)
1. Create a new GitHub repository and push the contents of `OfflineAICamera/` to the `main` branch.
2. GitHub Actions automatically runs `.github/workflows/build-apk.yml`, which:
   - Installs JDK 17, Android SDK, and Gradle 8.10.2
   - Runs JVM unit tests (`gradle :app:testDebugUnitTest`)
   - Builds `app-debug.apk` and debug-signed `app-release.apk`
3. Open the **Actions** tab → select the latest workflow run → download **`offline-ai-camera-debug-apk`** or **`offline-ai-camera-release-apk`**.
4. Transfer the `.apk` to your Redmi Note 14 4G, enable **Install from unknown sources** for your file manager, and install.

## Option 2: Build Locally in Android Studio
1. Install **Android Studio Ladybug (2024.2+)** with Android SDK Platform 35 and JDK 17.
2. Open the `OfflineAICamera/` directory.
3. Let Gradle sync (downloads CameraX, Compose, ML Kit, and LiteRT dependencies).
4. Connect your Redmi Note 14 4G via USB (with **USB debugging** enabled) and press **Run (`Shift+F10`)**.

## Option 3: Local Command Line
```bash
cd OfflineAICamera
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`
