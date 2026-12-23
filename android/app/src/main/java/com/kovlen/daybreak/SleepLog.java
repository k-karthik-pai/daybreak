package com.kovlen.daybreak;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.time.ZoneId;

final class SleepLog {
    static final String BEDTIME = "com.kovlen.daybreak.BEDTIME";

    static SharedPreferences log(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("journal", Context.MODE_PRIVATE);
    }

    private static void record(Context c, String key, String value) {
        SharedPreferences prefs = log(c);
        String[] lines = prefs.getString(key, "").split("\n");
        StringBuilder rows = new StringBuilder(Ui.date(System.currentTimeMillis(), "MMM d  ·  HH:mm") + "   " + value);
        for (int i = 0; i < Math.min(lines.length, 13); i++) {
            if (!lines[i].isEmpty()) rows.append("\n").append(lines[i]);
        }
        prefs.edit().putString(key, rows.toString()).apply();
    }

    static void wake(Context c, AlarmEngine.Ring ring) {
        long seconds = Math.max(0, (System.currentTimeMillis() - ring.started) / 1000);
        record(c, "wake", seconds + "s  ·  " + ring.alarm.routine().size()
                + (ring.alarm.more.isEmpty() ? " task" : " tasks") + "  ·  " + ring.alarm.snoozes
                + (ring.alarm.snoozes == 1 ? " snooze" : " snoozes"));
        if (ring.alarm.routine().contains(Alarm.Mission.HABIT)) habit(c);
        if (log(c).getLong("start", 0) > 0) toggleNight(c);
    }

    static void habit(Context c) {
        java.util.Set<String> dates = new java.util.HashSet<>(log(c).getStringSet("habits", java.util.Collections.emptySet()));
        java.time.LocalDate today = java.time.LocalDate.now();
        dates.add(today.toString());
        dates.removeIf(date -> date.compareTo(today.minusDays(365).toString()) < 0);
        log(c).edit().putStringSet("habits", dates).apply();
    }

    static String streak(Context c) {
        java.util.Set<String> dates = log(c).getStringSet("habits", java.util.Collections.emptySet());
        if (dates.isEmpty()) return "Add a Habit mission to start a daily streak.";
        java.time.LocalDate today = java.time.LocalDate.now();
        int count = 0;
        java.time.LocalDate cursor = dates.contains(today.toString()) ? today : today.minusDays(1);
        while (dates.contains(cursor.minusDays(count).toString())) count++;
        StringBuilder week = new StringBuilder(count + (count == 1 ? " day" : " days") + " in a row   ·   ");
        for (int i = 6; i >= 0; i--) week.append(dates.contains(today.minusDays(i).toString()) ? "✓  " : "·  ");
        return week.toString();
    }

    static void toggleNight(Context c) {
        long now = System.currentTimeMillis();
        long start = log(c).getLong("start", 0);
        if (start > 0) {
            long minutes = Math.max(0, (now - start) / 60_000L);
            record(c, "nights", minutes / 60 + "h " + minutes % 60 + "m");
        }
        log(c).edit().putLong("start", start == 0 ? now : 0).apply();
    }

    static void scheduleReminder(Context c) {
        AlarmManager manager = c.getSystemService(AlarmManager.class);
        PendingIntent reminder = PendingIntent.getBroadcast(c, 0,
                new Intent(c, AlarmReceiver.class).setAction(BEDTIME), PendingIntent.FLAG_IMMUTABLE);
        int minutes = log(c).getInt("remind", -1);
        if (minutes < 0) {
            manager.cancel(reminder);
            return;
        }
        Alarm time = new Alarm();
        time.hour = minutes / 60;
        time.minute = minutes % 60;
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                time.nextAfter(System.currentTimeMillis(), ZoneId.systemDefault()), reminder);
    }

    @SuppressLint("MissingPermission")
    static void remind(Context c) {
        if (log(c).getInt("remind", -1) < 0) return;
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("night", "Bedtime", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).setAction(BEDTIME),
                PendingIntent.FLAG_IMMUTABLE);
        manager.notify(28, new Notification.Builder(c, "night").setContentTitle("Time to wind down")
                .setContentText("Start your night in Daybreak.").setSmallIcon(R.drawable.ic_alarm)
                .setAutoCancel(true).setContentIntent(open).build());
        scheduleReminder(c);
    }
}
