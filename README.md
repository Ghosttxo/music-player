# ORIGIN

<p align="center">
  <img src="app/src/main/res/drawable-xxxhdpi/ic_launcher_art.png" width="112" alt="ORIGIN app icon" />
</p>

<h3 align="center">Your music. Your phone. No signal required.</h3>

<p align="center">
  A clean, fully offline MP3 player for Android, built with Kotlin and Jetpack Compose.
</p>

<p align="center">
  <strong>Offline-first</strong> · <strong>No streaming account</strong> · <strong>Your local music library</strong>
</p>

---

## About

ORIGIN is a local music player designed to make your own music collection feel at home. Browse your tracks, artists, albums and folders, build playlists, follow synced lyrics and keep listening without relying on an internet connection.

The app is built around a focused listening experience: artwork-led screens, a simple library, useful playback controls and settings that stay out of your way.

## Features

### Your music library
- Scan and browse music stored on your device.
- Explore songs, artists, albums and folders.
- Search your local library and revisit recent searches.
- Sort tracks by date added, title, artist or duration.
- Include or exclude specific music folders from the library.

### Playback
- Play your local MP3 collection with a queue.
- Shuffle and repeat controls.
- Adjustable playback speed from **0.5× to 2×**.
- Optional crossfade with a **1–10 second** duration.
- Gapless playback option.
- Sleep timer.
- Auto-continue the queue.
- Resume playback when a wired or Bluetooth headset connects.
- Shortcut to your device's system equalizer.

### Playlists and favorites
- Create playlists for any mood or moment.
- Rename playlists and choose custom cover art.
- Add tracks, remove tracks or delete a playlist.
- Save favorite tracks for quick access.

### Now Playing and lyrics
- Album artwork with colors drawn from the current track.
- View and manage the playback queue.
- Read synced .lrc lyrics, with support for embedded MP3 lyrics.
- Choose a lyrics folder when your files are stored separately.
- Optional lyrics preview beneath the track information.

### Personal controls
- Keep the screen awake while viewing the player.
- Choose your preferred library sort order.
- Manage notification permission for playback controls.
- Track listening activity and play counts.

## App preview

<p align="center">
  <video src="https://github.com/user-attachments/assets/63ba0a2e-8e4b-4d9f-809e-ef848ec9f4d2" controls width="100%"></video>
</p>

[Watch the ORIGIN promo video](https://github.com/user-attachments/assets/63ba0a2e-8e4b-4d9f-809e-ef848ec9f4d2)

## Tech

- **Platform:** Android
- **Language:** Kotlin
- **UI:** Jetpack Compose
- **Playback:** AndroidX Media3
- **Design:** Dark, artwork-focused interface

## Build

This repository includes a GitHub Actions workflow for building the signed release APK.

1. Open the repository's **Actions** tab.
2. Select **Build Release APK**.
3. Run the workflow on the main branch.
4. When it finishes, open the run and download the **origin-release-apk** artifact.

The workflow expects the repository's signing secrets to be configured: **KEYSTORE_BASE64** and **KEYSTORE_PASSWORD**.

## Install

Download the release APK artifact from a successful GitHub Actions run, extract it if needed, then install the APK on your Android device. Android may ask you to allow installation from the app you used to open the file.

## Project status

ORIGIN is an independent Android music player project. The app plays music stored locally on your device; it is not a music streaming service.

---

<p align="center">
  Made for the music already on your phone.
</p>
