# GenshinVision

Android companion prototype. Screen observation uses Android MediaProjection, OCR uses Google ML Kit, and lightweight feedback memory stays on-device.

## Features
- User-consented MediaProjection screen capture and foreground notification.
- On-device OCR and local observation memory.
- Optional connection to a Flask Local AI Engine running in Termux on the same phone.
- OCR text (not screenshots) is sent to Termux at 127.0.0.1:8765.
- Shortcuts to Android Accessibility, overlay-permission, Wi-Fi, and app-notification settings.

## Termux Local AI connection
1. In Termux, activate the project environment and run `python engine.py`.
2. Keep the Flask server running on `127.0.0.1:8765`.
3. Open GenshinVision and tap **Kiểm tra kết nối Termux AI**.
4. A successful health response confirms the local connection.
5. Still-image OCR and screen-observer OCR text are sent to the local `/observe` endpoint. Screen OCR submissions are throttled and deduplicated.

The Android app permits cleartext traffic only to 127.0.0.1. It does not expose Flask to the LAN or internet. The Flask development server is for local testing only.

## Accessibility scope
The AccessibilityService is deliberately read-only. It receives window-state-change events only while Android Settings (com.android.settings) or GenshinVision is foregrounded. It cannot retrieve window content, inspect text, click, type, perform gestures, or control other apps. Accessibility is a powerful permission; enable it only if you understand this limited behavior.

No Accessibility automation is used in Genshin Impact. The overlay-permission shortcut only opens Android's permission screen; this version does not draw an overlay.

## Learning and privacy
Local memory records observation categories and helpful/not-helpful feedback. This is bookkeeping, not model-weight training. OCR runs on-device; only recognized text is sent to the local Termux process. Screenshots are not uploaded.

## Build
Use Android Studio, JDK 17, and Android SDK 35. Open the project, sync Gradle, and run the `assembleDebug` Gradle task. The debug APK is written under `app/build/outputs/apk/debug/`.

Independent fan-made companion; not affiliated with HoYoverse.
