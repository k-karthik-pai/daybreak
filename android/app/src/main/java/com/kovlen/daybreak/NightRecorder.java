package com.kovlen.daybreak;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.CopyOnWriteArraySet;

/** Explicitly started from Sleep only. A peak is a sound event, never a sleep diagnosis. */
public final class NightRecorder extends Service {
    private static final long LIMIT = 8 * 60 * 60_000L;
    private static final String STOP = "com.kovlen.daybreak.STOP_LISTENING";
    private static volatile boolean active;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaRecorder recorder;
    private PowerManager.WakeLock wakeLock;
    private File scratch;
    private int loudTicks;
    private int ticks;
    private long nextClip;

    // The service and activity live in the same process. All changes happen on the main thread.
    private static final CopyOnWriteArraySet<Runnable> observers = new CopyOnWriteArraySet<>();
    static boolean active() { return active; }
    static void observe(Runnable listener) { observers.add(listener); }
    static void unobserve(Runnable listener) { observers.remove(listener); }

    private static void setActive(boolean value) {
        if (active == value) return;
        active = value;
        for (Runnable listener : observers) listener.run();
    }

    static File[] clips(Context c) {
        File[] files = c.getNoBackupFilesDir().listFiles((dir, name) -> name.matches("sound-[0-9]+\\.m4a"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return files;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction()) ||
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("night_audio", "Night recording", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, NightRecorder.class)
                .setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class)
                .setAction(SleepLog.BEDTIME), PendingIntent.FLAG_IMMUTABLE);
        startForeground(77, new Notification.Builder(this, "night_audio")
                .setSmallIcon(R.drawable.ic_alarm).setContentTitle("Night microphone is on")
                .setContentText("Saving loud moments on this phone. Tap Stop to end recording.")
                .setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_alarm),
                        "Stop", stop).build()).build());
        wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "daybreak:night");
        wakeLock.acquire(LIMIT + 5000);
        setActive(true);
        scratch = new File(getNoBackupFilesDir(), "current.m4a");
        handler.postDelayed(this::stopSelf, LIMIT);
        startSegment();
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void startSegment() {
        try {
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(16000);
            recorder.setAudioEncodingBitRate(32000);
            recorder.setOutputFile(scratch.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            loudTicks = ticks = 0;
            handler.postDelayed(this::sample, 500);
        } catch (IOException | RuntimeException error) { failed(); }
    }

    private void sample() {
        try {
            if (recorder.getMaxAmplitude() > 3900) loudTicks++;
            if (++ticks < 16) { handler.postDelayed(this::sample, 500); return; }
            recorder.stop();
            recorder.release();
            recorder = null;
            long now = System.currentTimeMillis();
            if (loudTicks >= 2 && now >= nextClip) {
                if (!scratch.renameTo(new File(getNoBackupFilesDir(), "sound-" + now + ".m4a"))) {
                    failed();
                    return;
                }
                nextClip = now + 60_000;
                File[] files = clips(this);
                for (int i = 12; i < files.length; i++) files[i].delete();
            } else scratch.delete();
            startSegment();
        } catch (RuntimeException error) { failed(); }
    }

    private void failed() {
        Toast.makeText(this, "Night recording stopped. Check microphone access and storage.", Toast.LENGTH_LONG).show();
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (recorder != null) {
            try { recorder.stop(); } catch (RuntimeException ignored) {}
            recorder.release();
        }
        if (scratch != null) scratch.delete();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        setActive(false);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
