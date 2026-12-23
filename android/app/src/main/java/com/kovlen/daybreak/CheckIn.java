package com.kovlen.daybreak;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** A quiet prompt is separate from the AlarmClock deadline. Missing it restarts the routine. */
final class CheckIn {
    static final String PROMPT = "com.kovlen.daybreak.PROMPT";
    static final String CONFIRM = "com.kovlen.daybreak.CONFIRM";
    static final String CHANNEL = "awake";
    private final Context context;
    private final NotificationManager notifications;
    private final AlarmManager manager;

    CheckIn(Context context) {
        this.context = context;
        notifications = context.getSystemService(NotificationManager.class);
        manager = context.getSystemService(AlarmManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "Wake-up checks", NotificationManager.IMPORTANCE_HIGH));
    }

    private PendingIntent action(String action, Alarm item) {
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(action)
                .setData(Uri.parse("daybreak://check/" + item.id + "/" + item.checkStart))
                .putExtra("id", item.id).putExtra("start", item.checkStart);
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    void cancel(Alarm item) {
        if (item.checkStart == 0) return;
        manager.cancel(action(PROMPT, item));
        notifications.cancel(item.id, 19);
    }

    void arm(Alarm item) {
        if (item.checkStart == 0 || item.snoozeAt <= System.currentTimeMillis()) return;
        if (item.canConfirm(System.currentTimeMillis())) { prompt(item); return; }
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.checkStart, action(PROMPT, item));
        } catch (SecurityException ignored) {
            // The separate alarm deadline and the in-app confirmation are still available.
        }
    }

    @SuppressLint("MissingPermission")
    void prompt(Alarm item) {
        long remaining = item.snoozeAt - System.currentTimeMillis();
        if (remaining <= 0) return;
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class)
                .setAction(PROMPT).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_alarm).setContentTitle("Still awake?")
                .setContentText("Confirm before the countdown ends or your alarm will ring again.")
                .setOnlyAlertOnce(true).setTimeoutAfter(remaining).setWhen(item.snoozeAt)
                .setUsesChronometer(true).setChronometerCountDown(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_alarm),
                        "I’m awake", action(CONFIRM, item)).build()).build();
        notifications.notify(item.id, 19, notification);
    }
}
