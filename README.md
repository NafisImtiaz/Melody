# Melody

Melody is a local music player for Android built with Kotlin and Jetpack Compose.

## Features

- Home panorama navigation, library pivot views, track collections, queue management, and a mini player.
- Background playback through `MelodyPlaybackService` using AndroidX Media3.
- Custom DSP audio processing with biquad filters and an equalizer screen.
- USB DAC detection and playback support.
- Embedded lyrics extraction, LRC lyrics parsing, CUE sheet parsing, and M3U playlist serialization.
- Local media scanning stored in a Room database.

## Installation

Download the latest APK from the GitHub Releases page and install it on an Android device. You may need to allow installs from unknown sources in your device settings.

## Requirements

- Android 8.0 or higher (`minSdk 26`, `targetSdk 35`)
- `arm64-v8a` device architecture
- JDK 17 for building from source

## Permissions

Melody requests the following permissions in `AndroidManifest.xml`:

- `READ_MEDIA_AUDIO` on Android 13 and higher, or `READ_EXTERNAL_STORAGE` on Android 12 and lower, to scan local audio files.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` to keep audio playing in the background.
- `POST_NOTIFICATIONS` to show playback controls in the notification shade.
- `BLUETOOTH_CONNECT` to handle Bluetooth audio devices.
- `WAKE_LOCK` to prevent playback interruption when the screen is off.

USB host support (`android.hardware.usb.host`) is declared as optional for USB DAC playback.

## Project structure

- `app/src/main/java/com/melody/app/audio/` contains `MelodyPlaybackService`, `AudiophileDspProcessor`, `BiquadFilter`, `PlaybackSettings`, and `UsbDacManager`.
- `app/src/main/java/com/melody/app/data/` contains `LibraryRepository`, Room database entities and DAO, `MediaScanner`, and parsers for CUE, LRC, M3U, and embedded lyrics.
- `app/src/main/java/com/melody/app/di/` contains Hilt dependency injection modules.
- `app/src/main/java/com/melody/app/ui/` contains Compose screens, Metro UI components, animations, theme, and `MelodyViewModel`.

## Building

Clone the repository and build with Gradle:

```sh
./gradlew assembleDebug
```

To build a minified release APK:

```sh
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/`.

## Testing

Run the unit test suite with:

```sh
./gradlew testDebugUnitTest
```

## Releases

Pushing a `v*` tag triggers the GitHub Actions workflow in `.github/workflows/release.yml`, which builds the release APK and publishes it to GitHub Releases.
