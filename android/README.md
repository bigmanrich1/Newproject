# Uvi Mobile

This directory contains an early, standalone native Android port alongside the
desktop source in [`github.com/uviapp/uvi`](https://github.com/uviapp/uvi).

The app currently supports profile-specific text conversations, OpenAI-compatible
chat-completions providers, API-key storage encrypted with Android Keystore,
Android speech recognition for dictation, and optional system text-to-speech.
Configure the HTTPS provider URL, model, and key in the app's Settings. The key
is sent directly from the device to the configured provider.

This is not desktop feature parity. VRM avatars, local AI models, MCP and
built-in tools, desktop connectors, and profile personality/memory documents
are not implemented on Android. Speech recognition and speech output depend on
services installed on the device.

## Build

Run the **Android APK Builder** workflow with `project_dir=android` and
`gradle_task=assembleDebug`, or build locally from the repository root:

```sh
bash scripts/build-apk.sh android
```

The project uses JDK 17, Android Gradle Plugin 8.13.2, Gradle 8.13, and Android
compile SDK 35. The Android app is a separate implementation and does not
package or reuse the Electron runtime.
