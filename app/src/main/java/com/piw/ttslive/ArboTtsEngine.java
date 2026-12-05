package com.piw.ttslive;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;
import java.util.UUID;

public class ArboTtsEngine {

    public interface Callback {
        void onReady();
        void onError(String message);
        void onComplete();
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextToSpeech tts;
    private Callback callback;

    private boolean ready = false;
    private boolean released = false;

    public ArboTtsEngine(Context context) {
        this.context = context;
    }

    public void initialize(Callback callback) {
        this.callback = callback;

        main.post(() -> {
            tts = new TextToSpeech(
                context,
                status -> {
                    if (status != TextToSpeech.SUCCESS) {
                        ready = false;
                        notifyError("TTS Android gagal diinisialisasi");
                        return;
                    }

                    int languageResult = tts.setLanguage(
                        new Locale("id", "ID")
                    );

                    if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                        languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {

                        ready = false;
                        notifyError(
                            "Bahasa Indonesia belum tersedia di HP"
                        );
                        return;
                    }

                    tts.setSpeechRate(1.0f);
                    tts.setPitch(1.0f);

                    tts.setOnUtteranceProgressListener(
                        new UtteranceProgressListener() {

                            @Override
                            public void onStart(String id) {
                            }

                            @Override
                            public void onDone(String id) {
                                main.post(() -> {
                                    if (callback != null) {
                                        callback.onComplete();
                                    }
                                });
                            }

                            @Override
                            public void onError(String id) {
                                notifyError("Gagal menghasilkan suara");
                            }
                        }
                    );

                    ready = true;

                    if (callback != null) {
                        callback.onReady();
                    }
                }
            );
        });
    }

    public void speak(String text, float speed, float volume) {
        main.post(() -> {
            if (!ready || tts == null) {
                notifyError("TTS Android belum siap");
                return;
            }

            if (text == null || text.trim().isEmpty()) {
                notifyError("Teks kosong");
                return;
            }

            float rate = Math.max(0.5f, Math.min(2.0f, speed));
            float vol = Math.max(0f, Math.min(1f, volume));

            tts.setSpeechRate(rate);

            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol);

            String utteranceId = UUID.randomUUID().toString();

            int result = tts.speak(
                text,
                TextToSpeech.QUEUE_ADD,
                params,
                utteranceId
            );

            if (result == TextToSpeech.ERROR) {
                notifyError("Android gagal memutar suara");
            }
        });
    }

    public boolean isReady() {
        return ready;
    }

    public void stop() {
        main.post(() -> {
            if (tts != null) {
                tts.stop();
            }
        });
    }

    private void notifyError(String message) {
        main.post(() -> {
            if (callback != null) {
                callback.onError(message);
            }
        });
    }

    public void release() {
        main.post(() -> {
            released = true;
            ready = false;

            if (tts != null) {
                tts.stop();
                tts.shutdown();
                tts = null;
            }
        });
    }
}
