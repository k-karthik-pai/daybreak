# Private alpha release plan

## Both stores

Daybreak is the working name. Before reserving identifiers or advertising the app, verify naming availability and ownership, and confirm the developer entity. Both targets currently use `com.kovlen.daybreak`, version 0.1.0, build 2. Keep distribution private until approved by the owner. The repository includes the Apache 2.0 license. A private repository does not give the public access to its source.

1. Complete [physical device testing](TESTING.md). Retain device models, OS builds and results.
2. Put the reviewed [privacy policy](../PRIVACY.md) and support contact on public URLs controlled by Kovlen. A private repository link will not work for reviewers or users.
3. Review data disclosures against the exact release binary, including microphone, stored thumbnails, local backup behavior and system services. Local-only processing should be described precisely. Choose **free**, no ads, no in-app products. Provide screenshots of the shipping build without third-party branding or personal data.
4. Check current policies on app originality, notification and recording permissions, content ratings, store metadata and testing requirements. Review the [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/) and [Play policies](https://support.google.com/googleplay/android-developer/answer/13392821).

## Android

- Enroll and complete verification in [Play Console](https://support.google.com/googleplay/android-developer/answer/6112435). Create the free app and check whether the account has a production testing requirement.
- With the owner, set up Play App Signing and a backed-up upload key outside Git and cloud-synced workspace directories. Use Android Studio's **Generate Signed Bundle** flow. The Gradle release bundle here is unsigned. A debug APK is for private tests only.
- Complete [full-screen intent and foreground service declarations](https://support.google.com/googleplay/android-developer/answer/13392821), exact alarm use, app access and data safety. Demonstrate the alarm clock core function and the optional, explicitly started microphone with a visible stop control.
- Upload the signed bundle for internal testing, exercise it with screen lock and battery saver, then use the testing and review path required by this account.

## iPhone

- Enroll in the [Apple Developer Program](https://developer.apple.com/programs/enroll/). Confirm the bundle identifier with the team, create the [App Store Connect record](https://developer.apple.com/help/app-store-connect/create-an-app-record/add-a-new-app), select the team in Xcode and verify provisioning.
- Use a real iPhone to allow AlarmKit and confirm delivery, sound and follow-up behavior. Check permission denial, system Stop, Focus, interrupted microphone sessions and background audio. State the limits of system dismissal in review notes.
- In Xcode, use the Daybreak scheme with a generic iOS device destination. Archive a signed Release build, validate and [upload to App Store Connect](https://developer.apple.com/help/app-store-connect/manage-builds/upload-builds/). Install from TestFlight before requesting review. The Simulator ZIP cannot be installed on an iPhone.
- Complete app privacy, age rating, encryption/export questionnaire, screenshot and support requirements. [Submit the selected build](https://developer.apple.com/help/app-store-connect/manage-submissions-to-app-review/submit-an-app) only after the owner authorizes distribution.

## Draft listing

**Daybreak — Mission Alarm**

Solve a puzzle, scan a code in the kitchen, or follow a morning habit. Build a routine with up to five missions. Set a wake-up check and your alarm can ring again if you miss it. Wind down with rain or surf, log time in bed and review your mornings. Every feature is free. No accounts, ads or subscriptions.

**Reviewer walkthrough**

Open Missions for a silent preview. Create an alarm with Math and Habit, enable the one-minute check and set a time two minutes ahead. On iPhone open Missions from the system alarm. Complete the tasks, wait a minute and confirm in Daybreak. For the alternative path, ignore the check for 100 seconds. Sleep includes optional local recording. Start only with permission from everyone present, then use Stop and Delete to test controls.
