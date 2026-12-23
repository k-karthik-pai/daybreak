package com.kovlen.daybreak;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.io.IOException;

public final class RingService extends Service {
    static final String CHANNEL = "alarm_ringing";
    private static final int NOTIFICATION_ID = 11;
    private static final AudioAttributes ALARM_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AlarmEngine engine;
    private MediaPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private AudioFocusRequest audioFocus;
    private String ringKey;
    private TextToSpeech speech;
    private boolean ready;
    private boolean boosted;
    private int announced = -1;
    private long started;
    private boolean gradual;
    private final Runnable refresh = this::refresh;

    @Override public void onCreate() {
        super.onCreate();
        engine = new AlarmEngine(this);
        createChannel(this);
        PowerManager power = getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "daybreak:ring");
        wakeLock.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        refresh();
        return START_STICKY;
    }

    private void refresh() {
        handler.removeCallbacks(refresh);
        AlarmEngine.Ring ring = engine.current();
        if (ring == null) {
            if (ringKey == null) startForeground(NOTIFICATION_ID, notification(null));
            stopSelf();
            return;
        }
        if (!ring.key().equals(ringKey)) {
            stopOutput();
            if (NightRecorder.active()) stopService(new Intent(this, NightRecorder.class));
            ringKey = ring.key();
            startForeground(NOTIFICATION_ID, notification(ring));
            wakeLock.acquire(AlarmEngine.RING_LIMIT + 5000L);
            audioFocus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(ALARM_AUDIO).build();
            getSystemService(AudioManager.class).requestAudioFocus(audioFocus);
            started = ring.started;
            gradual = ring.alarm.gradual;
            boosted = false;
            announced = -1;
            if (ring.alarm.announce) startSpeech();
            play(ring.alarm.sound);
            if (ring.alarm.vibrate) vibrate();
        }
        long elapsed = Math.max(0, System.currentTimeMillis() - started);
        if (!boosted && ring.alarm.escalate && elapsed >= 40_000) {
            boosted = true;
            if (player != null) player.release();
            play(3);
        }
        int minute = (int) (elapsed / 60_000);
        if (ready && speech != null && minute != announced) {
            announced = minute;
            speech.speak(Ui.time(this, System.currentTimeMillis()) + ". " + ring.alarm.name(),
                    TextToSpeech.QUEUE_FLUSH, null, "daybreak");
        }
        adjustVolume();
        handler.postDelayed(refresh, Math.max(100, Math.min(1_000, AlarmEngine.RING_LIMIT - elapsed)));
    }

    private void adjustVolume() {
        if (player == null) return;
        float volume = gradual ? Math.min(1f, .12f + .88f * Math.max(0, System.currentTimeMillis() - started) / 30_000f) : 1f;
        if (ready && speech != null && speech.isSpeaking()) volume *= .3f;
        player.setVolume(volume, volume);
    }

    private void startSpeech() {
        speech = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || speech == null || speech.getVoices() == null) return;
            for (Voice voice : speech.getVoices()) {
                if (!voice.isNetworkConnectionRequired() && voice.getLocale().getLanguage().equals(java.util.Locale.getDefault().getLanguage())
                        && speech.setVoice(voice) == TextToSpeech.SUCCESS) {
                    speech.setAudioAttributes(ALARM_AUDIO);
                    ready = true;
                    break;
                }
            }
        });
    }

    private Notification notification(AlarmEngine.Ring ring) {
        Intent open = new Intent(this, RingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent screen = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_alarm).setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_ALARM).setContentIntent(screen).setOnlyAlertOnce(true)
                .setContentTitle(ring == null ? getString(R.string.app_name) : ring.alarm.name())
                .setContentText("Open Daybreak to dismiss the alarm.");
        if (ring != null) builder.setFullScreenIntent(screen, true);
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }

    static void createChannel(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Ringing alarms", NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null, null);
        channel.setDescription("Shows the alarm screen when an alarm goes off");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        notifications.createNotificationChannel(channel);
    }

    static Uri soundUri(Context context, int sound) {
        // Keep the stored device-alarm index stable when appending new sounds.
        int[] sounds = {R.raw.first_light, R.raw.pulse, R.raw.chimes, R.raw.ember, 0, R.raw.daylight, R.raw.signal};
        if (sounds[sound] == 0) {
            Uri actual = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM);
            if (actual != null) return actual;
            sound = 0;
        }
        return Uri.parse("android.resource://" + context.getPackageName() + "/" + sounds[sound]);
    }

    private void play(int sound) {
        player = new MediaPlayer();
        player.setAudioAttributes(ALARM_AUDIO);
        player.setLooping(true);
        try {
            player.setDataSource(this, soundUri(this, sound));
            player.setOnPreparedListener(ready -> {
                if (player == ready) { adjustVolume(); ready.start(); }
            });
            player.setOnErrorListener((failed, what, extra) -> {
                if (failed == player) recoverAudio(sound, null);
                return true;
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            recoverAudio(sound, error);
        }
    }

    private void recoverAudio(int sound, Exception error) {
        if (error != null) Log.w("Daybreak", "Alarm audio could not be started", error);
        if (player != null) player.release();
        player = null;
        if (sound != 0) play(0);
    }

    @SuppressWarnings("deprecation")
    private void vibrate() {
        vibrator = Build.VERSION.SDK_INT >= 31
                ? getSystemService(VibratorManager.class).getDefaultVibrator() : getSystemService(Vibrator.class);
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 500, 300, 500, 1000}, 0), ALARM_AUDIO);
        }
    }

    private void stopOutput() {
        if (speech != null) { speech.stop(); speech.shutdown(); }
        ready = false;
        speech = null;
        if (player != null) player.release();
        player = null;
        if (vibrator != null) vibrator.cancel();
        vibrator = null;
        if (audioFocus != null) getSystemService(AudioManager.class).abandonAudioFocusRequest(audioFocus);
        audioFocus = null;
        if (wakeLock.isHeld()) wakeLock.release();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(refresh);
        stopOutput();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
