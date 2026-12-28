# Contributing to Daybreak

A useful contribution makes waking up easier to verify. Start with an issue describing a concrete morning, phone model, OS version and the behavior you expect. Remove private labels, locations, photos, codes and audio from examples.

## Every feature is free

All users get the same features. Keep the app usable offline, without account creation, advertising, referral tracking, subscriptions, in-app purchases or feature unlocks. A disability, missing sensor, denied permission or poor lighting should always leave a workable way to finish a challenge. Preserve system controls, emergency access and user consent. Supply original assets or include their license and attribution.

## A small change

1. Branch from main and keep the change focused. Include a screenshot for a UI change and a test case for behavior changes.
2. Add mission definitions in Android's Alarm.java and iOS's Model.swift. Keep serialized names stable. Handle both preview and live dismissal. Use the existing check window and alternate math path where relevant.
3. Run the [build commands](README.md#build), including `python tools/check_free.py`. That script detects common SDKs and permissions. Review new dependencies and their transitive behavior manually.
4. Explain how you tested with the screen locked, what you could only simulate, and any differences between platforms. Use the [device checklist](docs/TESTING.md). Keep keys and production recordings out of the repository.
5. Submit a pull request under the [MIT License](LICENSE). Include what changed, how to reproduce the result, accessibility implications, and any new data stored.

Design, translations, documentation, accessibility reviews, original sounds, and reproducible alarm reliability reports are welcome.
