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

    public interface Callback {
        void onReady(boolean success, String message);
        void onFinished();
    }

    public static void initialize(
            Context context,
            String modelPath,
            Callback callback
    ) {
        executor.execute(() -> {
            try {
                File dir = new File(modelPath);

                File model = new File(dir,
                        "id_ID-news_tts-medium.onnx");

                File tokens = new File(dir, "tokens.txt");

                File espeak = new File(dir, "espeak-ng-data");

                if (!model.exists()
                        || !tokens.exists()
                        || !espeak.exists()) {
                    throw new Exception("Model Piper belum lengkap");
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

                // CONSTRUCTOR YANG BENAR
                engine = new OfflineTts(null, config);

                audioFile = new File(
                        context.getCacheDir(),
                        "piw_voice.wav"
                );

                main.post(() -> {
                    if (callback != null) {
                        callback.onReady(
                                true,
                                "Piper Indonesia siap"
                        );
                    }
                });

            } catch (Exception e) {
                main.post(() -> {
                    if (callback != null) {
                        callback.onReady(
                                false,
                                "Piper gagal: " + e.getMessage()
                        );
                    }
                });
            }
        });
    }

    public static void speak(
            String text,
            float speed,
            float volume,
            Callback callback
    ) {
        if (engine == null || text == null
                || text.trim().isEmpty()) {
            return;
        }

        executor.execute(() -> {
            try {
                GenerationConfig generation =
                        new GenerationConfig();

                generation.setSid(0);
                generation.setSpeed(speed);
                generation.setSilenceScale(0.2f);

                GeneratedAudio audio =
                        engine.generateWithConfigAndCallback(
                                text,
                                generation,
                                samples -> 1
                        );

                audio.save(audioFile.getAbsolutePath());

                main.post(() -> {
                    try {
                        if (player != null) {
                            player.release();
                            player = null;
                        }

                        player = new MediaPlayer();

                        player.setDataSource(
                                audioFile.getAbsolutePath()
                        );

                        player.setVolume(volume, volume);

                        player.setOnCompletionListener(mp -> {
                            mp.release();
                            player = null;

                            if (callback != null) {
                                callback.onFinished();
                            }
                        });

                        // PASANG LISTENER SEBELUM prepareAsync
                        player.setOnPreparedListener(
                                MediaPlayer::start
                        );

                        player.prepareAsync();

                    } catch (Exception e) {
                        if (callback != null) {
                            callback.onFinished();
                        }
                    }
                });

            } catch (Exception e) {
                main.post(() -> {
                    if (callback != null) {
                        callback.onFinished();
                    }
                });
            }
        });
    }

    public static boolean isReady() {
        return engine != null;
    }

    public static void stop() {
        main.post(() -> {
            if (player != null) {
                player.stop();
                player.release();
                player = null;
            }
        });
    }

    public static void release() {
        stop();

        executor.execute(() -> {
            if (engine != null) {
                engine.release();
                engine = null;
            }
        });
    }
}
