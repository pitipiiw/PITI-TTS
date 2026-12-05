package com.piw.ttslive;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.*;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PiperTtsEngine {

    private static OfflineTts engine;
    private static MediaPlayer player;

    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private static final Handler main =
            new Handler(Looper.getMainLooper());

    private static File audioFile;

    private static boolean initializing = false;

    public interface Callback {
        void onReady(boolean success, String message);
        void onFinished();
    }

    public static void initialize(
            Context context,
            String modelPath,
            Callback callback
    ) {

        if (initializing) {
            notifyReady(callback, false, "Piper sedang disiapkan");
            return;
        }

        initializing = true;

        executor.execute(() -> {

            try {

                File dir = new File(modelPath);

                File model = new File(
                        dir,
                        "id_ID-news_tts-medium.onnx"
                );

                File tokens = new File(
                        dir,
                        "tokens.txt"
                );

                File espeak = new File(
                        dir,
                        "espeak-ng-data"
                );

                if (!dir.exists()
                        || !model.exists()
                        || !tokens.exists()
                        || !espeak.exists()) {

                    throw new Exception(
                            "File model Piper belum lengkap"
                    );
                }

                OfflineTtsVitsModelConfig vits =
                        new OfflineTtsVitsModelConfig();

                vits.setModel(model.getAbsolutePath());
                vits.setTokens(tokens.getAbsolutePath());
                vits.setDataDir(espeak.getAbsolutePath());

                OfflineTtsModelConfig modelConfig =
                        new OfflineTtsModelConfig();

                modelConfig.setVits(vits);
                modelConfig.setNumThreads(2);
                modelConfig.setDebug(false);

                OfflineTtsConfig config =
                        new OfflineTtsConfig();

                config.setModel(modelConfig);
                config.setMaxNumSentences(1);

                OfflineTts newEngine =
                        new OfflineTts(null, config);

                File newAudioFile = new File(
                        context.getApplicationContext()
                                .getCacheDir(),
                        "piw_voice.wav"
                );

                engine = newEngine;
                audioFile = newAudioFile;

                initializing = false;

                notifyReady(
                        callback,
                        true,
                        "Piper Indonesia siap"
                );

            } catch (Exception e) {

                initializing = false;

                notifyReady(
                        callback,
                        false,
                        "Piper gagal: " + e.getMessage()
                );
            }
        });
    }

    public static void speak(
            String text,
            float speed,
            float volume,
            Callback callback
    ) {

        if (text == null || text.trim().isEmpty()) {
            finish(callback);
            return;
        }

        if (engine == null || audioFile == null) {
            notifyReady(
                    callback,
                    false,
                    "Mesin Piper belum siap"
            );

            finish(callback);
            return;
        }

        final String speechText = text.trim();

        final float safeSpeed =
                Math.max(0.5f, Math.min(2.0f, speed));

        final float safeVolume =
                Math.max(0.0f, Math.min(1.0f, volume));

        executor.execute(() -> {

            try {

                if (engine == null) {
                    finish(callback);
                    return;
                }

                GenerationConfig generation =
                        new GenerationConfig();

                generation.setSid(0);
                generation.setSpeed(safeSpeed);
                generation.setSilenceScale(0.2f);

                GeneratedAudio audio =
                        engine.generateWithConfigAndCallback(
                                speechText,
                                generation,
                                samples -> 1
                        );

                if (audio == null) {
                    finish(callback);
                    return;
                }

                audio.save(audioFile.getAbsolutePath());

                main.post(() -> playAudio(
                        safeVolume,
                        callback
                ));

            } catch (Exception e) {

                finish(callback);
            }
        });
    }

    private static void playAudio(
            float volume,
            Callback callback
    ) {

        try {

            releasePlayer();

            player = new MediaPlayer();

            player.setDataSource(
                    audioFile.getAbsolutePath()
            );

            player.setVolume(volume, volume);

            player.setOnCompletionListener(mp -> {

                releasePlayer();
                finish(callback);

            });

            player.setOnErrorListener((mp, what, extra) -> {

                releasePlayer();
                finish(callback);

                return true;
            });

            player.setOnPreparedListener(mp -> {

                try {
                    mp.start();
                } catch (Exception e) {
                    releasePlayer();
                    finish(callback);
                }

            });

            player.prepareAsync();

        } catch (Exception e) {

            releasePlayer();
            finish(callback);
        }
    }

    private static void releasePlayer() {

        if (player != null) {

            try {
                player.setOnCompletionListener(null);
                player.setOnErrorListener(null);
                player.setOnPreparedListener(null);

                if (player.isPlaying()) {
                    player.stop();
                }

                player.release();

            } catch (Exception ignored) {
            }

            player = null;
        }
    }

    private static void notifyReady(
            Callback callback,
            boolean success,
            String message
    ) {

        main.post(() -> {

            if (callback != null) {
                callback.onReady(success, message);
            }

        });
    }

    private static void finish(Callback callback) {

        main.post(() -> {

            if (callback != null) {
                callback.onFinished();
            }

        });
    }

    public static boolean isReady() {
        return engine != null;
    }

    public static void stop() {

        main.post(PiperTtsEngine::releasePlayer);
    }

    public static void release() {

        stop();

        executor.execute(() -> {

            if (engine != null) {

                try {
                    engine.release();
                } catch (Exception ignored) {
                }

                engine = null;
            }

            audioFile = null;
            initializing = false;
        });
    }
}
