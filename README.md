# GenshinVision

An Android companion prototype for Genshin Impact. It performs local screen observation with Android MediaProjection, OCR with Google ML Kit, and stores lightweight feedback memory on-device.

## Features in this version
- User-consented screen capture using Android's MediaProjection prompt.
- Foreground notification while screen observation is active.
- On-device OCR at a throttled interval; no screenshots are uploaded.
- Local observation history and helpful/not-helpful feedback counters.
- Android quick actions that open system Wi-Fi and notification settings.
- No root required.

## Safety and scope
GenshinVision is read-only with respect to other apps. It does not inject taps, gestures, key presses, or automate gameplay. Android quick actions only open system settings screens; the user performs the actual settings changes. It does not use an AccessibilityService.

## Learning
The current local memory records observation categories and user feedback. This is adaptive bookkeeping, not model-weight training. The OCR/context engine is a baseline keyword ruleset; a trained on-device vision model is future work.

## Requirements
- Android Studio with Android Gradle Plugin 8.7.3 support
- JDK 17
- Android SDK Platform 35
- Android 6.0+ (API 23+); Android 14+ requires the platform's MediaProjection foreground-service permission flow

## Build
1. Open this repository in Android Studio.
2. Wait for Gradle Sync.
3. Connect an Android device.
4. Press **Run**.
5. Tap **Bắt đầu quan sát màn hình** and approve Android's screen-sharing prompt.
6. Tap **Dừng quan sát** to stop.

Build APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
The debug APK is usually at `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy
Screen content is processed locally by ML Kit. Observation text and feedback counters are stored in app-private SharedPreferences. Stop capture at any time from the app or Android's screen-sharing controls.

## Roadmap
- Replace keyword rules with a compact on-device vision-language model.
- Add structured objective tracking and user-correctable memory.
- Add optional overlay summaries with explicit user permission.

## Disclaimer
GenshinVision is an independent fan-made companion and is not affiliated with HoYoverse.
