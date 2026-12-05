package com.piw.ttslive;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.util.Log;

import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LiveReaderService extends Service {

    public static final String ACTION_START = "com.piw.ttslive.START";
    public static final String ACTION_PREVIEW = "com.piw.ttslive.PREVIEW";
    public static final String ACTION_STOP = "com.piw.ttslive.STOP";
    public static final String ACTION_STATUS = "com.piw.ttslive.STATUS";

    private static final String CHANNEL = "piw_live_reader";
    private static final int NOTIFICATION_ID = 2026;
    private static final String TAG = "PIW_TTS";

    private volatile LiveClient liveClient;
    private ArboTtsEngine arboEngine;

    private volatile boolean arboReady = false;
    private volatile boolean speaking = false;
    private volatile boolean destroyed = false;

    private volatile String currentUsername = "";

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ExecutorService connectionExecutor =
            Executors.newSingleThreadExecutor();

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
        initializeArboTTS();

        Log.i(TAG, "Service dibuat");
    }

    private void initializeArboTTS() {
        sendStatus("Memuat TTS Android...");
        updateNotification("Memuat TTS Android...");

        try {
            arboEngine = new ArboTtsEngine(this);

            arboEngine.initialize(new ArboTtsEngine.Callback() {

                @Override
                public void onReady() {
                    handler.post(() -> {
                        if (destroyed) return;

                        arboReady = true;

                        sendStatus("TTS Android siap digunakan");
                        updateNotification("TTS Android siap digunakan");

                        speakNext();
                    });
                }

                @Override
                public void onError(String message) {
                    handler.post(() -> {
                        if (destroyed) return;

                        arboReady = false;

                        String error = "TTS gagal: " + message;

                        Log.e(TAG, error);

                        sendStatus(error);
                        updateNotification(error);

                        if (speaking) finishJob();
                    });
                }

                @Override
                public void onComplete() {
                    handler.post(() -> finishJob());
                }
            });

        } catch (Exception e) {
            Log.e(TAG, "Gagal memulai TTS", e);
            sendStatus("Gagal memulai TTS: " + e.getMessage());
        }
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

            try {
                startForeground(
                        NOTIFICATION_ID,
                        notification("PIW TTS sedang berjalan")
                );
            } catch (Exception e) {
                Log.e(TAG, "Gagal menjalankan foreground", e);
                sendStatus("Gagal menjalankan service: " + e.getMessage());
                stopSelf();
                return START_NOT_STICKY;
            }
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

        currentUsername = username;

        sendStatus("Menyiapkan koneksi @" + username);
        updateNotification("Menyiapkan koneksi @" + username);

        try {
            connectionExecutor.execute(() -> {

                if (destroyed) return;

                disconnectNow();

                currentUsername = username;

                try {
                    Log.i(TAG, "Memulai koneksi TikTok: " + username);

                    LiveClient newClient =
                            TikTokLive.newClient(username)

                            .onConnected((client, event) ->
                                    handler.post(() -> {
                                        if (destroyed) return;

                                        sendStatus(
                                                "TERHUBUNG • @" + username
                                        );

                                        updateNotification(
                                                "Terhubung ke @" + username
                                        );

                                        Log.i(
                                                TAG,
                                                "Terhubung ke @" + username
                                        );
                                    })
                            )

                            .onComment((client, event) -> {
                                try {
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

                                } catch (Exception e) {
                                    Log.e(TAG, "Error membaca komentar", e);
                                }
                            })

                            .onGift((client, event) -> {
                                try {
                                    String user =
                                            event.getUser() != null
                                                    ? event.getUser().getProfileName()
                                                    : "Penonton";

                                    String gift =
                                            event.getGift() != null
                                                    && event.getGift().getName() != null
                                                    ? event.getGift().getName()
                                                    : "";

                                    if (!gift.trim().isEmpty()) {
                                        eventSpeech(
                                                "gift",
                                                user,
                                                "",
                                                gift
                                        );
                                    } else {
                                        Log.w(
                                                TAG,
                                                "Nama gift tidak tersedia"
                                        );
                                    }

                                } catch (Exception e) {
                                    Log.e(TAG, "Error membaca gift", e);
                                }
                            })

                            .onJoin((client, event) -> {
                                try {
                                    String user =
                                            event.getUser() != null
                                                    ? event.getUser().getProfileName()
                                                    : "Penonton";

                                    eventSpeech("join", user, "", "");

                                } catch (Exception e) {
                                    Log.e(TAG, "Error membaca join", e);
                                }
                            })

                            .onFollow((client, event) -> {
                                try {
                                    String user =
                                            event.getUser() != null
                                                    ? event.getUser().getProfileName()
                                                    : "Penonton";

                                    eventSpeech("follow", user, "", "");

                                } catch (Exception e) {
                                    Log.e(TAG, "Error membaca follow", e);
                                }
                            })

                            .onError((client, event) -> {
                                String message =
                                        event.getException() != null
                                                ? event.getException().toString()
                                                : "Kesalahan koneksi";

                                Log.e(
                                        TAG,
                                        "TikTok connection error: " + message,
                                        event.getException()
                                );

                                handler.post(() -> {
                                    if (destroyed) return;

                                    sendStatus(
                                            "Koneksi bermasalah: " + message
                                    );

                                    updateNotification(
                                            "Koneksi bermasalah"
                                    );
                                });
                            })

                            .onDisconnected((client, event) ->
                                    handler.post(() -> {
                                        if (destroyed) return;

                                        sendStatus("Koneksi LIVE terputus");
                                        updateNotification(
                                                "Koneksi LIVE terputus"
                                        );

                                        Log.w(TAG, "TikTok terputus");
                                    })
                            )

                            .buildAndConnect();

                    if (!destroyed) {
                        liveClient = newClient;
                        Log.i(TAG, "Proses koneksi dijalankan");
                    } else if (newClient != null) {
                        newClient.disconnect();
                    }

                } catch (Exception e) {
                    Log.e(TAG, "Gagal menghubungkan TikTok", e);

                    String message = e.getMessage();

                    handler.post(() -> {
                        if (destroyed) return;

                        sendStatus(
                                "Gagal terhubung: "
                                        + (message == null
                                        ? e.getClass().getSimpleName()
                                        : message)
                        );

                        updateNotification("Gagal terhubung");
                    });
                }
            });

        } catch (Exception e) {
            Log.e(TAG, "Gagal menjalankan proses koneksi", e);
            sendStatus("Gagal memulai koneksi: " + e.getMessage());
        }
    }

    private void eventSpeech(
            String key,
            String user,
            String comment,
            String gift
    ) {
        if (destroyed) return;

        if (!TtsConfig.enabled(this, key)) return;

        String rendered = "";

        if ("comment".equals(key)) {

            comment = TtsConfig.filterText(this, comment);

            if (comment != null && !comment.trim().isEmpty()) {
                rendered = user + " " + comment.trim();
            }

        } else if ("gift".equals(key)) {

            if (gift != null && !gift.trim().isEmpty()) {
                String template =
                        TtsConfig.template(this, "gift");

                rendered = TtsConfig.render(
                        template,
                        user,
                        comment,
                        gift.trim()
                );
            }

        } else {

            String template =
                    TtsConfig.template(this, key);

            rendered = TtsConfig.render(
                    template,
                    user,
                    comment,
                    gift
            );
        }

        if (rendered != null && !rendered.trim().isEmpty()) {
            enqueue(rendered.trim(), key);
        }

        try {
            int index = TtsConfig.index(key);

            if (index >= 0 && index < TtsConfig.TITLES.length) {
                sendStatus(
                        TtsConfig.TITLES[index] + ": " + user
                );
            }

        } catch (Exception e) {
            Log.e(TAG, "Status error", e);
        }
    }

    private void enqueue(String text, String key) {
        handler.post(() -> {
            if (destroyed) return;

            queue.offer(new Job(text, key));

            if (!arboReady) {
                sendStatus("Menunggu TTS Android siap...");
                return;
            }

            speakNext();
        });
    }

    private void speakNext() {
        if (destroyed || !arboReady || speaking) return;

        Job job = queue.poll();

        if (job == null) return;

        speaking = true;
        currentJob = job;

        float speed = TtsConfig.rate(this, job.key);
        float volume = TtsConfig.volume(this, job.key);

        sendStatus("Memproses suara: " + job.text);

        try {
            arboEngine.speak(
                    job.text,
                    speed,
                    volume
            );

        } catch (Exception e) {
            Log.e(TAG, "TTS playback error", e);

            sendStatus(
                    "Gagal memutar suara: " + e.getMessage()
            );

            updateNotification("Gagal memutar suara");
            finishJob();
        }
    }

    private void finishJob() {
        if (destroyed || !speaking) return;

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
            connectionExecutor.execute(this::disconnectNow);
        } catch (Exception e) {
            Log.e(TAG, "Gagal menjadwalkan disconnect", e);
        }
    }

    private void disconnectNow() {
        try {
            LiveClient client = liveClient;
            liveClient = null;

            if (client != null) {
                client.disconnect();
            }

        } catch (Exception e) {
            Log.e(TAG, "Disconnect error", e);
        }

        queue.clear();

        if (arboEngine != null) {
            handler.post(() -> {
                if (!destroyed && arboEngine != null) {
                    arboEngine.stop();
                }
            });
        }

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
                (NotificationManager) getSystemService(
                        NOTIFICATION_SERVICE
                );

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

        try {
            LiveClient client = liveClient;
            liveClient = null;

            if (client != null) {
                client.disconnect();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error saat service dihentikan", e);
        }

        queue.clear();

        if (arboEngine != null) {
            arboEngine.release();
            arboEngine = null;
        }

        connectionExecutor.shutdownNow();

        stopForeground(true);

        Log.i(TAG, "Service dihentikan");

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
