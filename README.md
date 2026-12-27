# GenshinVision

Android companion prototype. Screen observation uses Android MediaProjection, OCR uses Google ML Kit, and lightweight feedback memory stays on-device.

## Features
- User-consented MediaProjection screen capture with Android's system consent prompt and foreground notification.
- On-device OCR and local observation memory.
- Optional connection to a Flask Local AI Engine running in Termux on the same phone.
- OCR text (not screenshots) is sent to Termux at 127.0.0.1:8765 when the user invokes the OCR/observation feature.
- Shortcuts to Android Wi-Fi and app-notification settings.

## Permissions and platform behavior
The current Android manifest declares only:
- `INTERNET` for the loopback Termux connection.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PROJECTION` for the user-started screen observation service.
- `POST_NOTIFICATIONS` for the foreground-service notification on Android 13 and newer.

The app does not declare an Accessibility service, overlay permission, contacts, SMS, location, camera, microphone, or broad storage permission. MediaProjection still requires the Android system consent prompt. The app does not automate taps, gestures, typing, or gameplay.

## Termux Local AI connection

The repository includes `engine.py`. In Termux, from the directory containing that file:

```sh
pkg update
pkg install python
python -m pip install --upgrade pip
python -m pip install Flask
python engine.py
```

The engine creates `memory.db` beside `engine.py` automatically. Keep the Termux session running, then open GenshinVision and tap **Kiểm tra kết nối Termux AI**.

API endpoints:
- `GET /health` — checks that the local service and database are ready.
- `POST /observe` — saves an OCR category and recognized text.
- `POST /feedback` — saves helpful/not-helpful feedback for an observation ID.
- `GET /memory` — returns the latest 20 observations and aggregate feedback counts.
- `POST /learn` — searches the Vietnamese Genshin Impact community wiki and stores up to three short, attributed extracts in the local knowledge database.
- `GET /knowledge?q=...` — searches locally saved online knowledge; omit `q` to list the latest 20 entries.
- `POST /think` — retrieves relevant saved knowledge and observations, weights experience using helpful/not-helpful feedback, and stores each reasoning session.
- `GET /brain` — reports local memory counts and recent reasoning sessions.

Online learning is user-triggered from **Học kiến thức Genshin online** in the Android app. It requires Internet access and a running Termux Engine. The engine uses the wiki's read-only MediaWiki API, identifies the community source and article URL, and stores the fetch time. It does not silently upload screenshots or continuously crawl the web.

Example local checks from another Termux session:

```sh
curl http://127.0.0.1:8765/health
curl -X POST http://127.0.0.1:8765/observe \
  -H 'Content-Type: application/json' \
  -d '{"category":"test","content":"Local engine test"}'
curl http://127.0.0.1:8765/memory
```

The Android app permits cleartext traffic only to 127.0.0.1. The engine binds to loopback and is not exposed to the LAN or internet. The Flask development server is intended for local testing only.

## Learning and privacy
Local memory records observation categories, helpful/not-helpful feedback, and short sourced knowledge extracts. The **Hỏi bộ não GenshinVision** feature runs a local retrieval-based reasoning baseline: it ranks matching saved extracts and observations, considers feedback, and records each question. This is not a trained neural model, does not independently verify game mechanics, and should be treated as a research aid rather than authoritative gameplay advice. Feedback and saved extracts are retrieval memory, not model-weight training or autonomous strategy discovery. OCR runs on-device; only recognized text is sent to the local Termux process when the feature is used. Screenshots are not uploaded. The SQLite database contains recognized text, so protect the phone and delete `memory.db` if you want to clear the local history. Android backup is disabled for this app.

## Download APK

- Latest debug APK: https://github.com/jinojukai/GenshinVision/releases/latest/download/app-debug.apk
- All builds: https://github.com/jinojukai/GenshinVision/releases
- Vietnamese download page source: [docs/index.html](docs/index.html)

GitHub Actions publishes a debug APK and its SHA-256 checksum after a successful build. To publish the static download page with GitHub Pages, open **Settings → Pages**, choose **Deploy from a branch**, select **main** and **/docs**, then save. The page will be available at https://jinojukai.github.io/GenshinVision/ after Pages is enabled.

These are debug/testing builds, not stable production releases. A successful build or checksum does not mean Google Play Protect has approved the app. Do not disable Android security protections to install it.

## Build
Use Android Studio, JDK 17, and Android SDK 35. Open the project, sync Gradle, and run the `assembleDebug` Gradle task. The debug APK is written under `app/build/outputs/apk/debug/`.

Independent fan-made companion; not affiliated with HoYoverse.
