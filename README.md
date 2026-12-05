# Cosmic Live Studio (MIRROR // ADB)

Client-only Wireless ADB & scrcpy protocol receiver. Screen mirroring + remote touch control
from a host Android device (HP 1) to a client Android device (HP 2) over Wi-Fi / hotspot,
without installing anything on the host.

## Platform Target
- Min SDK 26 (Android 8.0)
- Target SDK 34 (Android 14)
- Kotlin 1.9.24
- Android Gradle Plugin 8.3.2
- Jetpack Compose (BOM 2024.04.01)

## Architecture (Client-Only ADB / scrcpy)
1. **Wireless Debugging Pairing** — TLS 1.3 + SPAKE2+ PAKE to host pairing port; RSA key pair (adbkey / adbkey.pub) stored in app private storage.
2. **ADB TCP/TLS Shell** — connection to host connect port.
3. **Server Bootstrap** — push `app/src/main/assets/scrcpy-server.jar` (scrcpy-server v2.7) to `/data/local/tmp/scrcpy-server.jar` via ADB SYNC, then launch via `app_process`.
4. **Video** — H.264 hardware decode via MediaCodec to SurfaceView.
5. **Control** — touch gestures on client converted to scrcpy `INJECT_TOUCH_EVENT` / `INJECT_KEYCODE` and sent back to host.

## Dependencies
- `org.conscrypt:conscrypt-android:2.5.2` — TLS 1.3 Wireless Debugging (Android 11+)
- `org.bouncycastle:bcprov-jdk18on:1.78.1` & `bcpkix-jdk18on:1.78.1` — X.509 RSA 2048-bit certs & SPAKE2+ pairing
- Jetpack Compose, DataStore, Lifecycle

## Local Build
Run from the project root (the `/storage/emulated/0` partition is `noexec`, so use `bash gradlew`):

```bash
bash gradlew clean assembleDebug lintDebug
```

## CI / CD
GitHub Actions workflow (`.github/workflows/build-apk.yml`) builds the debug APK on every push to `main`/`master` and on `workflow_dispatch`. The `scrcpy-server.jar` asset is downloaded automatically during the build if missing.

## Directory Structure
```
CosmicLiveStudio/
├── .github/workflows/build-apk.yml
├── app/build.gradle.kts
├── app/src/main/AndroidManifest.xml
├── app/src/main/assets/scrcpy-server.jar
├── app/src/main/java/com/cosmic/livestudio/...  (Kotlin sources)
├── app/src/main/res/...                          (values, font/jetbrains_mono.ttf)
├── build.gradle.kts
├── settings.gradle.kts
├── gradle/wrapper/gradle-wrapper.properties
├── gradlew
├── gradlew.bat
├── desain.html
└── README.md
```

## UI Reference
Visual single source of truth: `desain.html` (Monochrome OLED Dark Mode: `#000000`, JetBrains Mono, Inter).
# retry
# retry build
# retry build with AGP 8.3.2 + Kotlin 1.9.22 + Compose Compiler 1.5.8
