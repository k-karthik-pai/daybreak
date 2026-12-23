package com.kovlen.daybreak;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

final class Alarm {
    enum Mission {
        TAP("Tap to dismiss", "Stop the alarm with one tap."),
        MATH("Math", "Solve arithmetic problems."),
        SHAKE("Shake", "Shake your phone to make progress."),
        WALK("Walk", "Get out of bed and walk with your phone."),
        SQUAT("Squats", "Lower and rise with your phone at your chest."),
        MEMORY("Memory", "Remember the highlighted tiles."),
        TYPE("Typing", "Type a short phrase exactly."),
        HUNT("Color hunt", "Find a household item in the requested color."),
        HABIT("Habit", "Finish a small morning habit and track your streak."),
        BARCODE("Barcode", "Scan a saved barcode or QR code."),
        PHOTO("Photo", "Retake a photo of the same spot.");

        final String title;
        final String description;

        Mission(String title, String description) {
            this.title = title;
            this.description = description;
        }
    }

    static final String[] SOUNDS = {"First light", "Pulse", "Chimes", "Ember", "Device alarm"};
    static final int[] SHAKE_COUNTS = {12, 22, 36};
    static final String[] LEVELS = {"Easy", "Medium", "Hard"};

    final String id;
    int hour = 7;
    int minute;
    int days;
    boolean enabled = true;
    String label = "";
    Mission mission = Mission.MATH;
    int difficulty;
    int sound;
    boolean vibrate = true;
    int snoozeMinutes = 5;
    static final int MAX_MISSIONS = 5;
    static final long CHECK_WINDOW = 100_000L;
    final List<Mission> more = new ArrayList<>();
    String barcode = "";
    String photo = "";
    String phrase = "";
    String habit = "Drink a glass of water";
    int checkMinutes;
    long checkStart;
    boolean protect;
    boolean gradual;
    boolean announce;
    boolean escalate;
    long skipAt;
    long napAt;
    long next;
    long snoozeAt;
    int snoozes;
    boolean test;

    Alarm() {
        this(UUID.randomUUID().toString());
    }

    private Alarm(String id) {
        this.id = id;
    }

    String name() {
        return label.trim().isEmpty() ? "Alarm" : label;
    }

    long nextAfter(long after, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(after).atZone(zone).toLocalDate();
        for (int offset = 0; offset <= 7; offset++) {
            LocalDate day = today.plusDays(offset);
            int bit = 1 << (day.getDayOfWeek().getValue() - 1);
            if (days != 0 && (days & bit) == 0) continue;
            ZonedDateTime candidate = day.atTime(hour, minute).atZone(zone);
            long time = candidate.toInstant().toEpochMilli();
            if (time > after) return time;
        }
        throw new IllegalStateException("No occurrence for alarm " + id);
    }

    long upcoming() {
        if (snoozeAt == 0) return next;
        return next == 0 ? snoozeAt : Math.min(next, snoozeAt);
    }

    List<Mission> routine() {
        List<Mission> all = new ArrayList<>();
        all.add(mission);
        all.addAll(more);
        return all;
    }

    boolean append(Mission kind) {
        if (routine().size() >= MAX_MISSIONS || routine().contains(kind)) return false;
        more.add(kind);
        return true;
    }

    String referenceFor(Mission kind) {
        return kind == Mission.PHOTO ? photo : barcode;
    }

    Mission missingReference() {
        for (Mission kind : routine()) {
            if ((kind == Mission.BARCODE || kind == Mission.PHOTO) && referenceFor(kind).isEmpty()) return kind;
        }
        return null;
    }

    boolean locked(long now) {
        long nextTime = upcoming();
        return checkStart != 0 || (protect && nextTime > now && nextTime - now <= 900_000);
    }

    void startCheck(long now) {
        checkStart = now + checkMinutes * 60_000L;
        snoozeAt = checkStart + CHECK_WINDOW;
    }

    boolean canConfirm(long now) {
        return checkStart > 0 && now >= checkStart && now < snoozeAt;
    }

    int target(Mission kind) {
        switch (kind) {
            case WALK: return new int[]{10, 20, 40}[difficulty];
            case SQUAT: return new int[]{3, 5, 10}[difficulty];
            default: return SHAKE_COUNTS[difficulty];
        }
    }

    String detail() {
        if (!more.isEmpty()) return LEVELS[difficulty] + " · Entire routine";
        switch (mission) {
            case MATH: return (difficulty + 2) + " problems · " + LEVELS[difficulty];
            case WALK: return target(mission) + " steps";
            case SQUAT: return target(mission) + " squats";
            case SHAKE: return SHAKE_COUNTS[difficulty] + " shakes";
            case MEMORY: return (difficulty + 3) + " tiles";
            case TYPE: return LEVELS[difficulty];
            default: return mission.description;
        }
    }

    Alarm copy() {
        return fromJson(toJson());
    }

    JSONObject toJson() {
        try {
            JSONArray sequence = new JSONArray();
            for (Mission m : more) sequence.put(m.name());
            return new JSONObject().put("id", id).put("hour", hour).put("minute", minute)
                    .put("days", days).put("enabled", enabled).put("label", label)
                    .put("mission", mission.name()).put("difficulty", difficulty).put("sound", sound)
                    .put("vibrate", vibrate).put("snoozeMinutes", snoozeMinutes).put("more", sequence)
                    .put("barcode", barcode).put("photo", photo).put("phrase", phrase).put("habit", habit)
                    .put("protect", protect).put("checkMinutes", checkMinutes).put("checkStart", checkStart)
                    .put("gradual", gradual).put("announce", announce).put("escalate", escalate)
                    .put("skipAt", skipAt).put("napAt", napAt)
                    .put("next", next).put("snoozeAt", snoozeAt).put("snoozes", snoozes).put("test", test);
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    static Alarm fromJson(JSONObject json) {
        Alarm alarm = new Alarm(json.optString("id"));
        alarm.hour = json.optInt("hour", 7);
        alarm.minute = json.optInt("minute");
        alarm.days = json.optInt("days") & 127;
        alarm.enabled = json.optBoolean("enabled", true);
        alarm.label = json.optString("label");
        try {
            alarm.mission = Mission.valueOf(json.optString("mission", "MATH"));
        } catch (IllegalArgumentException ignored) {
            alarm.mission = Mission.MATH;
        }
        alarm.difficulty = Math.max(0, Math.min(2, json.optInt("difficulty")));
        alarm.sound = Math.max(0, Math.min(SOUNDS.length - 1, json.optInt("sound")));
        alarm.vibrate = json.optBoolean("vibrate", true);
        alarm.snoozeMinutes = json.optInt("snoozeMinutes", 5);
        JSONArray sequence = json.optJSONArray("more");
        if (sequence != null) {
            for (int i = 0; i < sequence.length(); i++) {
                try { alarm.append(Mission.valueOf(sequence.optString(i))); }
                catch (IllegalArgumentException ignored) { /* Newer version's mission */ }
            }
        }
        alarm.barcode = json.optString("barcode");
        alarm.photo = json.optString("photo");
        alarm.phrase = json.optString("phrase");
        alarm.habit = json.optString("habit", alarm.habit);
        alarm.protect = json.optBoolean("protect");
        alarm.gradual = json.optBoolean("gradual");
        alarm.announce = json.optBoolean("announce");
        alarm.escalate = json.optBoolean("escalate");
        alarm.checkMinutes = json.optInt("checkMinutes");
        alarm.checkStart = json.optLong("checkStart");
        alarm.skipAt = json.optLong("skipAt");
        alarm.napAt = json.optLong("napAt");
        alarm.next = json.optLong("next");
        alarm.snoozeAt = json.optLong("snoozeAt");
        alarm.snoozes = json.optInt("snoozes");
        alarm.test = json.optBoolean("test");
        return alarm;
    }
}
