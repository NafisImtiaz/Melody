# Melody

Melody is a local music player for Android built with Kotlin and Jetpack Compose.

## Features

- Home panorama navigation, library pivot views, track collections, queue management, and a mini player.
- Background playback through `MelodyPlaybackService` using AndroidX Media3.
- Custom DSP audio processing with biquad filters and an equalizer screen.
- USB DAC detection and playback support.
- Embedded lyrics extraction, LRC lyrics parsing, CUE sheet parsing, and M3U playlist serialization.
- Local media scanning stored in a Room database.

## Requirements

- Android 8.0 or higher (`minSdk 26`, `targetSdk 35`)
- `arm64-v8a` device architecture
- JDK 17 for building from source

## Building

Clone the repository and build the release APK with Gradle:

```sh
./gradlew assembleRelease
```

The output APK is written to `app/build/outputs/apk/release/`.

## Releases

Pushing a `v*` tag triggers the GitHub Actions workflow in `.github/workflows/release.yml`, which builds the release APK and publishes it to GitHub Releases.
