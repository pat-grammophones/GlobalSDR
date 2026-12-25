# GlobalSDR

<img src="app/src/main/res/drawable/global_sdr_logo.png" alt="GlobalSDR logo" width="192">

GlobalSDR is an Android app for receiving internet SDR streams. It connects to OpenWebRX/WebSDR and Kiwi SDR servers, lets you browse receivers on a map and in a list, tune them, and play audio with a set of signal-processing controls.

> The current app UI is in Dutch.

## Features

- Receive internet SDR streams from OpenWebRX/WebSDR servers and Kiwi SDR servers.
- Browse receivers on a map and in a list; filter by band, protocol, and online status.
- Add a receiver by pasting a share link or URL; the app saves it and starts tuning it.
- Keep favorite receivers and per-receiver tuning settings.
- Browse a built-in frequency database and add custom frequencies (in Hz).
- Audio controls: volume, squelch, noise reduction, noise blanker, attenuation, and AGC.
- Background playback through a foreground media service with a notification.
- Share links that carry frequency, modulation, and squelch.

## Share links

Share links use the fragment format:

```
http://host:8073/#freq=95000000,mod=wfm,sql=-150
```

- `freq` — frequency in Hz. `95000000` is 95 MHz.
- `mod` — modulation: `am`, `lsb`, `usb`, `cw`, `fm`, `nfm`, or `wfm`.
- `sql` — optional squelch level.

Parameters can be separated with commas or `&`. Include `http://` or `https://`.

Example with ampersands:

```
https://example.org:8443/#freq=12345678&mod=usb&sql=0
```

The app treats a host/path containing `kiwi` as a Kiwi server and everything else as an OpenWebRX/WebSDR server.

## Requirements

- Android 8.0 (API 26) or newer.
- An internet connection.
- A reachable SDR server (WebSDR/OpenWebRX or Kiwi).
- Location permission for map features (the app requests fine and coarse location).

## Build from source

Requirements: Android SDK Platform 37, JDK 17, and the Android SDK/command-line tools. Open the project in Android Studio or use the Gradle wrapper.

Debug build and install:

```
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or run the app directly from Android Studio on a device/emulator.

Unit tests:

```
./gradlew test
```

Release build:

```
./gradlew :app:assembleRelease
```

Note: the current release configuration is signed with the debug key and builds for arm64-v8a only. Set up a proper signing keystore and additional ABIs before distributing the app.

## Using the app

1. Open GlobalSDR. The map/list shows available receivers.
2. Tap Add and paste a receiver URL/share link, or use a share link from your SDR software. The app adds the receiver and tunes it.
3. Tune with the frequency/mode controls. Open Frequencies to browse the database or add a custom frequency (Hz) and mode.
4. Adjust audio with volume, squelch, noise reduction, noise blanker, attenuation, and AGC. Playback continues in the background.
5. Favorite receivers to keep them handy.

## Project structure

```
app/src/main/java/com/globalsdr/
  ui/map/          map/list screen and ViewModel
  ui/receiver/     receiver screen, tuning controls, and ViewModel
  data/            receiver/frequency storage, protocol connections, and share links
  domain/          models and use cases
  audio/           audio pipeline and foreground service
```

## Status and notes

- Version 1.0.0; actively developed.
- The current UI strings are in Dutch.
- The digit-based frequency editor is not fully reliable; use the frequency database or a share link when you need an exact frequency.
- The app uses cleartext HTTP, which many local WebSDR servers require; only point it at servers you trust.

## License

All rights reserved. Copyright (c) 2026 paddy brock. See NOTICE. Redistribution or reproduction, in whole or in part, requires prior written permission.