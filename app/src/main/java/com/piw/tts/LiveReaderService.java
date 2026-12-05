package com.piw.tts;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.tts.*;
import androidx.core.app.NotificationCompat;

import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;

import java.util.*;

public class LiveReaderService extends Service
        implements TextToSpeech.OnInitListener {

    public static final String ACTION_START = "PIW_START";
    public static final String ACTION_STOP = "PIW_STOP";
    public static final String ACTION_TEST = "PIW_TEST";

    private static final int NOTIF = 77;

    private TextToSpeech tts;
    private LiveClient client;

    private boolean ready = false;
    private boolean pendingTest = false;
    private boolean testRunning = false;

    private long lastSpoken = 0;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();

        tts = new TextToSpeech(this, this);

        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        String action = intent == null ? "" : intent.getAction();

        if (ACTION_START.equals(action)) {

            startForeground(
                    NOTIF,
                    notification("Menghubungkan ke TikTok LIVE...")
            );

            connect();

        } else if (ACTION_STOP.equals(action)) {

            stopReader();

        } else if (ACTION_TEST.equals(action)) {

            startForeground(
                    NOTIF,
                    notification("Menyiapkan tes suara...")
            );

            pendingTest = true;

            if (ready) {
                runTestSpeech();
            } else {
                updateNotification("Menunggu mesin suara Android...");
            }
        }

        return START_NOT_STICKY;
    }

    // =========================
    // TES SUARA
    // =========================

    private void runTestSpeech() {

        if (!ready || tts == null || !pendingTest || testRunning) {
            return;
        }

        pendingTest = false;
        testRunning = true;

        tts.stop();

        tts.setSpeechRate(1.0f);

        Bundle params = new Bundle();

        params.putFloat(
                TextToSpeech.Engine.KEY_PARAM_VOLUME,
                1.0f
        );

        tts.setOnUtteranceProgressListener(
                new UtteranceProgressListener() {

                    @Override
                    public void onStart(String
