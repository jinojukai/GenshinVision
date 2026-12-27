# GenshinVision

Android companion prototype. Screen observation uses Android MediaProjection, OCR uses Google ML Kit, and lightweight feedback memory stays on-device.

## Features
- User-consented MediaProjection screen capture and foreground notification.
- On-device OCR and local observation memory.
- Optional connection to a Flask Local AI Engine running in Termux on the same phone.
- OCR text (not screenshots) is sent to Termux at 127.0.0.1:8765.
- Shortcuts to Android Accessibility, overlay-permission, Wi-Fi, and app-notification settings.

## Termux Local AI connection

The repository includes `engine.py`. In Termux, from the directory containing that file:

```sh
pkg update
pkg install python
python -m pip install --upgrade pip
python -m pip install Flask
python engine.py
``

The engine creates `memory.db` beside `engine.py` automatically. Keep the Termux session running, then open GenshinVision and tap **Kiểm tra kết nối Termux AI**.

API endpoints:
- `GET /health` — checks that the local service and database are ready.
- `POST /observe` — saves an OCR category and recognized text.
- `POST /feedback` — saves helpful/not-helpful feedback for an observation ID.
- `GET /memory` — returns the latest 20 observations and aggregate feedback counts.

Example local checks from another Termux session:

```sh
curl http://127.0.0.1:8765/health
curl -X POST http://127.0.0.1:8765/observe \
  -H 'Content-Type: application/json' \
  -d '{"category":"test","content":"Local engine test"}'
curl http://127.0.0.1:8765/memory
```

The Android app permits cleartext traffic only to 127.0.0.1. The engine binds to loopback and is not exposed to the LAN or internet. The Flask development server is intended for local testing only.

## Accessibility scope
The AccessibilityService is deliberately read-only. It receives window-state-change events only while Android Settings (com.android.settings) or GenshinVision is foregrounded. It cannot retrieve window content, inspect text, click, type, perform gestures, or control other apps. Accessibility is a powerful permission; enable it only if you understand this limited behavior.

No Accessibility automation is used in Genshin Impact. The overlay-permission shortcut only opens Android's permission screen; this version does not draw an overlay.

## Learning and privacy
Local memory records observation categories and helpful/not-helpful feedback. This is bookkeeping, not model-weight training. OCR runs on-device; only recognized text is sent to the local Termux process. Screenshots are not uploaded. The SQLite database contains recognized text, so protect the phone and delete `memory.db` if you want to clear the local history.

## Download APK

- Latest APK: https://github.com/jinojukai/GenshinVision/releases/latest/download/app-debug.apk
- All builds: https://github.com/jinojukai/GenshinVision/releases
- Vietnamese download page source: [docs/index.html](docs/index.html)

GitHub Actions now publishes the debug APK as a GitHub Release after a successful build. To publish the static download page with GitHub Pages, open **Settings → Pages**, choose **Deploy from a branch**, select **main** and **/docs**, then save. The page will be available at https://jinojukai.github.io/GenshinVision/ after Pages is enabled.

These are debug/testing builds, not stable production releases. Do not disable Android security protections to install them.

## Build
Use Android Studio, JDK 17, and Android SDK 35. Open the project, sync Gradle, and run the `assembleDebug` Gradle task. The debug APK is written under `app/build/outputs/apk/debug/`.

Independent fan-made companion; not affiliated with HoYoverse.
