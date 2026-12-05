package com.piw.ttslive;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.util.Log;

import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class LiveReaderService extends Service {

    public static final String ACTION_START = "com.piw.ttslive.START";
    public static final String ACTION_PREVIEW = "com.piw.ttslive.PREVIEW";
    public static final String ACTION_STOP = "com.piw.ttslive.STOP";
    public static final String ACTION_STATUS = "com.piw.ttslive.STATUS";

    private static final String CHANNEL = "piw_live_reader";
    private static final int NOTIFICATION_ID = 2026;

    private LiveClient liveClient;
    private ArboTtsEngine arboEngine;

    private volatile boolean arboReady = false;
    private volatile boolean speaking = false;
    private volatile boolean destroyed = false;

    private String currentUsername = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Queue<Job> queue = new ConcurrentLinkedQueue<>();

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
    }

    private void initializeArboTTS() {
        sendStatus("Memuat TTS Android...");
        updateNotification("Memuat TTS Android...");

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

                    Log.e("PIW_TTS", error);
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
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            disconnect();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action) || ACTION_PREVIEW.equals(action)) {
            startForeground(
                    NOTIFICATION_ID,
                    notification("PIW TTS sedang berjalan")
            );
        }

        if (ACTION_START.equals(action)) {
            String username = intent.getStringExtra("username");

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
                enqueue(text, key == null ? "comment" : key);
            } else {
                sendStatus("Teks preview kosong");
            }
        }

        return START_NOT_STICKY;
    }

    private void connect(String username) {
        if (username.equalsIgnoreCase(currentUsername)
                && liveClient != null) return;

        disconnect();
        currentUsername = username;

        updateNotification("Menghubungkan ke @" + username);
        sendStatus("Menghubungkan ke @" + username);

        try {
            liveClient = TikTokLive.newClient(username)

                    .onConnected((client, event) -> handler.post(() -> {
                        updateNotification("Terhubung ke @" + username);
                        sendStatus("TERHUBUNG • @" + username);
                    }))

                    .onComment((client, event) -> {
                        String user = event.getUser() != null
                                ? event.getUser().getProfileName()
                                : "Penonton";

                        String comment = event.getText() != null
                                ? event.getText().trim()
                                : "";

                        if (!comment.isEmpty()) {
                            eventSpeech("comment", user, comment, "");
                        }
                    })

                    .onGift((client, event) -> {
                        String user = event.getUser() != null
                                ? event.getUser().getProfileName()
                                : "Penonton";

                        String gift = event.getGift() != null
                                && event.getGift().getName() != null
                                ? event.getGift().getName()
                                : "hadiah";

                        eventSpeech("gift", user, "", gift);
                    })

                    .onJoin((client, event) -> {
                        String user = event.getUser() != null
                                ? event.getUser().getProfileName()
                                : "Penonton";

                        eventSpeech("join", user, "", "");
                    })

                    .onFollow((client, event) -> {
                        String user = event.getUser() != null
                                ? event.getUser().getProfileName()
                                : "Penonton";

                        eventSpeech("follow", user, "", "");
                    })

                    .onError((client, event) -> {
                        String message = event.getException() != null
                                ? event.getException().getMessage()
                                : "Kesalahan koneksi";

                        handler.post(() -> {
                            sendStatus("Koneksi bermasalah: " + message);
                            updateNotification("Koneksi bermasalah");
                        });

                        Log.e("PIW_TTS", "TikTok connection error",
                                event.getException());
                    })

                    .onDisconnected((client, event) -> handler.post(() -> {
                        sendStatus("Koneksi LIVE terputus");
                        updateNotification("Koneksi LIVE terputus");
                    }))

                    .buildAndConnect();

        } catch (Exception e) {
            sendStatus("Gagal terhubung: " + e.getMessage());
            updateNotification("Gagal terhubung");
            Log.e("PIW_TTS", "Could not connect", e);
        }
    }

    private void eventSpeech(
            String key,
            String user,
            String comment,
            String gift
    ) {
        if (!TtsConfig.enabled(this, key)) return;

        if ("comment".equals(key)) {
            comment = TtsConfig.filterText(this, comment);

            if (comment != null && !comment.trim().isEmpty()) {
                enqueue(user + ", " + comment.trim(), key);
            }

        } else if ("gift".equals(key)) {

            // Sebut username dan nama item gift yang sebenarnya.
            if (gift != null && !gift.trim().isEmpty()) {
                enqueue(user + " mengirim " + gift.trim(), key);
            }

        } else {
            String template = TtsConfig.template(this, key);

            String rendered = TtsConfig.render(
                    template, user, comment, gift
            ).trim();

            if (!rendered.isEmpty()) {
                enqueue(rendered, key);
            }
        }

        sendStatus(
                TtsConfig.TITLES[TtsConfig.index(key)] + ": " + user
        );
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
            arboEngine.speak(job.text, speed, volume);
        } catch (Exception e) {
            Log.e("PIW_TTS", "TTS playback error", e);
            sendStatus("Gagal memutar suara: " + e.getMessage());
            updateNotification("Gagal memutar suara");
            finishJob();
        }
    }

    private void finishJob() {
        if (destroyed
