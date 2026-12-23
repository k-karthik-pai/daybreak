package com.kovlen.daybreak;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class AlarmReceiver extends BroadcastReceiver {
    static final String RECOVER = "com.kovlen.daybreak.RECOVER";

    @Override public void onReceive(Context context, Intent intent) {
        AlarmEngine engine = new AlarmEngine(context);
        String action = intent.getAction();
        if (AlarmEngine.FIRE.equals(action)) {
            engine.fire(intent.getStringExtra("id"), intent.getBooleanExtra("snooze", false), intent.getLongExtra("time", 0));
        } else if (CheckIn.PROMPT.equals(action) || CheckIn.CONFIRM.equals(action)) {
            engine.check(intent.getStringExtra("id"), intent.getLongExtra("start", 0), CheckIn.CONFIRM.equals(action));
        } else if (SleepLog.BEDTIME.equals(action)) {
            SleepLog.remind(context);
        } else if (RECOVER.equals(action)) {
            if (engine.current() != null) engine.startRinging();
        } else {
            engine.restore(Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action));
        }
    }
}
