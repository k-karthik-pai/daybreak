# Daybreak 0.1.0 · private store kit

These are private drafts for Kovlen. No store record, support address or permission to publish is implied. The product name and identifier still need owner confirmation. Keep the listing price at zero in every territory. There are no ads, in-app purchases, account requirements or subscriptions. The code is public under the Apache 2.0 license. Keep the submission package private until the owner approves its use.

## Use the files

- **app-store** contains English listing fields and seven portrait iPhone screenshots from the iOS 26 Simulator. App Store Connect obtains the icon from the signed app. The target is iPhone only. Suggested category is Utilities.
- **google-play** contains English listing fields, a 512 × 512 icon, a 1024 × 500 feature graphic and seven portrait screenshots from an Android 15 emulator. Suggested category is Tools.
- **google-play/declarations**, if included, contains private, silent Android screen recordings for review of the alarm playback and optional night recording services. The emulator has no host audio. These are examples of the user flows. They do not demonstrate real-world volume or sound quality. Recheck the release build before making any video accessible to a reviewer.
- **review.md** includes the test route, permission explanations and the limits of iOS system dismissal. Use only the relevant platform section and shared walkthrough. Supply real reviewer contact details in the consoles.
- **support.md** answers common user questions. Add verified developer contact information before using it as the store support page.
- **PRIVACY.md** describes local data and permissions. It currently points to the repository security policy. Supply the approved developer contact before using it for a store submission. The policy is a draft for owner review.
- **docs** contains the release plan, device test checklist and coverage notes. **SHA256SUMS.txt** covers the other files in this archive.

The screenshots show the actual apps with sample alarms. No user data or reviewer credentials are included. Check the images against the build being submitted. The clock, OS controls, system permission state and random challenges can vary on each run.

## What is still required

1. Enroll the owner in [Apple Developer](https://developer.apple.com/programs/enroll/) and [Google Play Console](https://support.google.com/googleplay/android-developer/answer/6112435) and complete account verification. Confirm the legal publisher, contact details, name availability, territories and app identifiers.
2. Publish the approved support page and privacy policy on stable public URLs. Inspect the final build and complete each store's privacy, security, content rating, service and export questionnaires. Prepare service demonstration videos where requested. Keep credentials, signing keys and reviewer contact details outside this archive.
3. Sign the Android upload bundle and the iPhone archive. Verify physical alarm delivery, microphone consent, playback, motion, camera behavior and interruption handling. Complete required test tracks. A simulator or emulator pass is insufficient to certify overnight reliability.
4. Review all console settings and obtain the owner's approval before distribution. Source visibility and store availability are separate decisions.
