package com.piw.ttslive;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.util.Log;

import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;

import java.io.File;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class LiveReaderService extends Service {

    public static final String ACTION_START =
            "com.piw.ttslive.START";

    public static final String ACTION_PREVIEW =
            "com.piw.ttslive.PREVIEW";

    public static final String ACTION_STOP =
            "com.piw.ttslive.STOP";

    public static final String ACTION_STATUS =
            "com.piw.ttslive.STATUS";

    private static final String CHANNEL = "piw_live_reader";
    private static final int NOTIFICATION_ID = 2026;

    private LiveClient liveClient;

    private volatile boolean piperReady = false;
    private volatile boolean speaking = false;
    private volatile boolean destroyed = false;

    private String currentUsername = "";

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final Queue<Job> queue =
            new ConcurrentLinkedQueue<>();

    private Job currentJob;

    private static class Job {
        final String text;
        final String key;

        Job(String text, String key) {
            this.text = text;
            this.key = key;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();

        createChannel();
        initializePiper();
    }

    private void initializePiper() {

        File modelDirectory = new File(
                getFilesDir(),
                "piper"
        );

        PiperTtsEngine.initialize(
                getApplicationContext(),
                modelDirectory.getAbsolutePath(),

                new PiperTtsEngine.Callback() {

                    @Override
                    public void onReady(
                            boolean success,
                            String message
                    ) {
                        handler.post(() -> {

                            if (destroyed) return;

                            piperReady = success;

                            sendStatus(message);

                            if (success) {
                                speakNext();
                            }
                        });
                    }

                    @Override
                    public void onFinished() {
                        // Penyelesaian suara ditangani
                        // oleh callback speak().
                    }
                }
        );
    }

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId
    ) {

        if (intent == null) {
            return START_NOT_STICKY;
        }

        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {

            disconnect();
            stopForeground(true);
            stopSelf();

            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)
                || ACTION_PREVIEW.equals(action)) {

            startForeground(
                    NOTIFICATION_ID,
                    notification("PIW TTS sedang berjalan")
            );
        }

        if (ACTION_START.equals(action)) {

            String username =
                    intent.getStringExtra("username");

            if (username == null || username.trim().isEmpty()) {
                sendStatus("Username TikTok belum diisi");
                stopForeground(true);
                stopSelf();
                return START_NOT_STICKY;
            }

            username = username.trim().replace("@", "");

            connect(username);

        } else if (ACTION_PREVIEW.equals(action)) {

            String key = intent.getStringExtra("feature");
            String text = intent.getStringExtra("text");

            if (text != null && !text.trim().isEmpty()) {

                enqueue(
                        text,
                        key == null ? "comment" : key
                );

            } else {
                sendStatus("Teks preview kosong");
            }
        }

        return START_NOT_STICKY;
    }

    private void connect(String username) {

        if (username.equalsIgnoreCase(currentUsername)
                && liveClient != null) {
            return;
        }

        disconnect();

        currentUsername = username;

        updateNotification(
                "Menghubungkan ke @" + username
        );

        sendStatus(
                "Menghubungkan ke @" + username
        );

        try {

            liveClient = TikTokLive.newClient(username)

                    .onConnected((client, event) -> {

                        handler.post(() -> {

                            updateNotification(
                                    "Terhubung ke @" + username
                            );

                            sendStatus(
                                    "TERHUBUNG • @" + username
                            );

                        });

                    })

                    .onComment((client, event) -> {

                        String user =
                                event.getUser() != null
                                        ? event.getUser().getProfileName()
                                        : "Penonton";

                        String comment =
                                event.getText() != null
                                        ? event.getText().trim()
                                        : "";

                        if (!comment.isEmpty()) {
                            eventSpeech(
                                    "comment",
                                    user,
                                    comment,
                                    ""
                            );
                        }

                    })

                    .onGift((client, event) -> {

                        String user =
                                event.getUser() != null
                                        ? event.getUser().getProfileName()
                                        : "Penonton";

                        String gift =
                                event.getGift() != null
                                        ? event.getGift().getName()
                                        : "gift";

                        eventSpeech(
                                "gift",
                                user,
                                "",
                                gift
                        );

                    })

                    .onJoin((client, event) -> {

                        String user =
                                event.getUser() != null
                                        ? event.getUser().getProfileName()
                                        : "Penonton";

                        eventSpeech(
                                "join",
                                user,
                                "",
                                ""
                        );

                    })

                    .onFollow((client, event) -> {

                        String user =
                                event.getUser() != null
                                        ? event.getUser().getProfileName()
                                        : "Penonton";

                        eventSpeech(
                                "follow",
                                user,
                                "",
                                ""
                        );

                    })

                    .onError((client, event) -> {

                        String message =
                                event.getException() != null
                                        ? event.getException().getMessage()
                                        : "Kesalahan koneksi";

                        handler.post(() -> {

                            sendStatus(
                                    "Koneksi bermasalah: " + message
                            );

                            updateNotification(
                                    "Koneksi bermasalah"
                            );

                        });

                        Log.e(
                                "PIW_TTS",
                                "TikTok connection error",
                                event.getException()
                        );

                    })

                    .onDisconnected((client, event) -> {

                        handler.post(() -> {

                            sendStatus(
                                    "Koneksi LIVE terputus"
                            );

                            updateNotification(
                                    "Koneksi LIVE terputus"
                            );

                        });

                    })

                    .buildAndConnect();

        } catch (Exception e) {

            sendStatus(
                    "Gagal terhubung: " + e.getMessage()
            );

            updateNotification("Gagal terhubung");

            Log.e(
                    "PIW_TTS",
                    "Could not connect",
                    e
            );
        }
    }

    private void eventSpeech(
            String key,
            String user,
            String comment,
            String gift
    ) {

        if (!TtsConfig.enabled(this, key)) {
            return;
        }

        if ("comment".equals(key)) {
            comment = TtsConfig.filterText(this, comment);
        }

        String template = TtsConfig.template(this, key);

        String rendered = TtsConfig.render(
                template,
                user,
                comment,
                gift
        ).trim();

        if (!rendered.isEmpty()) {
            enqueue(rendered, key);
        }

        sendStatus(
                TtsConfig.TITLES[TtsConfig.index(key)]
                        + ": " + user
        );
    }

    private void enqueue(String text, String key) {

        handler.post(() -> {

            if (destroyed) return;

            queue.offer(new Job(text, key));

            speakNext();

        });
    }

    private void speakNext() {

        if (destroyed || !piperReady || speaking) {
            return;
        }

        Job job = queue.poll();

        if (job == null) {
            return;
        }

        speaking = true;
        currentJob = job;

        float speed = TtsConfig.rate(this, job.key);
        float volume = TtsConfig.volume(this, job.key);

        try {

            PiperTtsEngine.speak(
                    job.text,
                    speed,
                    volume,

                    new PiperTtsEngine.Callback() {

                        @Override
                        public void onReady(
                                boolean success,
                                String message
                        ) {
                            if (!success) {
                                handler.post(() -> {
                                    sendStatus(message);
                                });
                            }
                        }

                        @Override
                        public void onFinished() {
                            handler.post(() -> finishJob());
                        }
                    }
            );

        } catch (Exception e) {

            Log.e(
                    "PIW_TTS",
                    "TTS playback error",
                    e
            );

            finishJob();
        }
    }

    private void finishJob() {

        if (destroyed) return;

        Job finished = currentJob;

        currentJob = null;
        speaking = false;

        long delay = finished == null
                ? 0
                : TtsConfig.delay(this, finished.key);

        handler.postDelayed(
                this::speakNext,
                Math.max(0, delay)
        );
    }

    private void disconnect() {

        try {

            if (liveClient != null) {
                liveClient.disconnect();
            }

        } catch (Exception e) {

            Log.e(
                    "PIW_TTS",
                    "Disconnect error",
                    e
            );
        }

        liveClient = null;
        currentUsername = "";

        queue.clear();

        PiperTtsEngine.stop();

        currentJob = null;
        speaking = false;
    }

    private void sendStatus(String message) {

        Intent intent = new Intent(ACTION_STATUS);

        intent.setPackage(getPackageName());

        intent.putExtra("status", message);

        sendBroadcast(intent);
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

            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification notification(String text) {

        Notification.Builder builder =
                Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(this, CHANNEL)
                        : new Notification.Builder(this);

        return builder
                .setContentTitle("PIW TTS")
                .setContentText(text)
                .setSmallIcon(
                        android.R.drawable.ic_btn_speak_now
                )
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String message) {

        NotificationManager manager =
                (NotificationManager)
                        getSystemService(NOTIFICATION_SERVICE);

        if (manager != null) {

            manager.notify(
                    NOTIFICATION_ID,
                    notification(message)
            );
        }
    }

    @Override
    public void onDestroy() {

        destroyed = true;

        handler.removeCallbacksAndMessages(null);

        disconnect();

        PiperTtsEngine.release();

        stopForeground(true);

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
