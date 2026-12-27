<h1 align="center"><b>Melody</b></h1>
<h4 align="center">A Windows Phone–inspired local music player for Android.</h4>

<p align="center">
    <a href="https://github.com/NafisImtiaz/Melody/releases/latest">
        <img alt="Latest release" src="https://img.shields.io/github/v/release/NafisImtiaz/Melody?color=c00030&style=flat">
    </a>
    <a href="https://github.com/NafisImtiaz/Melody/releases">
        <img alt="Downloads" src="https://img.shields.io/github/downloads/NafisImtiaz/Melody/total?color=c00030&style=flat">
    </a>
    <img alt="Minimum SDK Version" src="https://img.shields.io/badge/API-26%2B-c00030?style=flat">
    <img alt="Platform" src="https://img.shields.io/badge/platform-Android-c00030?style=flat">
</p>

<p align="center">
    <a href="https://github.com/NafisImtiaz/Melody/releases/latest">
        <img alt="Get it on GitHub" src="https://img.shields.io/badge/Download-APK_from_GitHub_Releases-c00030?style=for-the-badge&logo=github">
    </a>
</p>

![Melody tour](docs/melody-tour.svg)

## About

Melody brings the Windows Phone Metro design language to Android: a panorama
home, library pivots, turnstile page transitions, and feathered lists —
typography first, chrome last. Underneath, it is a serious local player:
completely offline, no account, no tracking, with an audiophile audio path
that shows you exactly what happens to your music from file to output.

**Your library, the Metro way.**

## Screenshots

<p align="center">
    <img src="docs/screenshots/collections.svg" width="200" alt="Collections">
    <img src="docs/screenshots/recently-added.svg" width="200" alt="Recently added">
    <img src="docs/screenshots/tracks.svg" width="200" alt="Tracks">
    <img src="docs/screenshots/audio-inspection.svg" width="200" alt="Audio inspection">
</p>

## Features

**Design & motion**
- Panorama home and library pivot views, true to Windows Phone
- Turnstile navigation and feathered list entrances throughout
- Three live-tile home-screen widgets (classic small, classic wide, minimal strip) and app shortcuts
- Landscape layouts

**Library**
- Collections: recently played, most played, favorites, albums, artists,
  tracks, genres, playlists
- Fast local media scanning with a Room database
- M3U playlist import/export and CUE sheet support

**Playback**
- Background playback with notification and lock-screen controls
- Queue management and a persistent mini player
- Synced lyrics (embedded and LRC) with next/previous line navigation
- Sleep timer

**Audio**
- Custom DSP with biquad filters, a full equalizer, and a parametric EQ pane
- USB DAC detection with direct USB playback and bit-perfect output
- Native DSD support (DSF/DFF, DoP packing and PCM decimation)
- Audio inspection screen: source format, DSP path, resampling, and the
  negotiated output — verified, end to end

**Privacy & updates**
- Your library and playback are completely offline. No account, no ads,
  no tracking — your music never leaves your device.
- The only network use is the optional in-app update check against
  GitHub Releases.

## Download

Download the latest APK from the
[GitHub Releases](https://github.com/NafisImtiaz/Melody/releases/latest) page
and install it on your Android device. You may need to allow installs from
unknown sources in your device settings.

**Requirements:** Android 8.0 or higher (`minSdk 26`), `arm64-v8a` device.

## Permissions

- `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 12 and
  lower) — to scan and play your local audio files.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — to keep audio
  playing in the background.
- `POST_NOTIFICATIONS` — playback controls in the notification shade.
- `BLUETOOTH_CONNECT` — to handle Bluetooth audio devices.
- `WAKE_LOCK` — to prevent playback interruption when the screen is off.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — optional, so Android does not
  kill background playback.
- `INTERNET` and `REQUEST_INSTALL_PACKAGES` — only for the in-app update
  check and installing updates from GitHub Releases.

USB host support (`android.hardware.usb.host`) is declared as optional for
USB DAC playback.

## Building

Clone the repository and build with Gradle (JDK 17 required):

```sh
./gradlew assembleDebug
```

For a minified release APK:

```sh
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/`.

Built with Kotlin, Jetpack Compose, AndroidX Media3, Room, and Hilt.

## Project structure

- `app/src/main/java/com/melody/app/audio/` — playback service, DSP, USB DAC
- `app/src/main/java/com/melody/app/data/` — library, Room database, parsers
- `app/src/main/java/com/melody/app/di/` — Hilt dependency injection
- `app/src/main/java/com/melody/app/ui/` — Compose screens and Metro motion
- `app/src/main/java/com/melody/app/navigation/` — app routes
- `app/src/main/java/com/melody/app/widget/` — live-tile widgets

## License

Melody incorporates third-party open-source software; see
[NOTICE.md](NOTICE.md).
