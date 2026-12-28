# Preparing the private store kit

Run from the repository root. The output is a private review package, with no upload or submission step. Read [the release gates](kit.md) and [device checks](../docs/TESTING.md) before preparing a production build. Prices must stay at zero, including every mission and sleep feature.

## Capture

Use a dedicated English Android 15 emulator called **DaybreakStore** with an empty Daybreak install. This creates a real weekday alarm on that emulator and disables its animation scales. Never run this workflow on your daily phone. Example PowerShell commands for an emulator on port 5572 follow.

```powershell
adb -s emulator-5572 emu avd name
adb -s emulator-5572 shell wm size 1080x1920
adb -s emulator-5572 shell wm density 345
adb -s emulator-5572 install android/app/build/outputs/apk/debug/app-debug.apk
$appId = (Select-String -Path android/app/build.gradle -Pattern "applicationId '([^']+)'").Matches[0].Groups[1].Value
adb -s emulator-5572 shell pm grant $appId android.permission.POST_NOTIFICATIONS
python tools/store/capture_android.py emulator-5572
```

The Android screenshots go in `.scratch/captures`. With GitHub Actions enabled, use the manual **Capture iPhone store screenshots** GitHub Actions workflow on the same app revision. It uses a fresh iOS 26 simulator and a test-only XCTest source. Download the successful **daybreak-screenshots** artifact and extract the seven PNGs directly under `.scratch/ios-captures`. Inspect both sets for unintended system prompts, blank screens, transitions, personal details and the correct missions. Use only clean test data. Regenerate captures when the UI changes.

## Build and verify

Use Windows with Segoe UI installed for the feature graphic. The dependencies below are packaging tools only. They are never bundled into the mobile apps.

```powershell
npm.cmd install --prefix .scratch --ignore-scripts --no-audit --no-fund @resvg/resvg-js@2.6.2 pngjs@7.0.0 fflate@0.8.2
$env:NODE_PATH = Join-Path $PWD '.scratch/node_modules'
python tools/check_free.py
node tools/store/package.cjs
```

The script validates field lengths, image sizes, opacity and uniqueness. It removes unused alpha from opaque RGB screenshots and checks decoded pixels for equality. It exports a file per field and verifies every ZIP entry against the source bytes. The archive is `artifacts/Daybreak-0.1.0-store-kit.zip`. Use only the files listed in its checksum manifest. Build outputs and credentials stay out of Git.

### Optional declaration demos

The review package can include two separately inspected, private screen recordings from a clean emulator. Capture the 10-second alarm through both answers and the recorder through permission, the ongoing notification and Stop. Disable host audio and use only synthetic examples. Check each clip for sensitive content before packaging. Place the unedited videos in `.scratch/alarm.mp4` and `.scratch/microphone.mp4`, then run `node tools/store/package.cjs --demos`. No media is hosted by this command. Repeat the demos on the final build before providing links to a reviewer. See [Play Console foreground services](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en).

Check current requirements against [Apple screenshot sizes](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/), [Apple version metadata](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/) and [Google Play preview assets](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en). Technical validation does not establish approval, trademark availability, enrollment or release readiness.
