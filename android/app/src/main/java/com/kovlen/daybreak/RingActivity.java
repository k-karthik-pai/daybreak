package com.kovlen.daybreak;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.kovlen.daybreak.Ui.*;

public final class RingActivity extends Activity implements SensorEventListener {
    private static final String PREVIEW = "preview";
    private static final int SCAN = 31;
    private static final String[] PHRASES = {
            "Today starts with a deep breath", "Open the curtains and let the light in",
            "One small step makes the morning easier", "A steady start is better than a hurried one",
            "Put your feet on the floor and reach for the day", "Make time for the things that matter in the morning"
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Runnable checkRing = this::checkRing;
    private final Runnable hidePattern = this::hidePattern;
    private SensorManager sensors;
    private AlarmEngine engine;
    private AlarmEngine.Ring ring;
    private Alarm alarm;
    private boolean preview;
    private boolean fallback;
    private int stage;
    private int color;
    private long deadline;
    private int extensions;
    private TextView countdown;
    private final Runnable ticker = this::tick;
    private MovementCounter counter;
    private int completed;
    private String challenge = "";
    private int answer;
    private int pattern;
    private int selected;
    private boolean showingPattern;
    private boolean solved;
    private TextView progressText;
    private TextView hint;
    private ProgressBar progress;
    private EditText input;

    static void preview(Context context, Alarm alarm) {
        context.startActivity(new Intent(context, RingActivity.class).putExtra(PREVIEW, alarm.toJson().toString()));
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        setVolumeControlStream(AudioManager.STREAM_ALARM);
        sensors = getSystemService(SensorManager.class);
        engine = new AlarmEngine(this);
        load(getIntent(), saved);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String previousKey = ring == null ? "" : ring.key();
        if (!intent.hasExtra(PREVIEW)) {
            AlarmEngine.Ring current = engine.current();
            if (!preview && current != null && current.key().equals(previousKey)) return;
        }
        load(intent, null);
        registerShake();
    }

    private void load(Intent intent, Bundle saved) {
        preview = intent.hasExtra(PREVIEW);
        if (preview) {
            try {
                alarm = Alarm.fromJson(new JSONObject(intent.getStringExtra(PREVIEW)));
                ring = null;
            } catch (JSONException error) {
                finish();
                return;
            }
        } else {
            ring = engine.current();
            if (ring == null) {
                finish();
                return;
            }
            alarm = ring.alarm;
        }
        stage = 0;
        reset();
        if (saved != null && (preview || ring.key().equals(saved.getString("key")))) {
            color = saved.getInt("color");
            deadline = saved.getLong("deadline");
            extensions = saved.getInt("extensions");
            stage = Math.min(alarm.more.size(), saved.getInt("stage"));
            fallback = saved.getBoolean("fallback");
            completed = saved.getInt("completed");
            answer = saved.getInt("answer");
            challenge = saved.getString("challenge", "");
            pattern = saved.getInt("pattern");
            selected = saved.getInt("selected");
            showingPattern = saved.getBoolean("showingPattern");
            solved = saved.getBoolean("solved");
        }
        render();
        if (saved != null && input != null) input.setText(saved.getString("input", ""));
    }

    private void reset() {
        deadline = 0;
        extensions = 0;
        fallback = false;
        completed = 0;
        challenge = "";
        pattern = 0;
        selected = 0;
        showingPattern = false;
        solved = false;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (ring != null) state.putString("key", ring.key());
        state.putInt("stage", stage);
        state.putInt("color", color);
        state.putLong("deadline", deadline);
        state.putInt("extensions", extensions);
        state.putBoolean("fallback", fallback);
        state.putInt("completed", completed);
        state.putInt("answer", answer);
        state.putString("challenge", challenge);
        state.putInt("pattern", pattern);
        state.putInt("selected", selected);
        state.putBoolean("showingPattern", showingPattern);
        state.putBoolean("solved", solved);
        if (input != null) state.putString("input", input.getText().toString());
        super.onSaveInstanceState(state);
    }

    @Override protected void onResume() {
        super.onResume();
        registerShake();
        if (showingPattern) schedulePatternHide();
        if (countdown != null) tick();
        if (!preview) checkRing();
    }

    @Override protected void onPause() {
        sensors.unregisterListener(this);
        handler.removeCallbacks(checkRing);
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(hidePattern);
        super.onPause();
    }

    private void checkRing() {
        AlarmEngine.Ring active = engine.current();
        if (active == null) {
            finish();
            return;
        }
        if (ring == null || !active.key().equals(ring.key())) {
            ring = active;
            alarm = active.alarm;
            stage = 0;
            reset();
            render();
            registerShake();
        }
        handler.postDelayed(checkRing, 750);
    }

    private Alarm.Mission currentMission() {
        return fallback ? Alarm.Mission.MATH : alarm.routine().get(stage);
    }

    private void render() {
        handler.removeCallbacks(hidePattern);
        handler.removeCallbacks(ticker);
        countdown = null;
        input = null;
        hint = null;
        progress = null;
        LinearLayout root = column(this);
        LinearLayout body = scroll(root);
        pad(body, 22, 17, 22, 21);
        FrameLayout hero = artwork(this);
        LinearLayout header = column(this);
        pad(header, 19, 18, 17, 18);
        add(header, caption(this, (preview ? "PRACTICE" : "WAKE UP") + "   /   " + (stage + 1) + " OF " + alarm.routine().size(), AMBER));
        gap(header, 9);
        add(header, text(this, preview ? currentMission().title : time(this, ring.scheduled), preview ? 30 : 44, TEXT, LIGHT));
        gap(header, 6);
        add(header, text(this, preview ? currentMission().description : alarm.name(), 14, 0xfff1d8c6, REGULAR));
        hero.setMinimumHeight(dp(this, 138));
        hero.addView(header, new FrameLayout.LayoutParams(FILL, WRAP));
        add(body, hero);
        gap(body, 18);
        LinearLayout card = column(this);
        card.setBackground(shape(this, PANEL, 21, BORDER));
        pad(card, 16, 17, 16, 17);
        add(body, card);

        if (solved) {
            add(card, text(this, "Mission complete", 24, TEXT, MEDIUM));
            gap(card, 12);
            add(card, button(this, "Done", true, this::finish));
        } else {
            showMission(card);
        }

        if (!preview && ring.canSnooze()) {
            LinearLayout footer = column(this);
            pad(footer, 22, 7, 22, 9);
            String left = alarm.snoozeLimit == 0 ? "" : " · " + (alarm.snoozeLimit - alarm.snoozes) + " left";
            add(footer, button(this, "Snooze " + alarm.snoozeMinutes + " min" + left, false, () -> finishAlarm(true)));
            add(root, footer);
        }
        root.setFocusableInTouchMode(true);
        install(this, root);
        root.requestFocus();
    }

    private void showMission(LinearLayout card) {
        switch (currentMission()) {
            case HUNT:
                hunt(card);
                break;
            case HABIT:
                title(card, alarm.habit, "Take a moment, then mark your habit complete.");
                add(card, button(this, "Habit complete", true, this::complete));
                break;
            case TAP:
                title(card, "Time to get up", "");
                add(card, button(this, "Dismiss alarm", true, this::complete));
                break;
            case MATH:
                math(card);
                break;
            case WALK:
            case SQUAT:
            case SHAKE:
                shake(card);
                break;
            case MEMORY:
                memory(card);
                break;
            case TYPE:
                typing(card);
                break;
            case PHOTO:
            case BARCODE:
                scan(card);
                break;
        }
    }

    private void title(LinearLayout card, String title, String subtitle) {
        add(card, text(this, title, 24, TEXT, MEDIUM));
        if (!subtitle.isEmpty()) {
            gap(card, 6);
            add(card, text(this, subtitle, 14, MUTED, REGULAR));
        }
        gap(card, 14);
    }

    private void math(LinearLayout card) {
        int difficulty = fallback ? Math.max(1, alarm.difficulty) : alarm.difficulty;
        int total = fallback ? difficulty + 2 : alarm.target(Alarm.Mission.MATH);
        if (challenge.isEmpty()) newProblem(difficulty);
        title(card, "Solve the problem", "Problem " + (completed + 1) + " of " + total);
        TextView equation = text(this, challenge, 36, AMBER, LIGHT);
        add(card, equation);
        gap(card, 13);
        entry(card, "Answer", InputType.TYPE_CLASS_NUMBER);
        submit(card, () -> {
            if (!Integer.toString(answer).equals(input.getText().toString().trim())) {
                hint.setText(R.string.try_again);
                input.selectAll();
                return;
            }
            completed++;
            if (completed == total) complete();
            else {
                newProblem(difficulty);
                render();
            }
        });
    }

    private void newProblem(int difficulty) {
        int a;
        int b;
        if (difficulty == 2) {
            a = 4 + random.nextInt(15);
            b = 3 + random.nextInt(12);
            int c = 2 + random.nextInt(19);
            answer = a * b + c;
            challenge = a + " × " + b + " + " + c;
        } else {
            int range = difficulty == 0 ? 9 : 39;
            a = 1 + random.nextInt(range);
            b = 1 + random.nextInt(range);
            answer = a + b;
            challenge = a + " + " + b;
        }
    }

    private void typing(LinearLayout card) {
        if (challenge.isEmpty()) challenge = !alarm.phrase.isEmpty() ? alarm.phrase : PHRASES[alarm.difficulty * 2 + random.nextInt(2)];
        int total = alarm.target(Alarm.Mission.TYPE);
        title(card, "Type the phrase", total == 1 ? "Match the words and capitalization."
                : "Phrase " + (completed + 1) + " of " + total);
        TextView phrase = text(this, challenge, 21, AMBER, MEDIUM);
        pad(phrase, 12, 11, 12, 11);
        phrase.setBackground(shape(this, 0xff332a23, 12, Color.TRANSPARENT));
        add(card, phrase);
        gap(card, 11);
        entry(card, "Enter the phrase", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        submit(card, () -> {
            if (!challenge.equals(input.getText().toString().trim())) {
                hint.setText(R.string.bad_phrase);
                return;
            }
            if (++completed >= total) complete();
            else {
                challenge = "";
                render();
            }
        });
    }

    private void entry(LinearLayout card, String label, int type) {
        input = new EditText(this);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setHint(label);
        input.setTextSize(16);
        input.setSingleLine();
        input.setInputType(type);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        input.setContentDescription(label);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setBackground(shape(this, BG, 12, BORDER));
        pad(input, 13, 11, 13, 11);
        add(card, input);
    }

    private void submit(LinearLayout card, Runnable action) {
        gap(card, 7);
        hint = text(this, "", 13, RED, MEDIUM);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(card, hint);
        gap(card, 5);
        add(card, button(this, "Check answer", true, action));
        input.setOnEditorActionListener((view, id, event) -> {
            action.run();
            return true;
        });
    }

    private void shake(LinearLayout card) {
        Alarm.Mission kind = currentMission();
        int target = alarm.target(kind);
        boolean available = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        title(card, kind.title, available ? kind.description : "This phone has no accelerometer.");
        progressText = text(this, completed + " / " + target, 31, AMBER, MEDIUM);
        progressText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(card, progressText);
        gap(card, 9);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(target);
        progress.setProgress(completed);
        add(card, progress);
        addFallback(card);
    }

    private void registerShake() {
        sensors.unregisterListener(this);
        counter = new MovementCounter();
        if (alarm == null || solved || progress == null) return;
        Sensor accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer != null) sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        float[] v = event.values;
        double acceleration = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (solved || progress == null || !counter.sample(currentMission(),
                acceleration / SensorManager.GRAVITY_EARTH, SystemClock.elapsedRealtime())) return;
        int target = alarm.target(currentMission());
        completed++;
        progressText.setText(getString(R.string.progress, completed, target));
        progress.setProgress(completed);
        if (completed >= target) complete();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void memory(LinearLayout card) {
        if (pattern == 0) newPattern();
        title(card, "Remember the tiles", showingPattern ? "Watch the highlighted tiles." : "Tap the tiles that were highlighted.");
        for (int y = 0; y < 3; y++) {
            LinearLayout row = row(this);
            for (int x = 0; x < 3; x++) {
                int index = y * 3 + x;
                int bit = 1 << index;
                boolean highlighted = showingPattern ? (pattern & bit) != 0 : (selected & bit) != 0;
                TextView tile = button(this, highlighted ? "●" : "", highlighted, () -> selectTile(bit));
                tile.setContentDescription("Tile " + (index + 1) + (highlighted ? ", highlighted" : ""));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(this, 49), 1);
                lp.setMargins(dp(this, 3), dp(this, 3), dp(this, 3), dp(this, 3));
                row.addView(tile, lp);
            }
            add(card, row);
        }
        if (showingPattern) schedulePatternHide();
    }

    private void selectTile(int bit) {
        if (showingPattern) return;
        if ((pattern & bit) == 0) {
            Toast.makeText(this, "Try a new pattern.", Toast.LENGTH_SHORT).show();
            newPattern();
        } else {
            selected |= bit;
            if (selected == pattern) {
                complete();
                return;
            }
        }
        render();
    }

    private void newPattern() {
        List<Integer> tiles = new ArrayList<>();
        for (int i = 0; i < 9; i++) tiles.add(i);
        Collections.shuffle(tiles, random);
        pattern = 0;
        selected = 0;
        showingPattern = true;
        for (int i = 0; i < alarm.target(Alarm.Mission.MEMORY); i++) pattern |= 1 << tiles.get(i);
    }

    private void schedulePatternHide() {
        handler.removeCallbacks(hidePattern);
        handler.postDelayed(hidePattern, 2500);
    }

    private void hidePattern() {
        showingPattern = false;
        render();
    }

    private void shuffleColor() {
        color = deadline == 0 ? random.nextInt(4) : (color + 1 + random.nextInt(3)) % 4;
        deadline = SystemClock.elapsedRealtime() + 60_000;
        extensions = 0;
    }

    private void tick() {
        handler.removeCallbacks(ticker);
        if (countdown == null) return;
        long left = deadline - SystemClock.elapsedRealtime();
        if (left <= 0) { shuffleColor(); render(); return; }
        int seconds = (int) ((left + 999) / 1000);
        countdown.setText(getResources().getQuantityString(R.plurals.hunt_left, seconds, seconds));
        handler.postDelayed(ticker, 500);
    }

    private void hunt(LinearLayout card) {
        if (deadline == 0) shuffleColor();
        title(card, "Find something " + ColorHunt.COLORS[color], "Fill the camera frame with the color.");
        countdown = text(this, "", 18, AMBER, MEDIUM);
        add(card, countdown);
        gap(card, 12);
        add(card, button(this, "Check item", true, () -> startActivityForResult(
                ScanActivity.intent(this, alarm, Alarm.Mission.HUNT, false).putExtra("hunt", color), SCAN)));
        gap(card, 10);
        add(card, button(this, "Shuffle color", false, () -> { shuffleColor(); render(); }));
        if (extensions < 5) {
            gap(card, 10);
            add(card, button(this, "+10 seconds", false, () -> { extensions++; deadline += 10_000; render(); }));
        }
        addFallback(card);
        handler.post(ticker);
    }

    private void scan(LinearLayout card) {
        boolean photo = currentMission() == Alarm.Mission.PHOTO;
        title(card, photo ? "Find your spot" : "Find your barcode", photo
                ? "Frame the same scene you saved for this alarm." : "Scan the barcode or QR code saved for this alarm.");
        add(card, button(this, photo ? "Open camera" : "Scan code", true,
                () -> startActivityForResult(ScanActivity.intent(this, alarm, currentMission(), false), SCAN)));
        addFallback(card);
    }

    private void addFallback(LinearLayout card) {
        gap(card, 10);
        add(card, button(this, "Use math instead", false, () -> new AlertDialog.Builder(this)
                .setTitle("Switch to math?").setMessage("Solve three or more problems to finish this alarm.")
                .setNegativeButton("Cancel", null).setPositiveButton("Switch", (dialog, which) -> {
                    fallback = true;
                    completed = 0;
                    challenge = "";
                    render();
                    registerShake();
                }).show()));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SCAN || result != RESULT_OK) return;
        if (currentMission() == Alarm.Mission.HUNT && SystemClock.elapsedRealtime() >= deadline) {
            shuffleColor();
            render();
            return;
        }
        complete();
    }

    private void complete() {
        if (input != null) {
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
        sensors.unregisterListener(this);
        if (stage < alarm.more.size()) {
            stage++;
            reset();
            render();
            registerShake();
        } else if (preview) {
            solved = true;
            render();
        } else finishAlarm(false);
    }

    private void finishAlarm(boolean snooze) {
        if (!engine.finish(ring, snooze)) {
            Toast.makeText(this, snooze ? "Snooze could not be scheduled." : "The alarm has already changed.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!snooze && alarm.checkMinutes > 0) {
            Toast.makeText(this, "Confirm you’re awake in " + alarm.checkMinutes + " min.", Toast.LENGTH_LONG).show();
        }
        AlarmEngine.Ring next = engine.current();
        if (next == null) finish();
        else { load(getIntent(), null); registerShake(); }
    }

    private void navigateBack() {
        if (preview) finish();
        else moveTaskToBack(true);
    }

    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() {
        navigateBack();
    }
}
