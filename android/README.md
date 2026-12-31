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

The Android home screen reuses Uvi's Three.js/VRM avatar engine in a local,
network-isolated WebView, with the original default model bundled for offline
startup (the source model is about 30 MB). It also has an on-screen subtitle,
text chat, speech dictation, and spoken AI replies. Profiles have separate
conversation sessions and configurable character names, personality
instructions, and memory. Replies stream into the subtitle as they arrive.
Configure an OpenAI-compatible HTTPS chat-completions provider in Settings.
The API key is encrypted with Android Keystore and sent directly to that provider.

The Android UI and platform services remain native; the avatar renderer is
shared web code from the desktop project. The full voice pipeline (wake word,
continuous VAD, interruption and the original STT/TTS providers), local AI
models, MCP and built-in tools, desktop connectors and the full memory/runtime
are not yet integrated. Android speech recognition and synthesis still use
services installed on the device.

The included Uvi character design and 3D model are credited to Kin and remain
under [CC BY-NC 4.0](../resources/avatars/LICENSE.txt).

## Build

Install the repository's Node dependencies once with `npm ci --ignore-scripts`.
The Android Gradle build then bundles the shared avatar renderer automatically.
Run the **Android APK Builder** workflow with `project_dir=android` and
`gradle_task=assembleDebug`, or build locally from the repository root:

```sh
bash scripts/build-apk.sh android
```

The project uses JDK 17, Android Gradle Plugin 8.13.2, Gradle 8.13, and Android
compile SDK 35. The Android app is a separate implementation and does not
package or reuse the Electron runtime.
