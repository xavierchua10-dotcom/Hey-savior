package com.savior.assistant;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.provider.Settings;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.*;

/** Listens offline for "Hey Savior" while a notification is showing. */
public class WakeService extends Service implements RecognitionListener {
    static final String PAUSE = "pause", RESUME = "resume", STOP = "stop";
    static volatile boolean running;
    private Model model;
    private SpeechService mic;
    private boolean paused, loading, dead;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if (STOP.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, note("Listening for \"Hey Savior\""), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(1, note("Listening for \"Hey Savior\""));
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        running = true;
        paused = PAUSE.equals(a);
        if (paused) stopMic();
        else if (model != null) startMic();
        else load();
        return START_NOT_STICKY;
    }

    private void load() {
        if (loading) return;
        loading = true;
        StorageService.unpack(this, "model-en-us", "model", m -> {
            loading = false;
            if (dead) { m.close(); return; }
            model = m;
            if (!paused) startMic();
        }, e -> { loading = false; show("Wake word could not start. Open Savior."); });
    }

    private void startMic() {
        if (mic != null || model == null) return;
        try {
            Recognizer r = new Recognizer(model, 16000f, "[\"hey savior\", \"[unk]\"]");
            mic = new SpeechService(r, 16000f);
            mic.startListening(this);
        } catch (Exception e) { show("Microphone is busy. Turn Hey Savior off and on."); }
    }

    private void stopMic() {
        if (mic == null) return;
        mic.stop();
        mic.shutdown();
        mic = null;
    }

    private void heard(String json, String key) {
        try {
            if (paused || mic == null || !new JSONObject(json).optString(key).contains("hey savior")) return;
        } catch (Exception e) { return; }
        paused = true;
        stopMic();
        Intent open = wakeIntent();
        // Android only lets an app pop up from the background with "Display over other apps".
        if (Settings.canDrawOverlays(this)) startActivity(open);
        else show("I heard you. Tap to talk.");
    }

    private Intent wakeIntent() {
        return new Intent(this, MainActivity.class).putExtra("wake", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private Notification note(String text) {
        NotificationManager n = getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("wake", "Hey Savior", NotificationManager.IMPORTANCE_LOW));
        PendingIntent tap = PendingIntent.getActivity(this, 0, wakeIntent(), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent off = PendingIntent.getService(this, 1, new Intent(this, WakeService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "wake")
                .setSmallIcon(R.drawable.icon).setContentTitle("Savior").setContentText(text)
                .setContentIntent(tap).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Turn off", off).build())
                .build();
    }

    private void show(String text) { getSystemService(NotificationManager.class).notify(1, note(text)); }

    @Override public void onPartialResult(String h) { heard(h, "partial"); }
    @Override public void onResult(String h) { heard(h, "text"); }
    @Override public void onFinalResult(String h) { }
    @Override public void onError(Exception e) { stopMic(); show("Stopped listening. Turn Hey Savior off and on."); }
    @Override public void onTimeout() { }

    @Override public void onDestroy() {
        dead = true; running = false;
        stopMic();
        if (model != null) model.close();
        super.onDestroy();
    }
}
