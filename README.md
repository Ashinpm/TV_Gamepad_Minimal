# PosePad TV — Camera Pose Game Controller for Android TV

Turn your Android phone's camera into a low-latency motion controller for **Subway Surfers** and other Android TV games. PosePad TV runs **Google ML Kit Pose Detection** on-device and sends instant **`input keyevent`** commands to your TV over Wi-Fi using a single persistent ADB shell stream.

## Highlights

- **Ultra-low latency ADB**: Keeps ONE `TCP_NODELAY` socket and ONE persistent interactive `shell:` session open — writing `input keyevent 19/20/21/22\n` directly instead of slow `input swipe` touch interpolation (saving 100–300 ms per move) or reconnecting per gesture.
- **Smart motion detection**: Scale-invariant torso-normalized pose tracking with velocity-first rising-edge triggers, adaptive EMA baseline calibration, hysteresis (no bounce-back double-triggers), and two modes:
  - **Quick Step / Lean** (great for small living rooms)
  - **3-Lane Floor Zones** (Left / Center / Right floor spots)
- **Front & Back camera switching**: One-tap toggle on the live camera HUD.
- **Multi-game profiles**: Ships with **Subway Surfers** (default), **Temple Run / 3D Runner**, **Racing / Lane Steering**, **Platformer / Retro Arcade**, and **Custom Game** with fully editable Android `KeyEvent` mappings.
- **Built-in TV Setup Guide**: Step-by-step Android TV debugging instructions (including Android 11+ `adb tcpip 5555` setup) right inside the app.
- **Local-network security**:
  - RSA-2048 ADB keypair encrypted at rest via **Android Keystore (AES-256-GCM)** inside `noBackupFilesDir` (`allowBackup="false"`).
  - SHA-256 public key fingerprint displayed during TV pairing and key rotation support.
  - **LAN-only enforcement** blocking public internet IPs by default.
  - Strict numeric keycode sanitization preventing shell injection.
  - `cleartextTrafficPermitted="false"` network security config; no camera video ever leaves the device.

## Default Subway Surfers Mapping

| Body Motion | Action | KeyEvent Code |
|---|---|---|
| Jump up | Jump | `19` (`DPAD_UP`) |
| Duck / Squat | Roll | `20` (`DPAD_DOWN`) |
| Step / Lean Left | Move Left | `21` (`DPAD_LEFT`) |
| Step / Lean Right | Move Right | `22` (`DPAD_RIGHT`) |
| Both Hands Up (hold briefly) | Hoverboard / Special | `62` (`SPACE`, optional double-tap) |

## Project Structure

```
app/src/main/java/com/posepad/tv/
├── adb/
│   ├── AdbProtocol.kt            # 24-byte LE ADB wire protocol codec
│   ├── AdbKeyManager.kt          # RSA-2048 + Android Keystore AES-256-GCM + ADB pubkey/sig
│   ├── LocalNetworkValidator.kt  # RFC1918 LAN check + numeric keycode sanitizer
│   └── AdbClient.kt              # Persistent TCP_NODELAY shell client with flow control
├── vision/
│   ├── PoseSnapshot.kt           # Normalized pose landmarks & telemetry models
│   ├── PoseMotionDetector.kt     # Velocity-first, scale-invariant intent classifier
│   └── CameraPoseAnalyzer.kt     # Zero-copy CameraX -> ML Kit STREAM_MODE analyzer
├── data/
│   ├── GameProfile.kt            # Multi-game presets & Android KeyEvent table
│   └── SettingsRepository.kt     # DataStore Preferences persistence
└── ui/
    ├── theme/Theme.kt            # High-contrast dark arcade Material 3 theme
    ├── components/PoseOverlay.kt # Live skeleton, baseline & 3-lane overlay
    └── screens/
        ├── PlayScreen.kt         # Camera feed, HUD, flash badges, switch cam
        ├── ConnectScreen.kt      # TV IP/port, approval prompt, D-Pad test, key security
        ├── GamesScreen.kt        # Profiles, key mapping, sensitivity & mode tuning
        └── SetupGuideScreen.kt   # Interactive 6-step Android TV setup guide
```

## How to Build & Install

### Option A — GitHub Actions (No Local Install)
1. Push the `PosePadTV` folder to a GitHub repository (branch `main` or `master`).
2. Open the **Actions** tab → **Build Debug APK** (runs automatically on push, or trigger manually via **Run workflow**).
3. Download **`PosePadTV-debug-apk`**, unzip it, and install `app-debug.apk` on your Android phone.

### Option B — Android Studio
1. Open the `PosePadTV` folder in **Android Studio** (Meerkat / Narwhal / newer with JDK 17 and Android SDK 35).
2. Let Gradle sync (note: if your Android Studio generates a `gradle-wrapper.jar` prompt, run `gradle wrapper` or sync via Android Studio).
3. Connect your Android phone with USB Debugging enabled and click **Run** (or build via `./gradlew assembleDebug` / `gradlew.bat assembleDebug`).
4. On your phone, open the **Guide** tab in PosePad TV to enable ADB over Wi-Fi on your Android TV.

## Running Unit Tests

```bash
./gradlew testDebugUnitTest
```

### Testing The App
in AdbCLient.kt the app rejects Android 11+ TLS Wireless debugging ports. So just turning on wireless debugging on target TV and giving port may not work.
Enable Classic TCP port 5555 on TV 
1. enable develoeper option on TV
2. Eable Usb Debugging 
3. connect to TV using a PC via USB and once RUN. below command it stays until the TV reboots
   ```bash
.adb tcpip 5555
```
