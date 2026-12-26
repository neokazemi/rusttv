# RustTV Trial

This branch extends the upstream v0.4.0 Android release. The Rust/Slint UI, app row, settings, remote and app management remain in place. The two new tiles use the Android bridge and RustTV's existing app ordering and hiding.

## Try it on Android TV 8 or newer

Open **RustTV Trial** from Apps. Home should return to your usual launcher. No launcher takeover, package disabling, accessibility, update installation or ADB permission grant is needed. Leave those options alone. Uninstall RustTV Trial from Android Settings → Apps to remove the trial and its preferences.

- On Xiaomi MiTV-MZTU0, **HDMI** offers ports 1–3 (MediaTek HW2–HW4). **AirPlay** opens the built-in MediaTek receiver. Both need Xiaomi Live TV installed and enabled. They use the channel MIME type and target Xiaomi Live TV explicitly to avoid a browser handling the input URI.
- Other models use Android HDMI input discovery and an AirPlay receiver app picker. The picker also appears if Xiaomi Live TV cannot launch AirPlay. RustTV does not receive or decode streams itself.
- This trial omits Xiaomi TV+, TV Manager, Miracast, Netflix, PatchWall, Play Games, Play Store, iQIYI, Live TV and BrowseHere from the app list. This is a trial-only filter in SourceTiles.kt. Installing the APK never disables or uninstalls packages.
- Try another app, check Back and Home, and reopen the trial. Verify the stock Home screen still appears after standby.

This package has its own ID and history provider. Stock RustTV CLI commands and official updates target a different package and signature. Use a locally signed trial build for upgrades. The upstream network/update checks and optional permission declarations remain. Do not grant special access for this test.

## Build the standalone trial

Use **android/trial.sh** for this artifact. The normal Android build still produces the upstream-style Home-capable variant with the added tiles.

Requires JDK 17, Kotlin compiler 2.0.21 (standalone distribution), Android build-tools 35.0.0 on PATH, platform 35, Python 3, curl, shasum, zip and unzip. Set ANDROID_JAR to the absolute path to android.jar, TRIAL_KEY to an absolute private .p12 path outside the checkout and TRIAL_PASSWORD to the signing password. The script generates a key if absent. Keep it private for future updates.

Run `TRIAL_ABI=armeabi-v7a bash android/trial.sh` for the 32-bit MiTV-MZTU0 or `bash android/trial.sh` for the universal APK. Output is `android/build/trial/RustTV-Trial.apk`. The script checks the pinned hashes and APK signatures of the [official v0.4.0 releases](https://github.com/damienmiheev/rusttv/releases/tag/v0.4.0), uses their unchanged native Rust libraries and notices, and compiles the Kotlin sources and resources here. Set TRIAL_APKS to an absolute directory of the three original APKs to build offline. The script verifies the final signature, alignment and manifest. Device behavior still needs a hardware test.
