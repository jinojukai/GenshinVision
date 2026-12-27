# GenshinVision

Android companion prototype. Screen observation uses Android MediaProjection, OCR uses Google ML Kit, and lightweight feedback memory stays on-device.

## Features
- User-consented MediaProjection screen capture and foreground notification.
- On-device OCR and local observation memory.
- Shortcuts to Android Accessibility, overlay-permission, Wi-Fi, and app-notification settings.
- Minimal optional AccessibilityService declaration.

## Accessibility scope
The AccessibilityService is deliberately read-only. It receives window-state-change events only while Android Settings (com.android.settings) or GenshinVision is foregrounded. It cannot retrieve window content, inspect text, click, type, perform gestures, or control other apps. Accessibility is a powerful permission; enable it only if you understand this limited behavior. Disable it any time in Settings > Accessibility > Installed apps/services.

The overlay-permission shortcut only opens Android's permission screen. This version does not draw an overlay and does not need that permission. No Accessibility automation is used in Genshin Impact.

## Samsung setup
1. Install and open GenshinVision.
2. Tap "Mở cài đặt Trợ năng".
3. In Samsung One UI, open Installed apps (or Installed services) under Accessibility.
4. Select "GenshinVision · Hỗ trợ cài đặt" and review its description before enabling.
5. Disable it later from Settings > Accessibility > Installed apps > GenshinVision.
6. Do not grant overlay access unless a future version actually adds a floating overlay.

Menu names vary by One UI version and language.

## Learning and privacy
Local memory records observation categories and helpful/not-helpful feedback. This is bookkeeping, not model-weight training. OCR runs on-device; screenshots are not uploaded.

## Build
Use Android Studio, JDK 17, and Android SDK 35. Open the project, sync Gradle, connect a device, and press Run.

Independent fan-made companion; not affiliated with HoYoverse.
