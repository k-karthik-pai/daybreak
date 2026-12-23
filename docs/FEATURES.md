# Daybreak feature map

All implemented features are free. The list below compares behavior with the references, including features they sell separately. Daybreak uses its own name, artwork, recordings and code.

| Behavior | Android | iPhone |
| --- | --- | --- |
| Math, memory, custom typing, shake, walk, squat, barcode or QR, photo, habit, color hunt, tap | Yes | Yes |
| Up to five ordered missions, individual targets and difficulty presets | Yes | Yes |
| Preview, custom label, one-time and weekday repeats, quick naps, six bundled tones | Yes | Yes |
| Snooze off or 1–60 minutes, with a limit of 1–10 or unlimited uses per alarm | Yes | In app |
| Wake-up check after 1, 3, 5 or 10 minutes, followed by a 100-second response period | Exact alarm and actionable notification | AlarmKit deadline and local notification. Open Daybreak to confirm |
| Last 15 minutes protected against in-app edits | Yes | Yes |
| Skip the next occurrence while keeping the repeat rule | Yes | Pending |
| Lock-screen alarm | Full-screen intent where permitted | AlarmKit system alert with a Missions action |
| Fade-in, offline spoken label and time, alternate tone after 40 seconds, vibration switch | Yes, requires an offline voice for speech | Fade-in, voice and alternate tone during the in-app challenge. iOS controls the system alert and haptics |
| Night log, bedtime reminder, recent wake-ups, habit days, rain, surf, white noise and brown noise with timer | Yes | Yes |
| Optional night noise capture, local playback and deletion | Yes | Yes |
| Reminders across reboot | Android receiver restores alarms when access is available | Managed by iOS |
| Account, subscription, advertisements, in-app purchase or rewarded unlock | None | None |

## How the adaptations work

**Mission goals** can be set independently for math (1–20 problems), typing (1–10 phrases), memory (1–8 of the 9 tiles), walk (1–200 steps), shake (1–100 shakes) and squats (1–30 repetitions). The number follows the mission when reordered. Reset counts to use difficulty presets again. A math fallback uses the preset even when a long math mission is in the routine. Alarms created before build 3 keep their original preset counts and three-snooze cap.

**Movement** uses changes in phone acceleration. A repetition is an estimate. Preview your routine and use math if you cannot finish a movement or camera mission. A photo is matched against an image fingerprint. Color hunt selects a random color and gives you a minute to find an item, with a shuffle and five ten-second extensions. It checks color, not object identity.

**Sound and recovery** honor system volume and operating system controls. In-app ringing stops after ten minutes. The more urgent tone changes the sound without pushing the system volume higher. On iOS, use **Missions** on the alert. Apple controls system dismissal and app launch. A mission cannot be guaranteed after every system dismissal or force quit.

**Sleep** measures logged time in bed and saves short clips of loud sounds when explicitly enabled. It does not classify snoring, detect sleep stages, calculate a clinical sleep score or identify a health condition. The clip limit controls local storage, with no paid upgrade. The timer covers all four ambient sounds. Android playback stops on leaving the app. Recording is a separate opt-in action.

## Further work

- Test locked iPhones, physical motion sensors, cameras in varied light, overnight audio interruptions, and vendor battery restrictions.
- Add a local audio picker, richer wake-up trends, and broader accessibility and language support.
- Explore on-device object recognition and sleep analysis only with evidence of accuracy and clear consent. Keep the current measurements labeled.
- Leave emergency access, power controls and uninstallation under user control. No administrator, accessibility interception or device lockdown is required.

## Design references

The research used the [Android listing](https://play.google.com/store/apps/details?id=droom.sleepIfUCan) and [iOS listing](https://apps.apple.com/us/app/alarmy-loud-alarm-clock/id1163786766), the [premium feature guide](https://alarmy-android.zendesk.com/hc/en-us/articles/900001614846-Let-me-introduce-to-you-Alarmy-Premium-features), [mission settings](https://alarmy-ios.zendesk.com/hc/en-us/articles/360004398094--Mission-How-can-I-set-the-mission-Math-Shake-etc), [snooze intervals and limits](https://alarmy-ios.zendesk.com/hc/en-us/articles/360004423233--Snooze-How-do-I-set-or-turn-off-the-snooze), [wake-up check timing](https://alarmy-android.zendesk.com/hc/en-us/articles/900000759543--Wake-Up-Check-How-does-the-Wake-Up-Check-feature-work), [habit alarms](https://alarmy-android.zendesk.com/hc/en-us/articles/38987817018649-Introducing-Habit-Alarm-Start-Your-Morning-Routines-Off-Right), [household item mission](https://alarmy-android.zendesk.com/hc/en-us/articles/52947490747033--New-Morning-Mission-Find-an-Item-at-Home), and [alarm editor notes](https://alarmy-android.zendesk.com/hc/en-us/articles/50707015082009--New-Alarm-editor-is-here). No affiliation with Alarmy or DelightRoom is implied.
