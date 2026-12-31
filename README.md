<div align="center">
  <img src="docs/images/icon.svg" width="112" height="112" alt="Zepp Stay Paired icon">
  <h1>Zepp Stay Paired</h1>
  <p>Stops Zepp from forgetting your watch when Zepp Life (formerly Mi Fit) signs in to the same account. A module for Vector and LSPosed.</p>
  <p>
    <a href="https://github.com/NightMean/Zepp-Stay-Paired/releases/latest"><img src="https://img.shields.io/github/v/release/NightMean/Zepp-Stay-Paired?style=flat" alt="GitHub Release"></a>
    <a href="https://github.com/NightMean/Zepp-Stay-Paired/releases"><img src="https://img.shields.io/github/downloads/NightMean/Zepp-Stay-Paired/total?style=flat" alt="Downloads"></a>
    <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 10+">
    <img src="https://img.shields.io/badge/Vector%20%7C%20LSPosed-API%2093%2B-blue?style=flat" alt="Vector or LSPosed, API 93+">
    <a href="LICENSE"><img src="https://img.shields.io/github/license/NightMean/Zepp-Stay-Paired?style=flat" alt="License"></a>
  </p>
  <p>
    <a href="https://github.com/NightMean/Zepp-Stay-Paired/releases/latest"><b>Download</b></a> ·
    <a href="#install">Install</a> ·
    <a href="#after-a-zepp-update">After a Zepp update</a> ·
    <a href="#build-from-source">Build from source</a>
  </p>
</div>

## What It Does

Zepp and Zepp Life (formerly Mi Fit) sign each other out when they use the same account. If this happens while Zepp is in the background, Zepp deletes its paired watch and does not reconnect until you open it.

This module blocks that deletion, so the watch stays connected. It changes nothing when Zepp is on the screen or when you sign out yourself.

It also fixes a rare fault when Zepp starts. Sometimes Zepp reads your account before its data is ready, takes you as signed out, and does not look for the watch until its next start. The module makes Zepp read the account again. This happens only at startup and does not use extra battery.

The two apps still sign each other out. After you use Zepp Life, Zepp may not sync to the cloud until you open it. Zepp then signs in again by itself.

## Requirements

- Rooted phone with Android 10 or newer and a 64-bit ARM processor
- [Vector](https://github.com/JingMatrix/Vector) or [LSPosed](https://github.com/LSPosed/LSPosed) (API 93+)
- Zepp (`com.huami.watch.hmwatchmanager`)

> [!NOTE]
> Tested only with Zepp 10.11.4, Zepp Life 6.17.1 and Vector 2.2, on a Nothing Phone (2a) with Android 16 and an Amazfit Balance 2. Other versions may not work.

## Install

1. Download the APK from the [latest release](https://github.com/NightMean/Zepp-Stay-Paired/releases/latest) and install it.
2. In Vector or LSPosed, turn on **Zepp Stay Paired** and select **Zepp** in its scope.
3. Force stop Zepp, then open it. You do not need to restart the phone. If the watch was missing, it comes back now.

## After a Zepp Update

Zepp renames its code in each version, so the module searches for the right methods when Zepp starts. Look for `ZeppStayPaired` in the module log of Vector or LSPosed:

- `Active`: this part of the module works. `Conflict protection` and `Startup repair` each have their own line.
- `Not active`: this part does not match this Zepp version and changes nothing.
- `kept the paired devices`: the module blocked a deletion.
- `Zepp reads it again`: the module repaired a start.

## Build From Source

You need JDK 17 and Android SDK Platform 36.

1. Set your Android SDK path in `local.properties`:
   ```properties
   sdk.dir=YOUR_ANDROID_SDK_PATH
   ```
2. Build the APK (on Windows, use `gradlew.bat`):
   ```bash
   ./gradlew assembleDebug
   ```
3. Install it on the phone:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

Android does not install your own build over a downloaded release, because the signatures differ. Uninstall the other one first. To sign your own release build, see [`keystore.properties.example`](keystore.properties.example).

## Support this project

<p align="center"><sub><sub>
  <a href="https://github.com/sponsors/NightMean"><img src="https://raw.githubusercontent.com/NightMean/NightMean/main/assets/sponsors/sponsor-github.png" width="184" height="37" alt="Sponsor NightMean on GitHub"></a>
  <a href="https://www.buymeacoffee.com/nightmean"><img src="https://raw.githubusercontent.com/NightMean/NightMean/main/assets/sponsors/sponsor-buy-me-a-coffee.png" width="132" height="37" alt="Buy me a coffee"></a>
  <a href="https://ko-fi.com/nightmean"><img src="https://raw.githubusercontent.com/NightMean/NightMean/main/assets/sponsors/sponsor-ko-fi.png" width="184" height="37" alt="Support me on Ko-fi"></a>
</sub></sub></p>

## Credits

This project is not affiliated with Zepp Health or Xiaomi.

- [LuckyPray/DexKit](https://github.com/LuckyPray/DexKit): finds the renamed methods in Zepp. Its 2.3.1 package, included in the APK, lists LGPL-3.0 and Apache-2.0.

## License

[MIT](LICENSE)
