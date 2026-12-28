# Daybreak

**Daybreak is a free, offline alarm clock for Android and iPhone.** Make a short routine part of dismissing your alarm. Solve two sums, walk ten steps, then scan the barcode on your coffee tin. If you miss a scheduled wake-up check, the alarm rings again.

Open-source alpha · Android 8+ · iOS 26+ · [MIT License](LICENSE) · Maintained by [K Karthik Pai](https://github.com/k-karthik-pai)

Daybreak is in testing. You can build both apps locally using the [build instructions](#build). [Get help](store/en-US/support.md), [report an issue](https://github.com/k-karthik-pai/daybreak/issues/new/choose) or [contribute a mission](CONTRIBUTING.md).

<p>
  <img src="docs/screenshots/android.png" width="22%" alt="Android alarm dashboard">
  <img src="docs/screenshots/missions.png" width="22%" alt="Mission library">
  <img src="docs/screenshots/ringing.png" width="22%" alt="Live math challenge">
  <img src="docs/screenshots/iphone.png" width="22%" alt="iPhone dashboard">
</p>

## Try it

1. Open **Missions** to practice silently. For a photo or barcode, register a reference in the alarm editor. Avoid sensitive codes or images.
2. Choose **Add alarm** and combine up to five distinct challenges. The eleven options are math, memory, typing, shake, walk, squats, barcode or QR, photo, color hunt, habit, and tap.
3. Open **Mission goals** to choose counts independently. For example, set one math problem and 25 steps. Only the counts you leave at their defaults change when you adjust difficulty.
4. Set a wake-up check for one, three, five or ten minutes after dismissal. Confirm within 100 seconds to cancel the follow-up alarm. Choose a snooze interval from one to 60 minutes, set a limit or switch it off.
5. Allow alarms and notifications. Android's **Settings** screen checks full-screen access and alarm volume. On iPhone, choose **Missions** on the AlarmKit alert. iOS retains control of its system Stop action.
6. Try a ten-second test and then a locked-screen alarm. Keep a backup alarm until you've tested the exact phone, settings and wake-up routine you rely on.

**Sleep** includes a bedtime reminder, a timer for rain, surf, white noise or brown noise, a time-in-bed log, habit tracking and wake history. Night recording is separate and optional. It can capture voices. Ask everyone nearby before starting it.

Every feature is available without ads, payments, subscriptions, sign-in or an internet connection. Read the [feature map and limitations](docs/FEATURES.md) and [privacy policy](PRIVACY.md).

## Build

### Android

Use JDK 21 and an Android SDK with Platform 36 and Build Tools 36.0.0. Set `JAVA_HOME` and `ANDROID_HOME`. Gradle downloads build dependencies on first use. In PowerShell from the repository root run

```powershell
python tools/check_free.py
Set-Location android
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug bundleRelease
```

On macOS or Linux, use `./gradlew` in the Android directory. The installable debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`. The release bundle at `android/app/build/outputs/bundle/release/app-release.aab` still needs an upload signature.

### iPhone

Use macOS with Xcode 26 and an iOS 26 Simulator runtime. Install XcodeGen once. In Terminal from the repository root run

```sh
brew install xcodegen
cd ios
xcodegen generate
open Daybreak.xcodeproj
```

Select the Daybreak scheme and an iPhone simulator. Choose Product → Test, then Product → Run. For hardware, select a signing team. With GitHub Actions enabled, the [iOS workflow](.github/workflows/ios.yml) can generate the project and run tests on a Mac. A simulator build only runs in Simulator.

## Project guide

- [Device checks and failure cases](docs/TESTING.md)
- [Preparing a store release](docs/RELEASE.md) and [building the draft listing kit](store/README.md)
- [Contributing](CONTRIBUTING.md) and [reporting a security problem](SECURITY.md)
- [MIT License](LICENSE) and [third-party notices](NOTICE)

The native Android app uses Java, AlarmManager and a foreground playback service. The native iPhone app uses SwiftUI and AlarmKit. Reference photos are matched on the device. The included artwork and sounds are local. The optional `tools/media.py` script requires Pillow. Run `python tools/sound_pack.py` to generate the four additional sound loops with Python's standard library. Neither app needs a developer-run backend.
