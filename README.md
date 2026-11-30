# Android Clean

Clean any Android device (phone, tablet, Android TV, car head unit) **from your phone**, over Wi-Fi ADB. No computer, no root.

Install the APK on your phone, follow the step-by-step guide, and in a couple of minutes you can see every app on the other device:

| What you see | How it's worked out |
|---|---|
| **All apps** with what each one does | [UAD-ng](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation) community descriptions (5,399 packages), plus name/vendor heuristics |
| **System vs installed** apps | Package flags and install location from `dumpsys package` |
| **Ad-based** apps | Ad SDK components (AdMob, AppLovin, Unity, ironSource, Pangle, Meta AN and ~30 more), Privacy Sandbox ad permissions, advertising-ID access, known ad/promo system packages |
| **Dangerous** apps | Risk score: accessibility service on, device admin, notification access, SMS / call log / mic / camera / background location granted, overlays, can install apps, sideloaded |
| **What can be uninstalled** | UAD-ng levels: Recommended → *Safe to remove*, Advanced → *Removable*, Expert → *Expert only*, Unsafe → *Keep* |
| **Smart clean** | One screen: bloatware pre-selected, ad-based and risky apps opt-in, remove or disable |

Plus speed tweaks (animation scale, clear all app caches, stop background apps) and a **wallpaper gallery** (Wallhaven + Bing daily) that sets wallpapers on your phone or sends them to the connected device.

## Download

Grab **AndroidClean.apk** from [Releases](../../releases/latest). Every push to `main` builds a fresh APK through GitHub Actions.

## How connecting works

| Device | Method |
|---|---|
| This phone | Wireless debugging + pairing code typed into a notification (so the Settings dialog stays open) |
| Another phone / tablet (Android 11+) | Wireless debugging → *Pair device with pairing code*. The app finds the pairing port by itself (mDNS); you type the 6 digits |
| Android TV 11+ / Google TV | Same as phones |
| Older TVs, Fire TV, boxes, head units | *Classic* mode: ADB/Network debugging on port 5555, accept the prompt on the screen |

Both devices need to be on the same Wi-Fi. If the network blocks devices from seeing each other (guest/office Wi-Fi), turn on your phone's hotspot and connect the other device to it. For cars this is the easiest setup anyway.

## Safe by default

* **Remove** = `pm uninstall -k --user 0 <pkg>`. The APK stays on the system partition, so nothing is truly deleted and a factory reset brings everything back.
* Every removal is logged per device. **Restore** = `cmd package install-existing <pkg>`; *Restore all* undoes a whole clean.
* **Disable** (`pm disable-user`) is offered as a gentler option.
* Core packages (System UI, Settings, package installer, telephony, …) are hard-locked. *Expert* and unknown system apps ask for confirmation.
* Irreversible actions (*Uninstall completely*, *Clear data*) are only offered with an explicit warning.

When you're done, switch Wireless debugging off.

## Build

```bash
# Requires JDK 17 and the Android SDK (API 35)
gradle :app:assembleRelease      # or open the folder in Android Studio
```

CI: `.github/workflows/build.yml` runs unit tests, builds the APK and publishes it to the `latest` release.
For a stable signature across updates, add repository secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Without them the APK is signed with the CI debug key, which changes per runner, so you'd need to uninstall before updating.

## Project layout

```
app/src/main/java/app/androidclean/
  adb/      AdbManager (key + cert), AdbClient (pair, connect, shell, sync push),
            MdnsScanner (finds pairing/connect ports), PairingCodeReceiver (notification reply)
  data/     DumpsysParser, Classifier, KnownNames (ad SDKs, vendors, purposes),
            DeviceRepository (scan + actions + restore log), UadRepository, WallpaperRepository
  ui/       MainViewModel, Material 3 theme, screens (Welcome, Guide, Home, Apps, Clean, Wallpapers)
```

## Credits & licenses

* ADB protocol: [libadb-android](https://github.com/MuntashirAkon/libadb-android) by Muntashir Al-Islam (GPL-3.0-or-later / Apache-2.0)
* Debloat list: [UAD-ng](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation) (GPL-3.0), bundled in `app/src/main/assets/uad_lists.json` and updatable in-app
* Ad SDK signatures inspired by [Exodus Privacy](https://exodus-privacy.eu.org/) and [LibChecker-Rules](https://github.com/LibChecker/LibChecker-Rules)
* UX ideas from [App Manager](https://github.com/MuntashirAkon/AppManager), [Canta](https://github.com/samolego/Canta), [WallFlow](https://github.com/ammargitham/WallFlow), [Paperize](https://github.com/Anthonyy232/Paperize)
* Wallpapers: [wallhaven.cc API](https://wallhaven.cc/help/api) (safe-for-work only) and Bing image of the day

Android Clean is released under the **GNU GPL v3.0 or later**. See [LICENSE](LICENSE).

Only clean devices you own or have permission to work on.
