package com.piw.tts;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import androidx.core.app.NotificationCompat;

import io.github.jwdeveloper.tiktok.client.TikTokLive;

import java.lang.reflect.Method;
import java.util.Locale;

public class LiveReaderService extends Service
        implements TextToSpeech.OnInitListener {

    public static final String ACTION_START = "PIW_START";
    public static final String ACTION_STOP = "PIW_STOP";
    public static final String ACTION_TEST = "PIW_TEST";

    private static final int NOTIF = 77;
    private static final String CHANNEL = "piw_tts";

    private TextToSpeech tts;
    private Object client;

    private boolean ready = false;
    private boolean testPending = false;
    private boolean testing = false;

    private long lastSpoken = 0;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();

        createChannel();

        tts = new TextToSpeech(this, this);

        if (Build.VERSION.SDK_INT >= 26) {
            startForeground(
                    NOTIF,
                    notification("PIW TTS siap")
            );
        }
    }

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId
    ) {

        String action =
                intent == null ? "" : intent.getAction();

        if (ACTION_START.equals(action)) {

            startForeground(
                    NOTIF,
                    notification("Menghubungkan ke TikTok LIVE...")
            );

            connect();

        } else if (ACTION_STOP.equals(action)) {

            stopReader();

        } else if (ACTION_TEST.equals(action)) {

            testing = true;
            testPending = true;

            if (Build.VERSION.SDK_INT >= 26) {
                startForeground(
                        NOTIF,
                        notification("Menyiapkan tes suara...")
                );
            }

            if (ready) {
                runTest();
            }
        }

        return START_NOT_STICKY;
    }

    private void connect() {

        SharedPreferences prefs =
                getSharedPreferences("piw", MODE_PRIVATE);

        String username =
                prefs.getString("username", "").trim();

        if (username.startsWith("@")) {
            username = username.substring(1);
        }

        if (username.isEmpty()) {
            updateNotification("Masukkan username TikTok");
            return;
        }

        final String user = username;

        try {

            client = TikTokLive.newClient(user)

                    .onConnected((liveClient, event) -> {
                        updateNotification(
                                "Terhubung ke @" + user
                        );
                    })

                    .onError((liveClient, event) -> {
                        updateNotification(
                                "Gangguan koneksi TikTok LIVE"
                        );
                    })

                    .onComment((liveClient, event) -> {

                        String name =
                                event.getUser().getName();

                        String comment =
                                event.getText();

                        if (!blocked(comment)) {
                            speak(name + " berkata, " + comment);
                        }
                    })

                    .onGift((liveClient, event) -> {

                        String name =
                                event.getUser().getProfileName();

                        String gift =
                                event.getGift().getName();

                        speak(
                                name + " mengirim gift " + gift
                        );
                    })

                    .onFollow((liveClient, event) -> {

                        String name =
                                event.getUser().getProfileName();

                        String phrase =
                                prefs.getString(
                                        "follow",
                                        "Terima kasih sudah follow!"
                                );

                        speak(name + ". " + phrase);
                    })

                    .onJoin((liveClient, event) -> {

                        String name =
                                event.getUser().getProfileName();

                        String phrase =
                                prefs.getString(
                                        "join",
                                        "Selamat datang di live!"
                                );

                        speak(name + ". " + phrase);
                    })

                    .buildAndConnect();

        } catch (Throwable error) {

            updateNotification(
                    "Gagal koneksi: " +
                    error.getClass().getSimpleName()
            );
        }
    }

    private boolean blocked(String text) {

        SharedPreferences prefs =
                getSharedPreferences("piw", MODE_PRIVATE);

        String words =
                prefs.getString("blocked", "");

        String lower =
                text.toLowerCase(Locale.ROOT);

        for (String word : words.split(",")) {

            String blockedWord =
                    word.trim().toLowerCase(Locale.ROOT);

            if (!blockedWord.isEmpty()
                    && lower.contains(blockedWord)) {
                return true;
            }
        }

        return false;
    }

    private void speak(String text) {

        handler.post(() -> {

            if (!ready || tts == null || testing) {
                return;
            }

            SharedPreferences prefs =
                    getSharedPreferences("piw", MODE_PRIVATE);

            int delay =
                    prefs.getInt("delay", 1);

            long wait = Math.max(
                    0,
                    delay * 1000L -
                    (System.currentTimeMillis() - lastSpoken)
            );

            handler.postDelayed(() -> {

                if (!ready || testing) {
                    return;
                }

                float speed =
                        prefs.getInt("speed", 100) / 100f;

                float volume =
                        prefs.getInt("volume", 100) / 100f;

                tts.setSpeechRate(speed);

                Bundle params = new Bundle();

                params.putFloat(
                        TextToSpeech.Engine.KEY_PARAM_VOLUME,
                        volume
                );

                tts.speak(
                        text,
                        TextToSpeech.QUEUE_ADD,
                        params,
                        "piw-" + System.nanoTime()
                );

                lastSpoken =
                        System.currentTimeMillis();

            }, wait);
        });
    }

    private void runTest() {

        if (!ready || tts == null || !testPending) {
            return;
        }

        testPending = false;

        SharedPreferences prefs =
                getSharedPreferences("piw", MODE_PRIVATE);

        tts.setSpeechRate(
                prefs.getInt("speed", 100) / 100f
        );

        Bundle params = new Bundle();

        params.putFloat(
                TextToSpeech.Engine.KEY_PARAM_VOLUME,
                prefs.getInt("volume", 100) / 100f
        );

        tts.speak(
                "Halo, ini tes suara PIW TTS.",
                TextToSpeech.QUEUE_FLUSH,
                params,
                "piw-test"
        );
    }

    @Override
    public void onInit(int status) {

        if (status != TextToSpeech.SUCCESS) {
            updateNotification("Mesin suara gagal dimulai");
            return;
        }

        ready = true;

        int languageResult =
                tts.setLanguage(new Locale("id", "ID"));

        if (languageResult ==
                TextToSpeech.LANG_MISSING_DATA ||
                languageResult ==
                TextToSpeech.LANG_NOT_SUPPORTED) {

            tts.setLanguage(Locale.getDefault());
        }

        tts.setOnUtteranceProgressListener(
                new UtteranceProgressListener() {

                    @Override
                    public void onStart(String id) {
                    }

                    @Override
                    public void onDone(String id) {

                        if ("piw-test".equals(id)) {

                            handler.post(() -> {
                                testing = false;
                                stopForeground(true);
                                stopSelf();
                            });
                        }
                    }

                    @Override
                    public void onError(String id) {

                        if ("piw-test".equals(id)) {

                            handler.post(() -> {
                                testing = false;
                                stopForeground(true);
                                stopSelf();
                            });
                        }
                    }
                }
        );

        if (testPending) {
            runTest();
        }
    }

    private Notification notification(String message) {

        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(
                        android.R.drawable.ic_btn_speak_now
                )
                .setContentTitle("PIW TTS")
                .setContentText(message)
                .setOngoing(true)
                .build();
    }

    private void createChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL,
                            "PIW TTS",
                            NotificationManager.IMPORTANCE_LOW
                    );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private void updateNotification(String message) {

        NotificationManager manager =
                (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);

        manager.notify(
                NOTIF,
                notification(message)
        );
    }

    private void stopReader() {

        try {

            if (client != null) {

                Method disconnect =
                        client.getClass().getMethod("disconnect");

                disconnect.invoke(client);
            }

        } catch (Throwable ignored) {
        }

        client = null;

        if (tts != null) {
            tts.stop();
        }

        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {

        ready = false;

        handler.removeCallbacksAndMessages(null);

        try {

            if (client != null) {

                Method disconnect =
                        client.getClass().getMethod("disconnect");

                disconnect.invoke(client);
            }

        } catch (Throwable ignored) {
        }

        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
