# Testing Daybreak

## Repeatable smoke test

1. Use a test phone and keep another alarm available. Confirm notification and alarm access. On Android check full-screen access and the system alarm volume. On iPhone check AlarmKit permission.
2. Create a one-off alarm two minutes ahead. Add Math, Habit and Tap in that order, use Easy, and enable a one-minute wake-up check. Turn on fade-in if available.
3. Lock the phone and wait. Check the actual sound, vibration and lock-screen controls. On iPhone open Missions. Enter one wrong answer, then solve both sums. Confirm that only the next task appears. Complete the habit and the tap.
4. Wait for the follow-up notification. Leave it alone. Check that the first mission returns after the 100-second window. Finish the tasks again, wait one minute and press **I’m awake**. Verify no follow-up alarm remains.
5. Open Sleep and verify the morning appears in history. A habit completed twice on the same local day should mark one day.
6. Repeat using a weekday routine. Snooze, restart the device and verify both the snooze and next weekday alarm remain. Turn off the alarm afterward.

## Per-mission counts and snoozing

1. Install over a build 2 test setup that has a weekday Math → Walk alarm. Confirm the weekdays, time, two problems, ten steps and limit of three are intact.
2. Open **Mission goals**. Set one math problem and eleven steps. Change the difficulty to Medium, reorder the missions and put Math back first. Save and restart. The preview must advance after one correct answer and finish only at step eleven. Verify the keyboard closes when movement starts.
3. Schedule the same alarm two minutes ahead with a one-minute interval and a limit of one. Snooze in the challenge. Check that the next ring has no snooze button. Complete the routine and verify the wake-up check and next repeat. Check Off and Unlimited separately.
4. Reset goals and confirm Medium now uses three problems and twenty steps. Try memory at eight tiles and typing at two repetitions. Check that the math recovery path uses its own short preset.
5. Preview Daylight and Signal. In Sleep, play white noise and brown noise in turn. Verify only one sound plays and Stop ends playback. Confirm that the existing Android device alarm option still selects the system tone.

## First microphone permission on Android

With a clean install and notification access, open Sleep and select **Listen for loud sounds**. Read the consent dialog. In a controlled test environment with permission from everyone present, choose **Start listening** and grant microphone access while using the app. Stay in the tab and verify **Stop microphone** appears immediately once recording starts. Check the notification and Android microphone indicator. Tap **Stop microphone**, then confirm the service and indicator disappear and **Listen for loud sounds** returns. Repeat and stop using the notification. Also check cancellation and denial. A test emulator should use disabled host audio. A silent emulator cannot verify the levels of real clips.

## Edge cases before public release

| Area | Cases to exercise on hardware |
| --- | --- |
| Delivery | Android 8, 12, 14 and newer, iOS 26, reboot, power saver, Doze, Focus, silent mode, closed app, lost permission, overlapping alarms and clock changes |
| Mission flow | Five stages, orientation changes, loss of focus, wrong answers, inaccessible code, dim camera, denied permission, shake, walk and squat with the math alternative |
| Controls | Snooze cap, repeated alarm skip, edit guard, time zones and daylight saving, system Stop on iPhone, expired checks and prompt cancellation |
| Sound | Bluetooth, headphones, alarm volume, interrupted calls, missing speech voice, screen lock, sound timer, ringing during night recording |
| Privacy | Start with permission denied. With everyone’s consent, record a short test, inspect the system indicator, stop from the app or Android notification, play and delete clips. Verify microphone access ends. Check quiet periods, the retention cap and eight-hour timeout |
| Accessibility | Screen reader, larger text, reduced mobility, motion and camera alternatives, small phone, dark room and color contrast |

## Automated checks

The JVM tests cover calendar scheduling, daylight saving, camera fingerprints, mission composition, check boundaries, edit protection, sensor timing and color sampling. The iOS XCTest suite covers routine rules, motion counters, color classification and image similarity. The iOS UI suite exercises the alarm editor, a mission preview and a live alarm path. Simulator behavior cannot establish physical lock-screen, sensor or microphone reliability.

Inspect the Android emulator's system state as well as the UI. Run these commands from the repository root with a dedicated test device and synthetic alarm labels.

```powershell
$appId = (Select-String -Path android/app/build.gradle -Pattern "applicationId '([^']+)'").Matches[0].Groups[1].Value
adb shell dumpsys alarm | Select-String -SimpleMatch $appId
adb shell dumpsys activity services $appId
adb shell dumpsys audio | Select-String 'USAGE_ALARM'
adb shell dumpsys window | Select-String 'mCurrentFocus'
```

Check the app's pending alarm and foreground service before and after dismissal. System logs can include personal data. Avoid uploading them unredacted.
