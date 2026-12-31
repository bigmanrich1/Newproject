# Uvi Mobile

This directory contains an early, standalone native Android port alongside the
desktop source in [`github.com/uviapp/uvi`](https://github.com/uviapp/uvi).

<a href="https://github.com/bigmanrich1/Newproject/releases/latest/download/Newproject-Android.zip"><img src="https://img.shields.io/badge/Android-Install%20Uvi%20Mobile-7157D9?style=for-the-badge&logo=android&logoColor=white" alt="Install Uvi Mobile for Android"></a>

## Install

Download and unzip the complete **Newproject-Android.zip** bundle on your
device. Open `android/install.html` and tap **Install Uvi Mobile**, or tap
`android/app-debug.apk` directly. Android opens the package installer; confirm
**Install** there to install the app.

After opening the app, tap **Settings**, enter your provider's HTTPS URL, model,
and API key, then save. The key is encrypted on the device and sent to the
configured provider for chat requests.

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
