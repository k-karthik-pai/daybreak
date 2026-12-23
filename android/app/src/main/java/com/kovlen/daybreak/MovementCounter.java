package com.kovlen.daybreak;

/** Estimates repetitions using acceleration magnitude in g. No background tracking. */
final class MovementCounter {
    private long last = -2000;
    private long low = -1;
    private boolean armed = true;

    boolean sample(Alarm.Mission kind, double gravity, long now) {
        if (kind == Alarm.Mission.SQUAT) {
            if (gravity < .86 && low == -1) low = now;
            if (low == -1) return false;
            if (now - low > 4000) { low = -1; return false; }
            if (gravity > 1.14 && now - low >= 350 && now - last > 1100) {
                last = now;
                low = -1;
                return true;
            }
            return false;
        }
        boolean shake = kind == Alarm.Mission.SHAKE;
        if (gravity < (shake ? 1.30 : 1.02)) armed = true;
        if (!armed || gravity <= (shake ? 1.83 : 1.18) || now - last <= (shake ? 260 : 320)) return false;
        last = now;
        armed = false;
        return true;
    }
}
