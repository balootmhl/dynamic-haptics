# DynamicPulse (No-Root PixelOS Companion Suite)

**DynamicPulse** (`com.dynamicpulse.app`) is a pure no-root Native Android (Kotlin + Jetpack Compose + Material You) companion suite tailored for devices like the Redmi Note 7 Pro (`violet`) on PixelOS.

## Modules

1. **ERM Motor Tuner & Waveform Studio**
   - Diagnostics for `VibratorManager` / `Vibrator`, ERM Crisp Pulse Shaping (Overdrive Kick, Max Pulse Cap, Tail Taper, Duty Fallback), and live custom waveform editor.

2. **Alerts, Calls & VIP Contacts**
   - `NotificationListenerService` + `CallHapticMonitor` with per-app custom patterns, in-memory VIP sender keyword rules, anti-flood cooldowns, and Quick Settings Tiles (`Touch Haptics`, `Audio Beat`, `Dynamic Pill`).

3. **UI Touch & Scroll Engine**
   - `AccessibilityService` delivering throttled iOS-picker-style scroll ticks, tap clicks, long presses, and app exclusions.

4. **Audio & Beat Reactive**
   - `AudioPlaybackCapture` (`MediaProjection`) and `Microphone` fallback with real-time low-pass bass energy and beat onset detection.

5. **Smart Gestures & Charge Guardian**
   - MagSafe-style plug-in haptic & unlock tick, live battery wattage/current/temp telemetry, 80%/85% Charge Limit Alarm, pocket-safe **Moto Chop-Chop Flashlight**, and **Flip-to-Shush DND**.

6. **Pixel-Style Dynamic Pill (Waterdrop Notch Hub)**
   - Floating Compose `WindowManager` overlay anchored around the waterdrop notch for Now Playing `MediaSession` controls, MagSafe charging bursts, notification glances, and auto-hide in fullscreen landscape.

## Building via GitHub Actions

Push to `develop` or `main` and download `DynamicPulse-debug-apk` or `DynamicPulse-release-apk` from the **Actions** tab.
