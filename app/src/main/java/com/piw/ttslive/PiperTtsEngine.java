package com.piw.ttslive;

import android.app.*;
import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.*;

import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.bzip2.*;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.*;

public class PiperTtsEngine {

    private static OfflineTts engine;
    private static MediaPlayer player;
    private static File audioFile;
    private static boolean initializing = false;

    private static final int NOTIFICATION_ID = 3030;
    private static final String CHANNEL = "piw_piper";

    private static final String MODEL_NAME =
            "id_ID-news_tts-medium.onnx";

    private static final String MODEL_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-id_ID-news_tts-medium.tar.bz2";

    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private static final Handler main =
            new Handler(Looper.getMainLooper());

    private static Context appContext;

    public interface Callback {
        void onReady(boolean success, String message);
        void onFinished();
    }

    public static synchronized void initialize(
            Context context, String modelPath, Callback callback) {

        appContext = context.getApplicationContext();

        if (engine != null) {
            notifyReady(callback, true, "Piper Indonesia siap");
            return;
        }

        if (initializing) {
            notifyReady(callback, false, "Piper sedang disiapkan");
            return;
        }

        initializing = true;

        executor.execute(() -> {
            try {
                createChannel();

                File dir = new File(modelPath);

                if (!modelComplete(dir)) {
                    showNotification("Mengunduh model suara Indonesia...");
                    downloadAndExtract(dir);
                }

                showNotification("Memuat mesin suara Piper...");

                OfflineTtsVitsModelConfig vits =
                        new OfflineTtsVitsModelConfig();

                vits.setModel(new File(dir, MODEL_NAME).getAbsolutePath());
                vits.setTokens(new File(dir, "tokens.txt").getAbsolutePath());
                vits.setDataDir(new File(dir, "espeak-ng-data").getAbsolutePath());

                OfflineTtsModelConfig modelConfig =
                        new OfflineTtsModelConfig();

                modelConfig.setVits(vits);
                modelConfig.setNumThreads(2);
                modelConfig.setDebug(false);

                OfflineTtsConfig config = new OfflineTtsConfig();
                config.setModel(modelConfig);
                config.setMaxNumSentences(1);

                engine = new OfflineTts(null, config);

                audioFile = new File(
                        appContext.getCacheDir(), "piw_voice.wav");

                initializing = false;

                cancelNotification();
                notifyReady(callback, true, "Piper Indonesia siap");

            } catch (Exception e) {
                initializing = false;

                showNotification("Piper gagal: " + errorMessage(e));
                notifyReady(callback, false,
                        "Piper gagal: " + errorMessage(e));
            }
        });
    }

    private static boolean modelComplete(File dir) {
        return new File(dir, MODEL_NAME).isFile()
                && new File(dir, "tokens.txt").isFile()
                && new File(dir, "espeak-ng-data").isDirectory();
    }

    private static void downloadAndExtract(File target)
            throws Exception {

        File parent = target.getParentFile();

        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        File archive = new File(parent, "piw_piper_model.tar.bz2");
        File staging = new File(parent, "piw_piper_extract");

        deleteRecursive(staging);

        if (!staging.mkdirs()) {
            throw new IOException("Gagal membuat folder model");
        }

        HttpURLConnection connection =
                (HttpURLConnection) new URL(MODEL_URL).openConnection();

        connection.setConnectTimeout(30000);
        connection.setReadTimeout(60000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "PIW-TTS");

        try {
            int response = connection.getResponseCode();

            if (response != 200) {
                throw new IOException("HTTP " + response);
            }

            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(archive)) {

                byte[] buffer = new byte[8192];
                int count;

                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                }
            }

        } finally {
            connection.disconnect();
        }

        try (InputStream in = new FileInputStream(archive);
             BZip2CompressorInputStream bz =
                     new BZip2CompressorInputStream(in);
             TarArchiveInputStream tar =
                     new TarArchiveInputStream(bz)) {

            TarArchiveEntry entry;

            while ((entry = tar.getNextTarEntry()) != null) {

                File output = new File(staging, entry.getName());

                if (!output.toPath().normalize()
                        .startsWith(staging.toPath().normalize())) {
                    throw new IOException("Arsip model tidak aman");
                }

                if (entry.isDirectory()) {
                    output.mkdirs();
                    continue;
                }

                File p = output.getParentFile();
                if (p != null) p.mkdirs();

                try (FileOutputStream out = new FileOutputStream(output)) {
                    byte[] buffer = new byte[8192];
                    int count;

                    while ((count = tar.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }
            }
        }

        File model = findFile(staging, MODEL_NAME);
        File tokens = findFile(staging, "tokens.txt");
        File espeak = findDirectory(staging, "espeak-ng-data");

        if (model == null || tokens == null || espeak == null) {
            throw new IOException("Isi model Piper tidak lengkap");
        }

        deleteRecursive(target);
        target.mkdirs();

        copyFile(model, new File(target, MODEL_NAME));
        copyFile(tokens, new File(target, "tokens.txt"));
        copyDirectory(espeak, new File(target, "espeak-ng-data"));

        deleteRecursive(staging);
        archive.delete();

        if (!modelComplete(target)) {
            throw new IOException("Ekstraksi model gagal");
        }
    }

    private static File findFile(File dir, String name) {
        File[] files = dir.listFiles();
        if (files == null) return null;

        for (File f : files) {
            if (f.isFile() && f.getName().equals(name)) return f;

            if (f.isDirectory()) {
                File found = findFile(f, name);
                if (found != null) return found;
            }
        }

        return null;
    }

    private static File findDirectory(File dir, String name) {
        File[] files = dir.listFiles();
        if (files == null) return null;

        for (File f : files) {
            if (f.isDirectory() && f.getName().equals(name)) return f;

            if (f.isDirectory()) {
                File found = findDirectory(f, name);
                if (found != null) return found;
            }
        }

        return null;
    }

    private static void copyFile(File source, File destination)
            throws IOException {

        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(destination)) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
    }

    private static void copyDirectory(File source, File destination)
            throws IOException {

        if (!destination.exists()) destination.mkdirs();

        File[] files = source.listFiles();
        if (files == null) return;

        for (File f : files) {
            File dest = new File(destination, f.getName());

            if (f.isDirectory()) {
                copyDirectory(f, dest);
            } else {
                copyFile(f, dest);
            }
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;

        if (file.isDirectory()) {
            File[] files = file.listFiles();

            if (files != null) {
                for (File f : files) deleteRecursive(f);
            }
        }

        file.delete();
    }

    public static void speak(
            String text, float speed, float volume, Callback callback) {

        if (text == null || text.trim().isEmpty()) {
            finish(callback);
            return;
        }

        if (engine == null || audioFile == null) {
            notifyReady(callback, false, "Mesin Piper belum siap");
            finish(callback);
            return;
        }

        float safeSpeed = Math.max(0.5f, Math.min(2f, speed));
        float safeVolume = Math.max(0f, Math.min(1f, volume));

        executor.execute(() -> {
            try {
                GenerationConfig generation = new GenerationConfig();
                generation.setSid(0);
                generation.setSpeed(safeSpeed);
                generation.setSilenceScale(0.2f);

                GeneratedAudio audio =
                        engine.generateWithConfigAndCallback(
                                text.trim(), generation, samples -> 1);

                if (audio == null) {
                    throw new Exception("Audio tidak berhasil dibuat");
                }

                audio.save(audioFile.getAbsolutePath());

                main.post(() -> playAudio(safeVolume, callback));

            } catch (Exception e) {
                notifyReady(callback, false,
                        "Gagal membuat suara: " + errorMessage(e));
                finish(callback);
            }
        });
    }

    private static void playAudio(float volume, Callback callback) {
        try {
            releasePlayer();

            player = new MediaPlayer();
            player.setDataSource(audioFile.getAbsolutePath());
            player.setVolume(volume, volume);

            player.setOnCompletionListener(mp -> {
                releasePlayer();
                finish(callback);
            });

            player.setOnErrorListener((mp, what, extra) -> {
                releasePlayer();
                notifyReady(callback, false,
                        "Gagal memutar audio: " + what);
                finish(callback);
                return true;
            });

            player.setOnPreparedListener(mp -> {
                try {
                    mp.start();
                } catch (Exception e) {
                    releasePlayer();
                    notifyReady(callback, false,
                            "Gagal memulai audio: " + errorMessage(e));
                    finish(callback);
                }
            });

            player.prepareAsync();

        } catch (Exception e) {
            releasePlayer();
            notifyReady(callback, false,
                    "Gagal memutar audio: " + errorMessage(e));
            finish(callback);
        }
    }

    private static void createChannel() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, "Download Suara PIW TTS",
                    NotificationManager.IMPORTANCE_LOW);

            appContext.getSystemService(NotificationManager.class)
                    .createNotificationChannel(channel);
        }
    }

    private static void showNotification(String message) {
        main.post(() -> {
            Notification.Builder builder =
                    android.os.Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(appContext, CHANNEL)
                            : new Notification.Builder(appContext);

            Notification notification = builder
                    .setContentTitle("PIW TTS")
                    .setContentText(message)
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setOngoing(true)
                    .build();

            NotificationManager manager =
                    (NotificationManager) appContext.getSystemService(
                            Context.NOTIFICATION_SERVICE);

            manager.notify(NOTIFICATION_ID, notification);
        });
    }

    private static void cancelNotification() {
        main.post(() -> {
            NotificationManager manager =
                    (NotificationManager) appContext.getSystemService(
                            Context.NOTIFICATION_SERVICE);

            manager.cancel(NOTIFICATION_ID);
        });
    }

    private static String errorMessage(Exception e) {
        return e.getMessage() == null
                ? e.getClass().getSimpleName()
                : e.getMessage();
    }

    private static void releasePlayer() {
        if (player != null) {
            try {
                player.setOnCompletionListener(null);
                player.setOnErrorListener(null);
                player.setOnPreparedListener(null);

                if (player.isPlaying()) player.stop();

                player.release();
            } catch (Exception ignored) {}

            player = null;
        }
    }

    private static void notifyReady(
            Callback callback, boolean success, String message) {

        main.post(() -> {
            if (callback != null) {
                callback.onReady(success, message);
            }
        });
    }

    private static void finish(Callback callback) {
        main.post(() -> {
            if (callback != null) callback.onFinished();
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
                } catch (Exception ignored) {}

                engine = null;
            }

            audioFile = null;
            initializing = false;
        });
    }
}
