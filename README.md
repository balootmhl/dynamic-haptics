# DynamicHaptics (No-Root Android App)

DynamicHaptics is a pure no-root Kotlin + Jetpack Compose (Material 3) Android app tailored for devices with ERM vibration motors (such as the Redmi Note 7 Pro on PixelOS) to deliver crisper, softer, and iPhone-inspired dynamic haptic waveforms.

## Features

1. **ERM Motor Diagnostics & Crisp Shaper (`HapticEngine`, `WaveformShaper`)**
   - Inspects `VibratorManager` / `Vibrator` capabilities (`hasAmplitudeControl`, resonant frequency, Q-factor, HAL primitives).
   - Compensates for harsh/sluggish ERM spin-up & spin-down using global intensity scaling, pulse duration capping, overdrive spin-up kicks, and deceleration tail tapering (with micro-duty fallback if amplitude control is absent).

2. **Waveform Studio & Motor Tuner**
   - Live visual waveform preview, per-step duration & amplitude editor, curve presets (*Swell Curve*, *Crisp Trim*), and custom pattern persistence via Jetpack DataStore.

3. **Guided Notifications & Incoming Calls**
   - `HapticNotificationListener` (`NotificationListenerService`) with per-app custom pattern rules, anti-flood cooldowns, Silent/DND/Screen-Off awareness, and quick links to mute default per-app notification channel vibrations.
   - `CallHapticMonitor` (`TelephonyCallback` / `PhoneStateListener`) for rhythmic looping call haptics.

4. **UI Touch & Scroll Haptics**
   - `HapticAccessibilityService` for throttled iOS-picker-style scroll ticks, tap clicks, long presses, and app-switch feedback with app exclusions.

5. **Audio & Beat Reactive Haptics**
   - `AudioReactiveService` supporting `AudioPlaybackCapture` (`MediaProjection`) and `Microphone` fallback with real-time low-pass bass energy + beat onset detection.

## Building an APK

### Option A: GitHub Actions (Automatic)
Push this directory to a GitHub repository on `main`/`master` (or trigger **Build DynamicHaptics APK** manually via `workflow_dispatch`), then download `DynamicHaptics-debug-apk` or `DynamicHaptics-release-apk` from the **Actions** tab.

### Option B: Android Studio
1. Open `/Users/evolxappleichi/MHL/Personal/DynamicHaptics` in Android Studio.
2. Let Android Studio sync Gradle and download SDK Platform 35.
3. Connect your Redmi Note 7 Pro with USB Debugging enabled (`adb devices`) and click **Run** or **Build > Build APK(s)**.
# dynamic-haptics
