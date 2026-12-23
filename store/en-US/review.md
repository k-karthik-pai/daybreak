# Private review notes for Daybreak 0.1.0

## Shared walkthrough

No login, purchase, subscription, network service or reviewer credentials are required. All features are available at installation. The app has no advertisements. English is the initial listing language.

1. Visit **Missions** and tap **Memory**. Watch the tiles, then repeat the pattern. This preview does not set a live alarm.
2. Under **Alarms**, create a one-time alarm two minutes ahead. Keep Math, add Habit and choose a one-minute wake-up check. Grant the platform's alarm and notification permissions. Save the alarm and lock the phone.
3. When it rings, open the mission screen. Complete the sums and the morning habit. A minute later, confirm you are awake in Daybreak within 100 seconds. Repeat without confirming to hear the follow-up alarm.
4. To try the camera, add a Barcode mission and register a household product. Scan that same product in the routine preview. No photo library access is required. Motion counts are approximate. A math alternative is available if the camera or movement mission is impractical.
5. In **Sleep**, start and finish a night to view elapsed time in bed. Microphone use is a separate opt-in. With everyone's permission, start listening, allow microphone access and make a short loud sound such as a clap. Wait for the segment to finish. Stop listening and use the playback and deletion controls for retained clips. Background recording may be interrupted by the OS.

## App Store Connect

Choose **Missions** on the AlarmKit alert. iOS controls alert presentation, the Stop action and app launch. A system dismissal can bypass the challenge. Daybreak's own snooze and optional sound effects apply while the challenge is running. Local notifications can prompt for confirmation. The system alarm at the end of the response window is canceled on successful confirmation.

The background audio mode supports the user-started night recorder, including while the screen is locked. Recording stops on request or after at most eight hours. Sound clips stay in the app's private storage. Camera-based matching and motion counting take place on the iPhone. No sleep stages or medical results are inferred.

## Google Play Console

- **Exact alarms** are used for the primary alarm-clock function, including repeat alarms, limited snoozes and wake-up checks. Delaying the alarm defeats the user-selected wake time.
- **Full-screen intent** presents the ringing alarm and its dismissal tasks when the device is locked and permission allows. The alarm notification gives an alternative route to the challenge.
- **Media playback foreground service** keeps the audible alarm playing during a live wake-up. Test with the screen locked. A notification is shown during playback. Finishing, snoozing or reaching the in-app time limit ends the current playback.
- **Microphone foreground service** runs only for the optional, user-started night recording. The user can stop it in Sleep or through its ongoing notification. Stopping when the phone locks would prevent the feature from working overnight. Short loud clips are kept locally and can be deleted. The session has an eight-hour cap.
- **Boot completed** restores enabled alarms after restart. Camera permission is for voluntarily chosen image, color and code missions. The app does not request internet access.

Use a physical device to confirm the shipping build's behavior and record any required service declaration demos before submission.
