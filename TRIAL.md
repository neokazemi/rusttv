# RustTV Trial

The standalone trial opens a fixed four-column grid with up to three rows. The Android grid changes the focus outline without scrolling or animating the whole screen. HDMI and AirPlay come first. More apps opens an overflow list if there are more than ten sources and apps.

The Google TV tile explicitly opens the stock launcher. The optional TRIAL_HOME=1 build registers the grid as a Home candidate but does not change the default or disable Google TV.

Menu opens the original Rust/Slint tools for About, Settings, Remote and History. Choose the first RustTV tile (Back to grid) to return. The grid uses its own fixed ordering and remembers focus. RustTV's prior app ordering and folders do not control it. On a 1080p MiTV-MZTU0, only the Rust menu renders to a 720p surface. The grid and external video keep their normal display resolution.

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

Run `TRIAL_HOME=1 TRIAL_ABI=armeabi-v7a bash android/trial.sh` for the 32-bit MiTV-MZTU0 or `bash android/trial.sh` for the universal APK. Output is `android/build/trial/RustTV-Trial.apk`. The script checks the pinned hashes and APK signatures of the [official v0.4.0 releases](https://github.com/damienmiheev/rusttv/releases/tag/v0.4.0), uses their unchanged native Rust libraries and notices, and compiles the Kotlin sources and resources here. Set TRIAL_APKS to an absolute directory of the three original APKs to build offline. The script verifies the final signature, alignment and manifest. Device behavior still needs a hardware test.
