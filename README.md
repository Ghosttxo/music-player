# Offline MP3 Player (Android) — v3.0

100% offline Kotlin + Jetpack Compose MP3 player inspired by Apple Music & BitChord's liquid glass design.

## What's New in v3.0
- **Fixed Lyrics Loading (`.lrc` + Embedded ID3):** Now checks (1) direct `.lrc` files (case-insensitive), (2) `MediaStore.Files` for `.lrc` files on Android 11+, (3) user-granted **Lyrics/Music Folder** via Storage Access Framework for Scoped Storage, and (4) **embedded ID3v2 USLT lyrics** inside MP3s. Supports synced `[mm:ss.xx]` timestamps and plain unsynced lyrics.
- **Include / Exclude Folders Manager:** Go to **Settings → Manage folders** to choose Include-only or Exclude mode and toggle individual folders (e.g., hide WhatsApp Audio, Recordings, Ringtones).
- **Smooth Swipe-Down Animation:** Replaced raw offset reset with a spring/velocity `Animatable` so swiping down on Now Playing never glitches or jumps back.
- **New App Icon:** The minimalist 3-wave logo mark is now set as the adaptive launcher icon (`ic_launcher` + `ic_launcher_round` + monochrome).

## Build APK with GitHub Actions
1. Push the contents of this ZIP to the root of your GitHub repository.
2. Open the **Actions** tab and wait for **Build Debug APK** to succeed.
3. Download **offline-mp3-debug-apk**, unzip it, and install `app-debug.apk`.
