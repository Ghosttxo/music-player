# Offline MP3 Player (Android)

Native Kotlin + Jetpack Compose offline MP3 player with an Apple Music-inspired interface and background playback via Media3 (ExoPlayer).

## Build APK with GitHub Actions
1. Push the **contents** of this folder to the root of a GitHub repository (`settings.gradle.kts`, `app/`, and `.github/` should sit at the repo root).
2. Open the **Actions** tab in GitHub.
3. Click the **Build Debug APK** workflow run (it starts automatically on push to `main`/`master`, or you can click **Run workflow** manually).
4. Once finished, download **offline-mp3-debug-apk** from the Artifacts section, unzip it, and install `app-debug.apk` on your Android phone.
