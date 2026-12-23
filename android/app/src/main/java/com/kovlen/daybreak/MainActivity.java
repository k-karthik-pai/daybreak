package com.kovlen.daybreak;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import static com.kovlen.daybreak.Ui.*;

public final class MainActivity extends Activity {
    private static final int REGISTER_CODE = 10;
    private static final int MICROPHONE_PERMISSION = 32;
    private static final int NOTIFICATION_PERMISSION = 20;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshDashboard;
    private AlarmEngine engine;
    private Alarm draft;
    private Alarm.Mission registering;
    private final Runnable stopAmbient = this::endAmbient;
    private final Runnable updateCheck = this::render;
    private boolean ambient;
    private int playingSound = -1;
    private int soundMinutes = 15;
    private ScrollView editorScroll;
    private TextView nextSubtitle;
    private boolean editingExisting;
    private int tab;
    private final Runnable recordingChanged = () -> {
        if (tab == 2 && draft == null) render();
    };
    private MediaPlayer soundPreview;
    private OnBackInvokedCallback backCallback;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        engine = new AlarmEngine(this);
        if (saved == null) engine.restore(false);
        RingService.createChannel(this);
        setVolumeControlStream(AudioManager.STREAM_ALARM);
        if (saved != null) {
            tab = saved.getInt("tab");
            if (saved.containsKey("registering")) registering = Alarm.Mission.valueOf(saved.getString("registering"));
            editingExisting = saved.getBoolean("existing");
            String json = saved.getString("draft");
            try {
                if (json != null) draft = Alarm.fromJson(new JSONObject(json));
            } catch (JSONException error) {
                draft = null;
            }
        } else {
            showRequestedAlarm(getIntent());
        }
        render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showRequestedAlarm(intent);
        render();
    }

    private void showRequestedAlarm(Intent intent) {
        if (SleepLog.BEDTIME.equals(intent.getAction())) { tab = 2; draft = null; return; }
        if (CheckIn.PROMPT.equals(intent.getAction())) { tab = 0; draft = null; return; }
        if (!AlarmEngine.SHOW.equals(intent.getAction()) || intent.getData() == null) return;
        String id = intent.getData().getLastPathSegment();
        for (Alarm alarm : engine.alarms()) {
            if (alarm.id.equals(id) && !alarm.locked(System.currentTimeMillis())) {
                draft = alarm.copy();
                editingExisting = true;
                return;
            }
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (draft != null) state.putString("draft", draft.toJson().toString());
        state.putInt("tab", tab);
        if (registering != null) state.putString("registering", registering.name());
        state.putBoolean("existing", editingExisting);
        super.onSaveInstanceState(state);
    }

    @Override protected void onResume() {
        super.onResume();
        NightRecorder.observe(recordingChanged);
        if (draft == null) render();
        handler.postDelayed(refresh, 30_000);
    }

    @Override protected void onPause() {
        NightRecorder.unobserve(recordingChanged);
        handler.removeCallbacks(refresh);
        handler.removeCallbacks(updateCheck);
        stopPreview();
        super.onPause();
    }

    private void refreshDashboard() {
        if (draft == null && tab == 0 && nextSubtitle != null) {
            Alarm next = nextAlarm(engine.alarms());
            if (next != null) nextSubtitle.setText(nextDescription(next));
            else nextSubtitle.setText(R.string.no_alarm);
        }
        handler.postDelayed(refresh, 30_000);
    }

    private void render() {
        handler.removeCallbacks(updateCheck);
        updateBackHandler();
        if (draft != null) {
            showEditor(0);
            return;
        }
        nextSubtitle = null;
        LinearLayout root = column(this);
        LinearLayout content = scroll(root);
        pad(content, 22, 15, 22, 20);
        if (tab == 0) {
            showAlarms(content);
            LinearLayout action = column(this);
            pad(action, 22, 6, 22, 11);
            add(action, button(this, "+   Add alarm", true, () -> createAlarm(false)));
            add(root, action);
        } else if (tab == 1) {
            showMissions(content);
        } else if (tab == 2) {
            showSleep(content);
        } else {
            showSettings(content);
        }
        add(root, navigation());
        install(this, root);
    }

    private void brand(LinearLayout target) {
        LinearLayout brand = row(this);
        FrameLayout mark = new FrameLayout(this);
        mark.setBackground(shape(this, 0xff382c24, 13, 0xff58402c));
        FrameLayout.LayoutParams markIcon = new FrameLayout.LayoutParams(dp(this, 24), dp(this, 24), Gravity.CENTER);
        mark.addView(new Glyph(this, "sun", AMBER), markIcon);
        brand.addView(mark, new LinearLayout.LayoutParams(dp(this, 43), dp(this, 43)));
        TextView name = text(this, "Daybreak", 20, TEXT, MEDIUM);
        pad(name, 11, 0, 0, 0);
        brand.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView today = text(this, date(System.currentTimeMillis(), "EEE, MMM d"), 12, MUTED, MEDIUM);
        today.setBackground(shape(this, PANEL, 100, BORDER));
        pad(today, 11, 8, 11, 8);
        brand.addView(today);
        add(target, brand);
    }

    private void showAlarms(LinearLayout content) {
        brand(content);
        gap(content, 23);
        List<Alarm> alarms = engine.alarms();
        alarms.sort(Comparator.comparingInt(alarm -> alarm.hour * 60 + alarm.minute));
        Alarm next = nextAlarm(alarms);
        FrameLayout hero = artwork(this);
        LinearLayout foreground = column(this);
        pad(foreground, 19, 18, 19, 17);
        add(foreground, caption(this, "NEXT ALARM", AMBER));
        gap(foreground, 10);
        TextView nextTime = text(this, next == null ? "No alarm set" : time(this, next.upcoming()),
                next == null ? 28 : 43, TEXT, next == null ? MEDIUM : LIGHT);
        nextTime.setLetterSpacing(-.035f);
        add(foreground, nextTime);
        gap(foreground, 7);
        nextSubtitle = text(this, next == null ? "Set an alarm to get started." : nextDescription(next), 13, 0xffe7c7b4, REGULAR);
        add(foreground, nextSubtitle);
        hero.addView(foreground, new FrameLayout.LayoutParams(FILL, WRAP));
        hero.setMinimumHeight(dp(this, 146));
        add(content, hero);
        gap(content, 24);

        for (Alarm item : alarms) {
            if (item.checkStart == 0) continue;
            long now = System.currentTimeMillis();
            if (item.canConfirm(now)) {
                TextView confirm = button(this, getString(R.string.confirm), true, () -> {
                    if (engine.check(item.id, item.checkStart, true)) toast("Wake-up confirmed.");
                    render();
                });
                add(content, confirm);
                confirm.post(new Runnable() {
                    @Override public void run() {
                        if (!confirm.isAttachedToWindow() || isFinishing() || isDestroyed()) return;
                        long left = item.snoozeAt - System.currentTimeMillis();
                        boolean pending = engine.alarms().stream().anyMatch(a -> a.id.equals(item.id) && a.checkStart == item.checkStart);
                        if (left <= 0 || !pending) { render(); return; }
                        confirm.setText(getString(R.string.confirm_time, (left + 999) / 1000));
                        confirm.postDelayed(this, 1_000);
                    }
                });
            } else {
                add(content, settingRow("Wake-up check", "Confirm at " + date(item.checkStart, "HH:mm:ss")
                        + " within 100 seconds.", null));
                handler.postDelayed(updateCheck, Math.max(1000, item.checkStart - now + 50));
            }
            gap(content, 10);
        }
        AlarmEngine.Ring ringing = engine.current();
        if (ringing != null) {
            add(content, button(this, "Open ringing alarm", true, () -> startActivity(new Intent(this, RingActivity.class))));
            gap(content, 13);
        } else if (!engine.hasExactAccess() || !notificationsEnabled() || !ringingChannelIsUrgent() || !fullScreenEnabled()) {
            add(content, settingRow("Check alarm permissions", "Allow Daybreak to show the alarm screen.", () -> selectTab(3)));
            gap(content, 16);
        }

        LinearLayout heading = row(this);
        heading.addView(text(this, "Your alarms", 25, TEXT, MEDIUM), new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView nap = text(this, "+  Quick nap", 14, AMBER, MEDIUM);
        pad(nap, 10, 11, 5, 11);
        onClick(nap, this::quickNap);
        heading.addView(nap);
        add(content, heading);
        gap(content, 11);
        if (alarms.isEmpty()) {
            LinearLayout empty = column(this);
            empty.setBackground(shape(this, PANEL, 19, BORDER));
            pad(empty, 15, 15, 15, 15);
            LinearLayout intro = row(this);
            addIcon(intro, "clock");
            LinearLayout copy = column(this);
            add(copy, text(this, "Math, then a walk", 17, TEXT, MEDIUM));
            gap(copy, 5);
            add(copy, text(this, "Solve two problems and walk ten steps. Check in three minutes later to stay awake.", 13, MUTED, REGULAR));
            intro.addView(copy, new LinearLayout.LayoutParams(0, WRAP, 1));
            add(empty, intro);
            gap(empty, 13);
            add(empty, button(this, "Try the weekday routine", false, () -> createAlarm(true)));
            add(content, empty);
            return;
        }
        for (Alarm alarm : alarms) {
            add(content, alarmRow(alarm));
            gap(content, 9);
        }
    }

    private Alarm nextAlarm(List<Alarm> alarms) {
        if (!engine.hasExactAccess()) return null;
        return alarms.stream().filter(alarm -> alarm.upcoming() > 0)
                .min(Comparator.comparingLong(Alarm::upcoming)).orElse(null);
    }

    private String nextDescription(Alarm alarm) {
        long minutes = Math.max(0, (alarm.upcoming() - System.currentTimeMillis() + 59_999) / 60_000);
        String day = date(alarm.upcoming(), "EEE, MMM d");
        if (minutes >= 24 * 60) return day + " · " + alarm.name();
        long hours = minutes / 60;
        return hours > 0 ? "In " + hours + " hr " + minutes % 60 + " min" : "In " + minutes + " min";
    }

    private View alarmRow(Alarm alarm) {
        LinearLayout row = row(this);
        pad(row, 14, 7, 11, 7);
        row.setBackground(shape(this, PANEL, 19, BORDER));
        LinearLayout open = row(this);
        pad(open, 2, 9, 4, 9);
        open.setBackground(ripple(this, Color.TRANSPARENT, 12, Color.TRANSPARENT));
        LinearLayout copy = column(this);
        TextView clock = text(this, alarmTime(this, alarm), 32, alarm.enabled || alarm.snoozeAt > 0 ? TEXT : MUTED, LIGHT);
        clock.setLetterSpacing(-.03f);
        add(copy, clock);
        gap(copy, 6);
        add(copy, text(this, alarm.name() + "  ·  " + (alarm.checkStart > 0 ? "Checking in" : alarm.snoozeAt > 0 ? "Snoozed until " + time(this, alarm.snoozeAt) : days(alarm)), 13, MUTED, REGULAR));
        open.addView(copy, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView mission = text(this, !alarm.more.isEmpty() ? alarm.routine().size() + " missions" : alarm.mission == Alarm.Mission.TAP ? "Tap" : alarm.mission.title, 11, AMBER, MEDIUM);
        mission.setBackground(shape(this, 0xff352d28, 9, Color.TRANSPARENT));
        pad(mission, 7, 5, 7, 5);
        open.addView(mission);
        onClick(open, () -> {
            if (alarm.locked(System.currentTimeMillis())) { toast("Protected until the wake-up is complete."); return; }
            draft = alarm.copy();
            editingExisting = true;
            render();
        });
        row.addView(open, new LinearLayout.LayoutParams(0, WRAP, 1));
        Switch enabled = toggle(this, alarm.enabled || alarm.snoozeAt > 0);
        enabled.setContentDescription("Enable " + alarm.name() + " at " + alarmTime(this, alarm));
        enabled.setOnCheckedChangeListener((view, checked) -> {
            if (alarm.locked(System.currentTimeMillis())) { toast("Protected until the wake-up is complete."); render(); return; }
            alarm.enabled = checked;
            alarm.skipAt = 0;
            if (engine.save(alarm)) {
                render();
                if (checked) requestNotificationsIfNeeded();
            } else {
                render();
                schedulingProblem();
            }
        });
        row.addView(enabled);
        return row;
    }

    private View navigation() {
        LinearLayout footer = column(this);
        line(footer);
        LinearLayout row = row(this);
        pad(row, 14, 6, 14, 4);
        String[] labels = {"Alarms", "Missions", "Sleep", "Settings"};
        String[] icons = {"clock", "missions", "night", "settings"};
        for (int index = 0; index < labels.length; index++) {
            final int current = index;
            LinearLayout item = column(this);
            item.setGravity(Gravity.CENTER);
            pad(item, 0, 5, 0, 5);
            int color = tab == index ? AMBER : MUTED;
            item.addView(new Glyph(this, icons[index], color), new LinearLayout.LayoutParams(dp(this, 21), dp(this, 21)));
            gap(item, 5);
            item.addView(centered(text(this, labels[index], 12, color, tab == index ? MEDIUM : REGULAR)));
            item.setBackground(ripple(this, tab == index ? 0xff2a2420 : BG, 13, Color.TRANSPARENT));
            item.setSelected(tab == index);
            item.setContentDescription(labels[index]);
            onClick(item, () -> selectTab(current));
            LinearLayout.LayoutParams dimensions = new LinearLayout.LayoutParams(0, dp(this, 53), 1);
            dimensions.setMargins(dp(this, 3), 0, dp(this, 3), 0);
            row.addView(item, dimensions);
        }
        add(footer, row);
        return footer;
    }

    private void selectTab(int page) {
        if (tab == page) return;
        stopPreview();
        tab = page;
        render();
    }

    private void showMissions(LinearLayout content) {
        brand(content);
        gap(content, 23);
        add(content, text(this, "Wake-up missions", 28, TEXT, MEDIUM));
        gap(content, 8);
        add(content, text(this, "Try a challenge here. Combine up to five in your alarm, then add a wake-up check.", 14, MUTED, REGULAR));
        gap(content, 17);
        for (Alarm.Mission mission : Alarm.Mission.values()) {
            add(content, missionRow(mission, () -> {
                if (mission == Alarm.Mission.BARCODE || mission == Alarm.Mission.PHOTO) {
                    new AlertDialog.Builder(this).setTitle(mission.title).setMessage(mission.description
                            + " Save a reference in an alarm to try the full mission.")
                            .setPositiveButton("Set up an alarm", (dialog, which) -> {
                                draft = new Alarm();
                                draft.mission = mission;
                                editingExisting = false;
                                render();
                            }).setNegativeButton("Close", null).show();
                } else {
                    Alarm preview = new Alarm();
                    preview.mission = mission;
                    RingActivity.preview(this, preview);
                }
            }));
            gap(content, 9);
        }
    }

    private void quickNap() {
        int[] times = {15, 20, 30, 60};
        new AlertDialog.Builder(this).setTitle("Nap with a math mission")
                .setItems(new String[]{"15 minutes", "20 minutes", "30 minutes", "1 hour"}, (dialog, which) -> {
                    Alarm nap = new Alarm();
                    nap.label = "Nap";
                    nap.napAt = System.currentTimeMillis() + times[which] * 60_000L;
                    java.time.LocalTime time = java.time.Instant.ofEpochMilli(nap.napAt).atZone(java.time.ZoneId.systemDefault()).toLocalTime();
                    nap.hour = time.getHour();
                    nap.minute = time.getMinute();
                    if (engine.save(nap)) { render(); requestNotificationsIfNeeded(); }
                    else schedulingProblem();
                }).show();
    }

    private void showSleep(LinearLayout content) {
        android.content.SharedPreferences journal = SleepLog.log(this);
        brand(content);
        gap(content, 22);
        long start = journal.getLong("start", 0);
        int reminder = journal.getInt("remind", -1);
        add(content, text(this, "Sleep", 28, TEXT, MEDIUM));
        gap(content, 12);
        add(content, text(this, start > 0 ? "In bed since " + time(this, start) :
                "Log time in bed until you end the night or complete a wake-up mission.", 14, MUTED, REGULAR));
        gap(content, 12);
        add(content, button(this, start > 0 ? "End night" : "Start night", true, () -> {
            SleepLog.toggleNight(this);
            if (start > 0) {
                stopPreview();
                stopService(new Intent(this, NightRecorder.class));
                handler.postDelayed(updateCheck, 500);
            }
            render();
        }));
        gap(content, 12);
        add(content, settingRow("Bedtime reminder", reminder < 0 ? "Off" :
                String.format(java.util.Locale.getDefault(), "Around %02d:%02d", reminder / 60, reminder % 60), () -> {
            TimePickerDialog picker = new TimePickerDialog(this, (view, hour, minute) -> {
                journal.edit().putInt("remind", hour * 60 + minute).apply();
                SleepLog.scheduleReminder(this);
                requestNotificationsIfNeeded();
                render();
            }, reminder < 0 ? 22 : reminder / 60, reminder < 0 ? 30 : reminder % 60,
                    android.text.format.DateFormat.is24HourFormat(this));
            picker.setButton(AlertDialog.BUTTON_NEUTRAL, "Off", (dialog, which) -> {
                journal.edit().remove("remind").apply();
                SleepLog.scheduleReminder(this);
                render();
            });
            picker.show();
        }));
        gap(content, 18);
        add(content, caption(this, "SLEEP SOUNDS", AMBER));
        gap(content, 9);
        add(content, settingRow("Stop after " + soundMinutes + " min", "Keep Daybreak open while listening", () ->
                new AlertDialog.Builder(this).setTitle("Sound timer").setItems(new String[]{"5 min", "15 min", "30 min", "60 min"},
                        (dialog, which) -> {
                            soundMinutes = new int[]{5,15,30,60}[which];
                            if (ambient) { handler.removeCallbacks(stopAmbient); handler.postDelayed(stopAmbient, soundMinutes * 60_000L); }
                            render();
                        }).show()));
        gap(content, 9);
        String[] names = {"Rain", "Surf", "White noise", "Brown noise"};
        int[] tracks = {R.raw.rain, R.raw.surf, R.raw.white_noise, R.raw.brown_noise};
        for (int row = 0; row < 2; row++) {
            LinearLayout sounds = row(this);
            for (int col = 0; col < 2; col++) {
                final int selected = row * 2 + col;
                TextView choice = button(this, names[selected], playingSound == selected, () -> {
                    boolean same = playingSound == selected;
                    stopPreview();
                    if (same) { render(); return; }
                    if (NightRecorder.active()) { toast("Stop recording before playing sleep sounds."); return; }
                    soundPreview = MediaPlayer.create(this, tracks[selected]);
                    if (soundPreview != null) {
                        soundPreview.setLooping(true);
                        soundPreview.start();
                        ambient = true;
                        playingSound = selected;
                        handler.postDelayed(stopAmbient, soundMinutes * 60_000L);
                    }
                    render();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1);
                if (col == 0) lp.setMarginEnd(dp(this, 8));
                sounds.addView(choice, lp);
            }
            add(content, sounds);
            gap(content, 8);
        }
        if (ambient) add(content, button(this, "Stop", false, () -> { stopPreview(); render(); }));
        gap(content, 18);
        add(content, caption(this, "MORNING HABITS", AMBER));
        gap(content, 9);
        add(content, text(this, SleepLog.streak(this), 14, MUTED, REGULAR));
        gap(content, 18);
        add(content, caption(this, "NIGHT RECORDINGS", AMBER));
        gap(content, 9);
        boolean recording = NightRecorder.active();
        add(content, settingRow(recording ? "Stop microphone" : "Listen for loud sounds",
                recording ? "Recording on this device · Tap to stop" : "Optional · Review possible snoring or other noise", this::nightAudio));
        java.io.File[] clips = NightRecorder.clips(this);
        for (java.io.File clip : clips) {
            gap(content, 8);
            add(content, settingRow(date(clip.lastModified(), "MMM d  ·  HH:mm:ss"), "Play 8-second clip", () -> {
                stopPreview();
                if (NightRecorder.active()) { toast("Stop recording before playing clips."); return; }
                soundPreview = MediaPlayer.create(this, Uri.fromFile(clip));
                if (soundPreview != null) soundPreview.start();
            }));
        }
        if (clips.length > 0) {
            gap(content, 8);
            add(content, button(this, "Delete saved clips", false, () -> new AlertDialog.Builder(this)
                    .setTitle("Delete all saved sound clips?").setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", (d, i) -> {
                        stopPreview();
                        for (java.io.File file : NightRecorder.clips(this)) file.delete();
                        render();
                    }).show()));
        }
        gap(content, 18);
        add(content, caption(this, "RECENT NIGHTS", AMBER));
        gap(content, 9);
        add(content, text(this, journal.getString("nights", "End your first night to see its duration."), 14, MUTED, REGULAR));
        gap(content, 18);
        add(content, caption(this, "WAKE-UP HISTORY", AMBER));
        gap(content, 9);
        add(content, text(this, journal.getString("wake", "See how long your missions take and how often you snooze."), 13, MUTED, REGULAR));
        gap(content, 12);
        if (journal.contains("wake") || journal.contains("nights")) {
            add(content, button(this, "Clear history", false, () -> new AlertDialog.Builder(this)
                    .setTitle("Clear night and wake-up history?").setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear", (dialog, which) -> {
                        journal.edit().remove("wake").remove("nights").remove("habits").apply();
                        render();
                    }).show()));
        }
    }

    private void nightAudio() {
        if (NightRecorder.active()) {
            stopService(new Intent(this, NightRecorder.class));
            return;
        }
        if (!notificationsEnabled()) {
            toast("Enable notifications for a visible microphone stop control.");
            notificationSettings();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Record night sounds?")
                .setMessage("Start only with everyone’s consent. The microphone will listen for up to 8 hours, including while locked. Loud sounds can include voices. Only the last 12 loud clips are kept on this phone. This cannot identify snoring or sleep stages.")
                .setNegativeButton("Cancel", null).setPositiveButton("Start listening", (d, i) -> {
                    stopPreview();
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording();
                    else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_PERMISSION);
                }).show();
    }

    private void startRecording() {
        try {
            startForegroundService(new Intent(this, NightRecorder.class));
        } catch (SecurityException | IllegalStateException denied) {
            toast("Microphone could not start. Check permissions.");
        }
    }

    private void showSettings(LinearLayout content) {
        brand(content);
        gap(content, 23);
        add(content, text(this, "Settings", 28, TEXT, MEDIUM));
        gap(content, 20);
        add(content, caption(this, "ALARM ACCESS", AMBER));
        gap(content, 9);
        boolean exact = engine.hasExactAccess();
        boolean notifications = notificationsEnabled();
        boolean fullScreen = fullScreenEnabled();
        add(content, settingRow("Exact alarms", exact ? "Allowed" : "Enable alarms & reminders", exact ? null : () -> launchSettings(engine.exactSettings())));
        gap(content, 8);
        String notificationStatus = "Enable ringing alarm notifications";
        if (notifications) notificationStatus = ringingChannelIsUrgent() ? "Allowed" : "Allow pop-up alerts for ringing alarms";
        add(content, settingRow("Notifications", notificationStatus, this::notificationSettings));
        gap(content, 8);
        add(content, settingRow("Full-screen alarms", fullScreen ? "Allowed" : "Allow the alarm to open over the lock screen",
                Build.VERSION.SDK_INT >= 34 ? this::fullScreenSettings : null));
        gap(content, 19);
        add(content, caption(this, "SOUND & TEST", AMBER));
        gap(content, 9);
        AudioManager audio = getSystemService(AudioManager.class);
        int volume = audio.getStreamVolume(AudioManager.STREAM_ALARM);
        int maximum = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        add(content, settingRow("Alarm volume", Math.round(100f * volume / maximum) + "% · System alarm volume", () -> volumeDialog(audio)));
        gap(content, 8);
        add(content, settingRow("Test in 10 seconds", "Lock your phone to check the ringing screen.", () -> {
            if (!notificationsEnabled()) {
                notificationSettings();
                return;
            }
            if (engine.testInTenSeconds()) toast("Test alarm scheduled for 10 seconds from now.");
            else schedulingProblem();
        }));
    }

    private void volumeDialog(AudioManager audio) {
        LinearLayout body = column(this);
        pad(body, 23, 17, 23, 2);
        SeekBar slider = new SeekBar(this);
        int stream = AudioManager.STREAM_ALARM;
        int minimum = Build.VERSION.SDK_INT >= 28 ? audio.getStreamMinVolume(stream) : 0;
        slider.setMax(audio.getStreamMaxVolume(stream) - minimum);
        slider.setProgress(audio.getStreamVolume(stream) - minimum);
        slider.setContentDescription("Alarm volume");
        add(body, slider);
        new AlertDialog.Builder(this).setTitle("Alarm volume").setView(body).setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    audio.setStreamVolume(stream, minimum + slider.getProgress(), 0);
                    render();
                }).show();
    }

    private void createAlarm(boolean weekday) {
        draft = new Alarm();
        if (weekday) {
            draft.days = 31;
            draft.label = "Weekday wake-up";
            draft.append(Alarm.Mission.WALK);
            draft.checkMinutes = 3;
            draft.gradual = true;
        }
        editingExisting = false;
        render();
    }

    private void showEditor(int position) {
        LinearLayout root = column(this);
        LinearLayout header = row(this);
        pad(header, 21, 12, 21, 9);
        header.addView(iconButton(this, "back", "Cancel editing", this::closeEditor));
        TextView title = text(this, editingExisting ? "Edit alarm" : "New alarm", 23, TEXT, MEDIUM);
        pad(title, 13, 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (editingExisting) {
            Switch enabled = toggle(this, draft.enabled || draft.snoozeAt != 0);
            enabled.setContentDescription("Alarm enabled");
            enabled.setOnCheckedChangeListener((view, checked) -> draft.enabled = checked);
            header.addView(enabled);
        }
        add(root, header);
        LinearLayout content = scroll(root);
        editorScroll = (ScrollView) content.getParent();
        pad(content, 22, 12, 22, 19);

        LinearLayout clock = column(this);
        clock.setGravity(Gravity.CENTER);
        clock.setBackground(ripple(this, 0xff2a2320, 22, 0xff4e392d));
        pad(clock, 14, 14, 14, 14);
        add(clock, centered(caption(this, "WAKE-UP TIME", AMBER)));
        gap(clock, 4);
        TextView display = text(this, alarmTime(this, draft), 49, TEXT, LIGHT);
        display.setLetterSpacing(-.04f);
        add(clock, centered(display));
        gap(clock, 3);
        add(clock, centered(text(this, "Tap to change", 12, 0xffe0bfa7, REGULAR)));
        onClick(clock, () -> new TimePickerDialog(this, (picker, hour, minute) -> {
            draft.napAt = 0;
            draft.skipAt = 0;
            draft.hour = hour;
            draft.minute = minute;
            display.setText(alarmTime(this, draft));
        }, draft.hour, draft.minute, android.text.format.DateFormat.is24HourFormat(this)).show());
        add(content, clock);
        gap(content, 19);

        add(content, caption(this, "REPEAT", AMBER));
        gap(content, 8);
        LinearLayout repeat = row(this);
        String[] dayNames = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        String[] fullDays = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        TextView summary = text(this, days(draft), 12, MUTED, REGULAR);
        for (int index = 0; index < 7; index++) {
            int bit = 1 << index;
            TextView chip = text(this, dayNames[index], 10, TEXT, MEDIUM);
            chip.setGravity(Gravity.CENTER);
            chip.setContentDescription(fullDays[index]);
            styleDay(chip, bit);
            onClick(chip, () -> {
                draft.skipAt = 0;
                draft.napAt = 0;
                draft.days ^= bit;
                styleDay(chip, bit);
                summary.setText(days(draft));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(this, 46), 1);
            lp.setMargins(0, 0, dp(this, index == 6 ? 0 : 4), 0);
            repeat.addView(chip, lp);
        }
        add(content, repeat);
        gap(content, 7);
        add(content, summary);
        gap(content, 17);

        add(content, caption(this, "LABEL", AMBER));
        gap(content, 7);
        EditText label = new EditText(this);
        label.setSingleLine();
        label.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        label.setText(draft.label);
        label.setHint("Alarm");
        label.setContentDescription("Alarm label");
        label.setTextColor(TEXT);
        label.setHintTextColor(MUTED);
        label.setTextSize(15);
        pad(label, 14, 12, 14, 12);
        label.setBackground(shape(this, PANEL, 13, BORDER));
        label.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { draft.label = s.toString(); }
            @Override public void afterTextChanged(Editable value) {}
        });
        add(content, label);
        gap(content, 16);

        add(content, caption(this, "WAKE-UP MISSIONS   /   " + draft.routine().size() + " OF 5", AMBER));
        gap(content, 9);
        for (Alarm.Mission kind : draft.routine()) {
            int index = draft.routine().indexOf(kind);
            add(content, settingRow((index + 1) + "   " + kind.title, kind.description, () -> editStage(index)));
            gap(content, 8);
            if (kind == Alarm.Mission.BARCODE || kind == Alarm.Mission.PHOTO) {
                add(content, settingRow(draft.referenceFor(kind).isEmpty() ? "Save a reference" : "Reference saved",
                        kind == Alarm.Mission.BARCODE ? "Scan your chosen code" : "Photograph your chosen spot",
                        () -> registerReference(kind)));
                gap(content, 8);
            }
            if (kind == Alarm.Mission.HABIT) {
                add(content, settingRow("Daily habit", draft.habit, () -> {
                    EditText field = new EditText(this);
                    field.setSingleLine();
                    field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
                    field.setText(draft.habit);
                    new AlertDialog.Builder(this).setTitle("Daily habit").setView(field)
                            .setPositiveButton("Save", (d, i) -> {
                                String value = field.getText().toString().trim();
                                if (!value.isEmpty()) draft.habit = value;
                                updateEditor();
                            }).setNegativeButton("Cancel", null).show();
                }));
                gap(content, 8);
            }
            if (kind == Alarm.Mission.TYPE) {
                add(content, settingRow("Typing phrase", draft.phrase.isEmpty() ? "Random intention" : draft.phrase, this::editPhrase));
                gap(content, 8);
            }
        }
        if (draft.routine().size() < Alarm.MAX_MISSIONS) {
            add(content, button(this, "+   Add mission", false, () -> chooseMission(-1)));
            gap(content, 8);
        }
        String goals = draft.goalSummary();
        if (!goals.isEmpty()) {
            add(content, settingRow("Difficulty", Alarm.LEVELS[draft.difficulty], this::chooseDifficulty));
            gap(content, 8);
            add(content, settingRow("Mission goals", goals, this::chooseGoals));
            gap(content, 8);
        }
        add(content, button(this, "Preview routine", false, this::previewDraft));
        gap(content, 17);
        add(content, caption(this, "AFTER THE ALARM", AMBER));
        gap(content, 8);
        add(content, settingRow("Wake-up check", draft.checkMinutes == 0 ? "Off · Ring again if you fall back asleep"
                : "After " + draft.checkMinutes + " min · 100 seconds to confirm", this::chooseCheck));
        gap(content, 8);
        option(content, "Protect last 15 minutes", draft.protect, value -> draft.protect = value);
        gap(content, 9);
        add(content, caption(this, "SOUND & SNOOZE", AMBER));
        gap(content, 8);
        add(content, settingRow("Alarm sound", Alarm.SOUNDS[draft.sound], this::chooseSound));
        gap(content, 8);
        add(content, settingRow("Snooze", draft.snoozeSummary(), this::chooseSnooze));
        gap(content, 8);
        LinearLayout vibrate = row(this);
        vibrate.setBackground(shape(this, PANEL, 15, BORDER));
        pad(vibrate, 14, 5, 10, 5);
        vibrate.addView(text(this, "Vibration", 15, TEXT, MEDIUM), new LinearLayout.LayoutParams(0, WRAP, 1));
        Switch vibration = toggle(this, draft.vibrate);
        vibration.setContentDescription("Vibration");
        vibration.setOnCheckedChangeListener((view, checked) -> draft.vibrate = checked);
        vibrate.addView(vibration);
        add(content, vibrate);
        gap(content, 10);
        option(content, "Fade in over 30 seconds", draft.gradual, value -> draft.gradual = value);
        option(content, "Switch to Ember after 40s", draft.escalate, value -> draft.escalate = value);
        option(content, "Speak time and label each minute", draft.announce, value -> draft.announce = value);
        if (editingExisting && draft.days != 0 && draft.enabled && draft.next > System.currentTimeMillis()) {
            add(content, button(this, draft.skipAt > System.currentTimeMillis() ? "Undo skip" : "Skip next occurrence", false, () -> {
                draft.skipAt = draft.skipAt > System.currentTimeMillis() ? 0 : draft.next;
                saveDraft();
            }));
        }
        if (editingExisting) {
            gap(content, 8);
            TextView delete = button(this, "Delete alarm", false, this::deleteDraft);
            delete.setTextColor(RED);
            add(content, delete);
        }

        LinearLayout action = column(this);
        pad(action, 22, 7, 22, 9);
        add(action, button(this, "Save alarm", true, this::saveDraft));
        add(root, action);
        root.setFocusableInTouchMode(true);
        install(this, root);
        root.requestFocus();
        if (position > 0) editorScroll.post(() -> editorScroll.scrollTo(0, position));
    }

    private void styleDay(TextView chip, int bit) {
        boolean selected = (draft.days & bit) != 0;
        chip.setSelected(selected);
        chip.setTextColor(selected ? INK : MUTED);
        chip.setBackground(ripple(this, selected ? AMBER : PANEL, 11, selected ? Color.TRANSPARENT : BORDER));
    }

    private TextView centered(TextView text) {
        text.setGravity(Gravity.CENTER);
        return text;
    }

    private void updateEditor() {
        showEditor(editorScroll.getScrollY());
    }

    private void option(LinearLayout content, String label, boolean value, java.util.function.Consumer<Boolean> set) {
        LinearLayout row = row(this);
        row.setBackground(shape(this, PANEL, 15, BORDER));
        pad(row, 14, 7, 10, 7);
        row.addView(text(this, label, 15, TEXT, MEDIUM), new LinearLayout.LayoutParams(0, WRAP, 1));
        Switch control = toggle(this, value);
        control.setContentDescription(label);
        control.setOnCheckedChangeListener((view, checked) -> set.accept(checked));
        row.addView(control);
        add(content, row);
        gap(content, 8);
    }

    private void setRoutine(List<Alarm.Mission> all) {
        draft.goals.keySet().retainAll(all);
        draft.mission = all.get(0);
        draft.more.clear();
        draft.more.addAll(all.subList(1, all.size()));
        updateEditor();
    }

    private void editStage(int index) {
        List<Alarm.Mission> all = draft.routine();
        if (all.size() == 1) { chooseMission(index); return; }
        String[] options = {"Replace", index > 0 ? "Move earlier" : "Move later", "Remove"};
        new AlertDialog.Builder(this).setTitle(all.get(index).title).setItems(options, (dialog, which) -> {
            if (which == 0) { chooseMission(index); return; }
            if (which == 1) java.util.Collections.swap(all, index, index > 0 ? index - 1 : 1);
            else all.remove(index);
            setRoutine(all);
        }).show();
    }

    private void chooseMission(int index) {
        List<Alarm.Mission> all = draft.routine();
        List<Alarm.Mission> available = new java.util.ArrayList<>(java.util.Arrays.asList(Alarm.Mission.values()));
        available.removeAll(all);
        String[] names = available.stream().map(m -> m.title).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Choose a mission")
                .setItems(names, (dialog, which) -> {
                    if (index < 0) all.add(available.get(which));
                    else all.set(index, available.get(which));
                    setRoutine(all);
                }).setNegativeButton("Cancel", null).show();
    }

    private void editPhrase() {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setText(draft.phrase);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(90)});
        field.setHint("Leave blank for a random phrase");
        new AlertDialog.Builder(this).setTitle("Morning intention").setView(field)
                .setPositiveButton("Use phrase", (dialog, which) -> { draft.phrase = field.getText().toString().trim(); updateEditor(); })
                .setNegativeButton("Cancel", null).show();
    }

    private void chooseCheck() {
        int[] times = {0, 1, 3, 5, 10};
        new AlertDialog.Builder(this).setTitle("Check after dismissal")
                .setItems(new String[]{"Off", "1 minute", "3 minutes", "5 minutes", "10 minutes"}, (dialog, which) -> {
                    draft.checkMinutes = times[which];
                    updateEditor();
                }).show();
    }

    private void chooseDifficulty() {
        new AlertDialog.Builder(this).setTitle("Difficulty")
                .setSingleChoiceItems(Alarm.LEVELS, draft.difficulty, (dialog, index) -> {
                    draft.difficulty = index;
                    dialog.dismiss();
                    updateEditor();
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseSound() {
        int[] selected = {draft.sound};
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Alarm sound")
                .setSingleChoiceItems(Alarm.SOUNDS, selected[0], (window, index) -> {
                    selected[0] = index;
                    playPreview(index);
                }).setPositiveButton("Use sound", (window, which) -> {
                    draft.sound = selected[0];
                    updateEditor();
                }).setNegativeButton("Cancel", null).create();
        dialog.setOnDismissListener(window -> stopPreview());
        dialog.show();
    }

    private void playPreview(int index) {
        stopPreview();
        try {
            soundPreview = new MediaPlayer();
            soundPreview.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            soundPreview.setDataSource(this, RingService.soundUri(this, index));
            soundPreview.setOnPreparedListener(player -> { if (soundPreview == player) player.start(); });
            soundPreview.prepareAsync();
        } catch (IOException | RuntimeException error) {
            stopPreview();
            toast("Couldn't preview this sound.");
        }
    }

    private void endAmbient() {
        stopPreview();
        if (tab == 2 && draft == null) render();
    }

    private void stopPreview() {
        handler.removeCallbacks(stopAmbient);
        ambient = false;
        playingSound = -1;
        if (soundPreview != null) soundPreview.release();
        soundPreview = null;
    }

    private void numberControl(LinearLayout body, String title, int min, int max, int value,
                               IntFunction<String> format, IntConsumer set) {
        LinearLayout header = row(this);
        TextView label = text(this, title, 16, TEXT, MEDIUM);
        header.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView amount = text(this, format.apply(value), 15, AMBER, MEDIUM);
        amount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(amount);
        add(body, header);
        LinearLayout control = row(this);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setContentDescription(title);
        TextView minus = button(this, "−", false, () -> bar.incrementProgressBy(-1));
        TextView plus = button(this, "+", false, () -> bar.incrementProgressBy(1));
        minus.setContentDescription("Decrease " + title);
        plus.setContentDescription("Increase " + title);
        control.addView(minus, new LinearLayout.LayoutParams(dp(this, 48), dp(this, 48)));
        control.addView(bar, new LinearLayout.LayoutParams(0, dp(this, 48), 1));
        control.addView(plus, new LinearLayout.LayoutParams(dp(this, 48), dp(this, 48)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int n, boolean user) {
                set.accept(n);
                amount.setText(format.apply(n));
            }
            @Override public void onStartTrackingTouch(SeekBar seek) {}
            @Override public void onStopTrackingTouch(SeekBar seek) {}
        });
        gap(body, 6);
        add(body, control);
        gap(body, 14);
    }

    private ScrollView settingsScroll(LinearLayout body) {
        ScrollView scroll = new ScrollView(this);
        pad(body, 21, 18, 21, 4);
        scroll.addView(body);
        return scroll;
    }

    private void chooseGoals() {
        Alarm changed = draft.copy();
        LinearLayout body = column(this);
        for (Alarm.Mission kind : changed.routine()) {
            if (kind.goalLimit() > 1) {
                numberControl(body, kind.title, 1, kind.goalLimit(), changed.target(kind),
                        kind::goalLabel, value -> changed.setGoal(kind, value));
            }
        }
        add(body, text(this, "Counts you change stay fixed when you change difficulty.", 13, MUTED, REGULAR));
        new AlertDialog.Builder(this).setTitle("Mission goals").setView(settingsScroll(body))
                .setNeutralButton("Defaults", (dialog, i) -> { draft.goals.clear(); updateEditor(); })
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Done", (dialog, i) -> {
                    draft.goals.clear();
                    draft.goals.putAll(changed.goals);
                    updateEditor();
                }).show();
    }

    private void chooseSnooze() {
        LinearLayout body = column(this);
        int[] next = {draft.snoozeMinutes, draft.snoozeLimit};
        numberControl(body, "Interval", 0, 60, next[0], n -> n == 0 ? "Off" : n + " min", n -> next[0] = n);
        numberControl(body, "Snooze limit", 0, 10, next[1],
                n -> n == 0 ? "Unlimited" : n == 1 ? "Once" : n + " times", n -> next[1] = n);
        add(body, text(this, "Choose Off to hide snooze during this alarm.", 13, MUTED, REGULAR));
        new AlertDialog.Builder(this).setTitle("Snooze").setView(settingsScroll(body))
                .setNeutralButton("Off", (dialog, i) -> { draft.snoozeMinutes = 0; updateEditor(); })
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Done", (dialog, i) -> {
                    draft.snoozeMinutes = next[0];
                    draft.snoozeLimit = next[1];
                    updateEditor();
                }).show();
    }

    private void registerReference(Alarm.Mission kind) {
        registering = kind;
        startActivityForResult(ScanActivity.intent(this, draft, kind, true), REGISTER_CODE);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REGISTER_CODE && result == RESULT_OK && data != null && draft != null) {
            String reference = data.getStringExtra(ScanActivity.REFERENCE);
            if (reference != null && registering == Alarm.Mission.BARCODE) draft.barcode = reference;
            else if (reference != null && registering == Alarm.Mission.PHOTO) draft.photo = reference;
            updateEditor();
        }
    }

    private void previewDraft() {
        if (draft.missingReference() != null) registerReference(draft.missingReference());
        else RingActivity.preview(this, draft);
    }

    private void saveDraft() {
        if (draft.missingReference() != null) {
            toast("Save a photo or barcode reference first.");
            registerReference(draft.missingReference());
            return;
        }
        if (!draft.routine().contains(Alarm.Mission.BARCODE)) draft.barcode = "";
        if (!draft.routine().contains(Alarm.Mission.PHOTO)) draft.photo = "";
        if (!draft.routine().contains(Alarm.Mission.TYPE)) draft.phrase = "";
        draft.label = draft.label.trim();
        if (!engine.save(draft)) {
            schedulingProblem();
            return;
        }
        boolean enabled = draft.enabled;
        closeEditor();
        toast("Alarm saved.");
        if (enabled) requestNotificationsIfNeeded();
    }

    private void deleteDraft() {
        new AlertDialog.Builder(this).setTitle("Delete this alarm?")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                    if (engine.remove(draft)) closeEditor();
                    else toast("Couldn't delete the alarm. Try again.");
                }).show();
    }

    private void closeEditor() {
        draft = null;
        tab = 0;
        render();
    }

    private View missionRow(Alarm.Mission mission, Runnable action) {
        LinearLayout row = row(this);
        row.setBackground(ripple(this, PANEL, 17, BORDER));
        pad(row, 12, 12, 12, 12);
        addIcon(row, mission.name());
        LinearLayout details = column(this);
        add(details, text(this, mission.title, 16, TEXT, MEDIUM));
        gap(details, 4);
        add(details, text(this, mission.description, 13, MUTED, REGULAR));
        row.addView(details, new LinearLayout.LayoutParams(0, WRAP, 1));
        row.addView(new Glyph(this, "next", MUTED), new LinearLayout.LayoutParams(dp(this, 18), dp(this, 18)));
        onClick(row, action);
        return row;
    }

    private void addIcon(LinearLayout row, String icon) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(shape(this, 0xff392e25, 12, Color.TRANSPARENT));
        frame.addView(new Glyph(this, icon, AMBER), new FrameLayout.LayoutParams(dp(this, 22), dp(this, 22), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(this, 41), dp(this, 41));
        lp.setMarginEnd(dp(this, 11));
        row.addView(frame, lp);
    }

    private View settingRow(String title, String description, Runnable action) {
        LinearLayout row = row(this);
        pad(row, 14, 11, 11, 11);
        row.setBackground(ripple(this, PANEL, 15, BORDER));
        LinearLayout copy = column(this);
        add(copy, text(this, title, 15, TEXT, MEDIUM));
        gap(copy, 4);
        add(copy, text(this, description, 12, MUTED, REGULAR));
        row.addView(copy, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (action != null) {
            row.addView(new Glyph(this, "next", MUTED), new LinearLayout.LayoutParams(dp(this, 19), dp(this, 19)));
            onClick(row, action);
        }
        return row;
    }

    private boolean notificationsEnabled() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        return manager.areNotificationsEnabled() && manager.getNotificationChannel(RingService.CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private boolean ringingChannelIsUrgent() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        return manager.getNotificationChannel(RingService.CHANNEL).getImportance() >= NotificationManager.IMPORTANCE_HIGH;
    }

    private boolean fullScreenEnabled() {
        return Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager.class).canUseFullScreenIntent();
    }

    private void requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("notificationRequested", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notificationRequested", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
        }
    }

    private void notificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!getPreferences(MODE_PRIVATE).getBoolean("notificationRequested", false) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("notificationRequested", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
                return;
            }
        }
        launchSettings(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID, RingService.CHANNEL));
    }

    private void fullScreenSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            launchSettings(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
        }
    }

    private void schedulingProblem() {
        if (engine.hasExactAccess()) toast("Couldn't schedule this alarm. Try again.");
        else new AlertDialog.Builder(this).setTitle("Allow exact alarms")
                .setMessage("Android requires this access to ring at the scheduled time.")
                .setPositiveButton("Open settings", (dialog, which) -> launchSettings(engine.exactSettings()))
                .setNegativeButton("Cancel", null).show();
    }

    private void launchSettings(Intent intent) {
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException error) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == NOTIFICATION_PERMISSION && draft == null) render();
        if (request == MICROPHONE_PERMISSION && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            startRecording();
        }
    }

    private void updateBackHandler() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (draft != null || tab != 0) {
            if (backCallback == null) {
                backCallback = this::navigateBack;
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
            }
        } else if (backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
    }

    private void navigateBack() {
        if (draft != null) closeEditor();
        else selectTab(0);
    }

    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (draft != null || tab != 0) navigateBack();
        else super.onBackPressed();
    }
}
