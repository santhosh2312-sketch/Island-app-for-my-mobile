# Dynamic Island (Android)

Apple-style dynamic island for Android, drawn as an overlay under the camera.

Shows:
- current song / video (any app that publishes a media session) while it plays; tap for controls
- incoming notifications as a card; tap to open the app

## Build
1. Android Studio -> Open -> select this folder. Let Gradle sync (first sync downloads a lot).
2. Phone: enable Developer options + USB debugging, plug in, press Run.

## First-run setup on the phone (Poco / Xiaomi)
1. Open the app, tap 1-5 in order and grant everything.
   - Notification access may be greyed out: App info -> top-right menu -> "Allow restricted settings".
   - In App info -> Other permissions: allow "Display pop-up windows while running in the background".
   - Recents screen: long-press the app card -> Lock.
2. Tap START ISLAND, then "Test notification card".
3. Use the slider to align the pill with your camera.

## Build without Android Studio (GitHub Actions)
Push this folder's CONTENTS to a GitHub repo (the .github folder must be at the repo root).
Actions tab -> "Build APK" -> latest run -> Artifacts -> DynamicIsland-debug-apk.
