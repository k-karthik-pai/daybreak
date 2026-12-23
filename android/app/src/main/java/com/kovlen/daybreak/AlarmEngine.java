package com.kovlen.daybreak;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

final class AlarmEngine {
    static final String FIRE = "com.kovlen.daybreak.FIRE";
    static final String SHOW = "com.kovlen.daybreak.SHOW";
    static final long RING_LIMIT = 10 * 60_000L;
    private static final String KEY = "alarms_and_queue";

    private final Context context;
    private final SharedPreferences preferences;
    private final AlarmManager manager;
    private final CheckIn checks;

    AlarmEngine(Context context) {
        this.context = context.getApplicationContext();
        preferences = this.context.createDeviceProtectedStorageContext()
                .getSharedPreferences("daybreak", Context.MODE_PRIVATE);
        manager = context.getSystemService(AlarmManager.class);
        checks = new CheckIn(context);
    }

    boolean hasExactAccess() {
        return Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms();
    }

    Intent exactSettings() {
        String action = Build.VERSION.SDK_INT >= 31 ? Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                : Settings.ACTION_APPLICATION_DETAILS_SETTINGS;
        return new Intent(action, Uri.parse("package:" + context.getPackageName()));
    }

    List<Alarm> alarms() {
        State state = load();
        state.alarms.removeIf(alarm -> alarm.test);
        return state.alarms;
    }

    boolean save(Alarm alarm) {
        State state = load();
        Alarm previous = state.find(alarm.id);
        if (previous != null && previous.locked(System.currentTimeMillis())) return false;
        if (state.alerts.stream().anyMatch(r -> r.alarm.id.equals(alarm.id))) return false;
        if (alarm.enabled && !hasExactAccess()) return false;
        alarm.next = alarm.enabled ? alarm.nextAfter(System.currentTimeMillis(), ZoneId.systemDefault()) : 0;
        if (alarm.napAt > System.currentTimeMillis() && alarm.enabled) alarm.next = alarm.napAt;
        else alarm.napAt = 0;
        if (alarm.skipAt == alarm.next && alarm.next != 0) alarm.next = alarm.nextAfter(alarm.next, ZoneId.systemDefault());
        alarm.snoozeAt = 0;
        alarm.checkStart = 0;
        alarm.snoozes = 0;
        if (!schedule(alarm, false)) return false;
        cancel(alarm, true);
        if (previous == null) state.alarms.add(alarm);
        else state.alarms.set(state.alarms.indexOf(previous), alarm);
        if (persist(state)) return true;
        cancel(alarm, false);
        if (previous != null) {
            schedule(previous, false);
            schedule(previous, true);
        }
        return false;
    }

    boolean remove(Alarm alarm) {
        State state = load();
        Alarm previous = state.find(alarm.id);
        if (previous == null || previous.locked(System.currentTimeMillis())
                || state.alerts.stream().anyMatch(r -> r.alarm.id.equals(alarm.id))) return false;
        state.alarms.remove(previous);
        if (!persist(state)) return false;
        cancel(alarm, false);
        cancel(alarm, true);
        return true;
    }

    boolean testInTenSeconds() {
        if (!hasExactAccess()) return false;
        State state = load();
        Alarm alarm = new Alarm();
        alarm.label = "Test alarm";
        alarm.mission = Alarm.Mission.MATH;
        alarm.test = true;
        alarm.snoozeMinutes = 0;
        alarm.next = System.currentTimeMillis() + 10_000L;
        if (!schedule(alarm, false)) return false;
        for (Alarm existing : new ArrayList<>(state.alarms)) {
            if (existing.test) {
                cancel(existing, false);
                state.alarms.remove(existing);
            }
        }
        state.alarms.add(alarm);
        if (persist(state)) return true;
        cancel(alarm, false);
        return false;
    }

    void fire(String id, boolean snoozed, long time) {
        State state = load();
        Alarm alarm = state.find(id);
        if (alarm == null || time <= 0 || (snoozed ? alarm.snoozeAt : alarm.next) != time) return;
        long now = System.currentTimeMillis();
        checks.cancel(alarm);
        alarm.checkStart = 0;
        if (!snoozed && alarm.snoozeAt != 0) {
            alarm.snoozeAt = 0;
            cancel(alarm, true);
        }
        if (snoozed) {
            alarm.snoozeAt = 0;
        } else {
            alarm.snoozes = 0;
            alarm.skipAt = 0;
            alarm.napAt = 0;
            alarm.enabled = alarm.days != 0;
            alarm.next = alarm.enabled ? alarm.nextAfter(Math.max(now, time), ZoneId.systemDefault()) : 0;
            schedule(alarm, false);
        }
        state.alerts.removeIf(ring -> ring.expires(now));
        state.alerts.add(new Ring(alarm.copy(), time, now));
        if (alarm.test) state.alarms.remove(alarm);
        if (persist(state)) startRinging();
    }

    Ring current() {
        State state = load();
        long now = System.currentTimeMillis();
        if (state.alerts.removeIf(ring -> ring.expires(now))) persist(state);
        return state.alerts.isEmpty() ? null : state.alerts.get(0);
    }

    boolean finish(Ring ring, boolean snooze) {
        State state = load();
        if (state.alerts.isEmpty() || !state.alerts.get(0).key().equals(ring.key())) return false;
        Alarm alarm = state.find(ring.alarm.id);
        if (snooze) {
            if (alarm == null || !ring.canSnooze()) return false;
            alarm.snoozeAt = System.currentTimeMillis() + ring.alarm.snoozeMinutes * 60_000L;
            alarm.snoozes = ring.alarm.snoozes + 1;
            if (!schedule(alarm, true)) return false;
        }
        boolean check = !snooze && alarm != null && ring.alarm.checkMinutes > 0;
        if (check) {
            alarm.startCheck(System.currentTimeMillis());
            if (!schedule(alarm, true)) {
                alarm.checkStart = 0;
                alarm.snoozeAt = 0;
                check = false;
                android.widget.Toast.makeText(context, "Wake-up check unavailable. Check alarm access.", android.widget.Toast.LENGTH_LONG).show();
            }
        }
        state.alerts.remove(0);
        if (!persist(state)) {
            if (snooze || check) cancel(alarm, true);
            return false;
        }
        if (check) checks.arm(alarm);
        if (!snooze && !ring.alarm.test) SleepLog.wake(context, ring);
        if (state.alerts.isEmpty()) context.stopService(new Intent(context, RingService.class));
        else startRinging();
        return true;
    }

    boolean check(String id, long start, boolean confirm) {
        State state = load();
        Alarm alarm = state.find(id);
        if (alarm == null || alarm.checkStart != start || !alarm.canConfirm(System.currentTimeMillis())) return false;
        if (!confirm) {
            checks.prompt(alarm);
            return true;
        }
        Alarm original = alarm.copy();
        alarm.checkStart = 0;
        alarm.snoozeAt = 0;
        if (!persist(state)) return false;
        cancel(original, true);
        checks.cancel(original);
        return true;
    }

    void restore(boolean timeChanged) {
        State state = load();
        long now = System.currentTimeMillis();
        state.alerts.removeIf(ring -> ring.expires(now) || (timeChanged && ring.started > now));
        for (Alarm alarm : state.alarms) {
            if (!alarm.test && alarm.enabled) {
                boolean missed = alarm.next > 0 && alarm.next < now - RING_LIMIT;
                if (missed && alarm.days == 0 && !timeChanged) {
                    alarm.enabled = false;
                    alarm.next = 0;
                } else if (timeChanged || alarm.next == 0 || missed) {
                    alarm.next = alarm.napAt > 0 ? alarm.napAt : alarm.nextAfter(now, ZoneId.systemDefault());
                    if (alarm.skipAt == alarm.next) alarm.next = alarm.nextAfter(alarm.next, ZoneId.systemDefault());
                }
            }
            if (alarm.test && alarm.next < now - RING_LIMIT) alarm.next = 0;
            if (alarm.snoozeAt < now - RING_LIMIT) {
                checks.cancel(alarm);
                alarm.checkStart = 0;
                alarm.snoozeAt = 0;
            }
            checks.arm(alarm);
            schedule(alarm, false);
            schedule(alarm, true);
        }
        SleepLog.scheduleReminder(context);
        state.alarms.removeIf(alarm -> alarm.test && alarm.next == 0);
        persist(state);
        Ring ring = state.alerts.isEmpty() ? null : state.alerts.get(0);
        if (ring != null && hasExactAccess()) {
            PendingIntent recovery = PendingIntent.getBroadcast(context, 0,
                    new Intent(context, AlarmReceiver.class).setAction(AlarmReceiver.RECOVER), flags());
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + 3000, recovery);
            } catch (SecurityException error) {
                Log.w("Daybreak", "Could not restore an active alarm", error);
            }
        }
    }

    void startRinging() {
        try {
            context.startForegroundService(new Intent(context, RingService.class));
        } catch (IllegalStateException | SecurityException error) {
            Log.e("Daybreak", "Android could not start the alarm service", error);
        }
    }

    private boolean schedule(Alarm alarm, boolean snoozed) {
        long time = snoozed ? alarm.snoozeAt : alarm.next;
        if (time == 0) {
            cancel(alarm, snoozed);
            return true;
        }
        if (!hasExactAccess()) return false;
        PendingIntent operation = operation(alarm, snoozed, flags());
        PendingIntent show = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).setAction(SHOW)
                        .setData(Uri.parse("daybreak://alarm/" + alarm.id)), flags());
        try {
            manager.setAlarmClock(new AlarmManager.AlarmClockInfo(Math.max(time, System.currentTimeMillis() + 1500), show), operation);
            return true;
        } catch (SecurityException error) {
            Log.w("Daybreak", "Exact alarm access changed", error);
            return false;
        }
    }

    private void cancel(Alarm alarm, boolean snoozed) {
        PendingIntent pending = operation(alarm, snoozed, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
        if (pending != null) {
            manager.cancel(pending);
            pending.cancel();
        }
    }

    private PendingIntent operation(Alarm alarm, boolean snoozed, int flags) {
        long time = snoozed ? alarm.snoozeAt : alarm.next;
        return PendingIntent.getBroadcast(context, 0, new Intent(context, AlarmReceiver.class)
                .setAction(FIRE).setData(Uri.parse("daybreak://fire/" + alarm.id + "/" + snoozed))
                .putExtra("id", alarm.id).putExtra("snooze", snoozed).putExtra("time", time), flags);
    }

    private static int flags() {
        return PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    }

    private State load() {
        State state = new State();
        try {
            JSONObject json = new JSONObject(preferences.getString(KEY, "{}"));
            JSONArray alarms = json.optJSONArray("alarms");
            JSONArray alerts = json.optJSONArray("alerts");
            if (alarms != null) {
                for (int index = 0; index < alarms.length(); index++) state.alarms.add(Alarm.fromJson(alarms.getJSONObject(index)));
            }
            if (alerts != null) {
                for (int index = 0; index < alerts.length(); index++) state.alerts.add(Ring.fromJson(alerts.getJSONObject(index)));
            }
        } catch (JSONException error) {
            Log.e("Daybreak", "Could not read alarm storage", error);
        }
        return state;
    }

    private boolean persist(State state) {
        JSONArray alarms = new JSONArray();
        JSONArray alerts = new JSONArray();
        for (Alarm alarm : state.alarms) alarms.put(alarm.toJson());
        for (Ring ring : state.alerts) alerts.put(ring.toJson());
        try {
            JSONObject json = new JSONObject().put("alarms", alarms).put("alerts", alerts);
            return preferences.edit().putString(KEY, json.toString()).commit();
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class State {
        final List<Alarm> alarms = new ArrayList<>();
        final List<Ring> alerts = new ArrayList<>();

        Alarm find(String id) {
            for (Alarm alarm : alarms) if (alarm.id.equals(id)) return alarm;
            return null;
        }
    }

    static final class Ring {
        final Alarm alarm;
        final long scheduled;
        final long started;

        Ring(Alarm alarm, long scheduled, long started) {
            this.alarm = alarm;
            this.scheduled = scheduled;
            this.started = started;
        }

        String key() {
            return alarm.id + "/" + scheduled;
        }

        boolean expires(long now) {
            return now - started >= RING_LIMIT;
        }

        boolean canSnooze() {
            return alarm.snoozeMinutes > 0 && alarm.snoozeMinutes <= 60
                    && (alarm.snoozeLimit == 0 || alarm.snoozes < alarm.snoozeLimit);
        }

        JSONObject toJson() {
            try {
                return new JSONObject().put("alarm", alarm.toJson()).put("scheduled", scheduled).put("started", started);
            } catch (JSONException error) {
                throw new IllegalStateException(error);
            }
        }

        static Ring fromJson(JSONObject json) throws JSONException {
            return new Ring(Alarm.fromJson(json.getJSONObject("alarm")), json.getLong("scheduled"), json.getLong("started"));
        }
    }
}
