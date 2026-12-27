# GenshinVision

An Android companion prototype for Genshin Impact. It analyzes screenshots selected by the user on-device with ML Kit OCR and provides lightweight gameplay-context hints.

## Current features
- Select a screenshot from the Android photo picker.
- Recognize visible text locally with Google ML Kit.
- Detect a few common UI terms and show contextual reminders.
- No root required.
- No game input automation, process modification, memory access, or anti-cheat bypass.

> MVP note: this version uses OCR plus keyword rules. Continuous video understanding and a vision-language model are not implemented yet.

## Requirements
- Android Studio with Android Gradle Plugin 8.7.3 support
- JDK 17
- Android SDK Platform 35
- Android 6.0+ (API 23+)

## Build
1. Open this repository in Android Studio.
2. Wait for Gradle Sync.
3. Connect an Android device or start an emulator.
4. Press **Run**.

To build a debug APK, select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
The APK is usually at `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy
The selected image is processed locally by ML Kit. This prototype does not upload screenshots to a server.

## Roadmap
- Improve OCR context extraction and multilingual UI support.
- Add opt-in screen-capture analysis that only observes and explains gameplay.
- Add a local history of recognized objectives and user notes.
- Add accessibility-friendly summaries.

## Disclaimer
GenshinVision is an independent fan-made companion and is not affiliated with HoYoverse.
