# Daybreak privacy

Daybreak works without a Kovlen account. The app has no ad network, purchase service, or analytics SDK. Kovlen runs no server for your alarms. Platform services, system backup and store diagnostics are controlled by your device settings.

## What stays on your phone

- The app stores alarm times, repeat days, labels, missions, preferences and recent activity locally. Android uses device-protected preferences for alarm delivery after a reboot. These are available before first unlock. Avoid sensitive labels, which can appear on your lock screen or be read aloud if you turn on announcements.
- The camera is optional. For a code alarm, the app keeps a digest of the scanned text. For a photo alarm, the app keeps a small image fingerprint. A fingerprint can reveal a rough pattern and a code digest can be guessed for common codes. Do not register private documents, tickets or login codes. The color challenge checks the current camera image. The app does not add photos to your library.
- Motion samples are used during an active movement mission. They are discarded after the count is updated.
- Time in bed comes from your start and end actions or completed wake-ups. It cannot establish how long you were asleep. Sound clips cannot diagnose sleep problems.
- Night recording starts only after you choose to listen and grant microphone access. Use it only with everyone's consent. Nearby conversations may be captured. While active, it records short segments even when the screen locks, discards quiet segments and retains up to 12 recent loud clips in app-private storage excluded from backup. It keeps at most one clip per minute. A temporary segment can remain if recording is interrupted. A session runs for up to eight hours and can be stopped earlier. Operating system interruptions can end it.
- Android announcements use an installed text-to-speech engine with an offline voice. The app itself does not request Internet access. iPhone uses Apple system services for alarms, notifications, speech, motion and vision.

## Your controls

Edit or delete an alarm to remove its reference. In **Sleep**, stop the microphone, delete sound clips, or clear sleep and wake history. History and audio have separate delete actions. Revoke camera, microphone or notification access in device settings. Removing alarm or notification access can prevent alerts. Deleting all app data removes your saved settings and local history. Check system backup settings separately.

For a privacy concern, use the private contact route described in [SECURITY.md](SECURITY.md). Do not include recordings, registration codes or personal photos in a public issue.
