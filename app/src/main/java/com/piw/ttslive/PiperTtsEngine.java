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
    private static Context appContext;

    private static volatile boolean initializing = false;
    private static volatile boolean ready = false;
    private static volatile boolean speaking = false;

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

    public interface Callback {
        void onReady(boolean success, String message);
        void onFinished();
    }

    public static synchronized void initialize(
            Context context, String modelPath, Callback callback) {

        appContext = context.getApplicationContext();

        if (ready && engine != null) {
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
                    showNotification(
                            "Menyiapkan download model Piper",
                            0, 0, true);

                    downloadAndExtract(dir);
                }

                showNotification(
                        "Memasang mesin suara Piper",
                        0, 0, true);

                OfflineTtsVitsModelConfig vits =
                        new OfflineTtsVitsModelConfig();

                vits.setModel(
                        new File(dir, MODEL_NAME).getAbsolutePath());

                vits.setTokens(
                        new File(dir, "tokens.txt").getAbsolutePath());

                vits.setDataDir(
                        new File(dir, "espeak-ng-data").getAbsolutePath());

                OfflineTtsModelConfig modelConfig =
                        new OfflineTtsModelConfig();

                modelConfig.setVits(vits);
                modelConfig.setNumThreads(2);
                modelConfig.setDebug(false);

                OfflineTtsConfig config = new OfflineTtsConfig();
                config.setModel(modelConfig);
                config.setMaxNumSentences(1);

                OfflineTts newEngine = new OfflineTts(null, config);

                if (newEngine == null) {
                    throw new Exception("Mesin Piper gagal dibuat");
                }

                engine = newEngine;

                audioFile = new File(
                        appContext.getCacheDir(), "piw_voice.wav");

                ready = true;
                initializing = false;

                cancelNotification();

                notifyReady(callback, true,
                        "Piper Indonesia siap digunakan");

            } catch (Throwable e) {

                ready = false;
                initializing = false;

                String message = errorMessage(e);

                showNotification(
                        "Pemasangan Piper gagal: " + message,
                        0, 0, false);

                notifyReady(callback, false,
                        "Piper gagal: " + message);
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

            long totalBytes = connection.getContentLengthLong();
            long downloaded = 0;
            long lastUpdate = 0;

            try (InputStream in = new BufferedInputStream(
                         connection.getInputStream());
                 FileOutputStream out = new FileOutputStream(archive)) {

                byte[] buffer = new byte[16384];
                int count;

                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                    downloaded += count;

                    long now = System.currentTimeMillis();

                    if (now - lastUpdate >= 500 ||
                            (totalBytes > 0 && downloaded == totalBytes)) {

                        lastUpdate = now;

                        int progress = totalBytes > 0
                                ? (int) (downloaded * 100 / totalBytes)
                                : 0;

                        String detail = formatMB(downloaded) + " MB / "
                                + (totalBytes > 0
                                ? formatMB(totalBytes) + " MB"
                                : "Mengunduh");

                        showNotification(
                                "Mengunduh model Piper • " + detail,
                                progress, 100, false);
                    }
                }
            }

        } finally {
            connection.disconnect();
        }

        showNotification(
                "Download selesai. Mengekstrak model...",
                100, 100, true);

        extractArchive(archive, staging);

        File model = findFile(staging, MODEL_NAME);
        File tokens = findFile(staging, "tokens.txt");
        File espeak = findDirectory(staging, "espeak-ng-data");

        if (model == null || tokens == null || espeak == null) {
            throw new IOException("Isi model Piper tidak lengkap");
        }

        showNotification(
                "Memasang file suara Piper...",
                0, 0, true);

        deleteRecursive(target);

        if (!target.mkdirs()) {
            throw new IOException("Gagal membuat folder Piper");
        }

        copyFile(model, new File(target, MODEL_NAME));
        copyFile(tokens, new File(target, "tokens.txt"));

        copyDirectory(espeak,
                new File(target, "espeak-ng-data"));

        deleteRecursive(staging);
        archive.delete();

        if (!modelComplete(target)) {
            throw new IOException("Pemasangan model gagal");
        }

        showNotification(
                "Model Piper berhasil dipasang",
                100, 100, false);
    }

    private static void extractArchive(File archive, File staging)
            throws Exception {

        try (InputStream in = new BufferedInputStream(
                     new FileInputStream(archive));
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

                File parent = output.getParentFile();

                if (parent != null) {
                    parent.mkdirs();
                }

                try (FileOutputStream out =
                             new FileOutputStream(output)) {

                    byte[] buffer = new byte[8192];
                    int count;

                    while ((count = tar.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }
            }
        }
    }

    private static File findFile(File dir, String name) {
        File[] files = dir.listFiles();

        if (files == null) return null;

        for (File f : files) {
            if (f.isFile() && f.getName().equals(name)) {
                return f;
            }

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
            if (f.isDirectory() && f.getName().equals(name)) {
                return f;
            }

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

        if (!destination.exists() && !destination.mkdirs()) {
            throw new IOException("Gagal membuat folder espeak");
        }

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
                for (File f : files) {
                    deleteRecursive(f);
                }
            }
        }

        file.delete();
    }

    private static String formatMB(long bytes) {
        return String.format(
                java.util.Locale.US,
                "%.1f",
                bytes / 1048576.0);
    }

    private static void createChannel() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL,
                            "Download Suara PIW TTS",
                            NotificationManager.IMPORTANCE_LOW);

            channel.setDescription(
                    "Progres download dan pemasangan model suara");

            appContext.getSystemService(NotificationManager.class)
                    .createNotificationChannel(channel);
        }
    }

    private static void showNotification(
            String message,
            int progress,
            int max,
            boolean indeterminate) {

        main.post(() -> {
            try {
                Notification.Builder builder =
                        android.os.Build.VERSION.SDK_INT >= 26
                                ? new Notification.Builder(appContext, CHANNEL)
                                : new Notification.Builder(appContext);

                builder.setContentTitle("PIW TTS");
                builder.setContentText(message);
                builder.setSmallIcon(
                        android.R.drawable.ic_btn_speak_now);
                builder.setOngoing(indeterminate || progress < 100);
                builder.setOnlyAlertOnce(true);

                if (indeterminate) {
                    builder.setProgress(0, 0, true);
                } else if (max > 0) {
                    builder.setProgress(max, progress, false);
                }

                NotificationManager manager =
                        (NotificationManager) appContext.getSystemService(
                                Context.NOTIFICATION_SERVICE);

                if (manager != null) {
                    manager.notify(NOTIFICATION_ID, builder.build());
                }

            } catch (Exception ignored) {}
        });
    }

    private static void cancelNotification() {
        main.post(() -> {
            try {
                NotificationManager manager =
                        (NotificationManager) appContext.getSystemService(
                                Context.NOTIFICATION_SERVICE);

                if (manager != null) {
                    manager.cancel(NOTIFICATION_ID);
                }
            } catch (Exception ignored) {}
        });
    }

    private static String errorMessage(Throwable e) {
        String message = e.getMessage();

        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName()
                : message;
    }

    public static void speak(
            String text, float speed, float volume, Callback callback) {

        if (text == null || text.trim().isEmpty()) {
            notifyReady(callback, false, "Teks suara kosong");
            finish(callback);
            return;
        }

        if (!ready || engine == null || audioFile == null) {
            notifyReady(callback, false, "Mesin Piper belum siap");
            finish(callback);
            return;
        }

        if (speaking) {
            notifyReady(callback, false, "Suara sebelumnya masih diputar");
            finish(callback);
            return;
        }

        speaking = true;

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
                                text.trim(),
                                generation,
                                samples -> 1);

                if (audio == null) {
                    throw new Exception("Audio tidak berhasil dibuat");
                }

                if (audioFile.exists()) {
                    audioFile.delete();
                }

                audio.save(audioFile.getAbsolutePath());

                if (!audioFile.exists() || audioFile.length() <= 44) {
                    throw new IOException("File audio tidak valid");
                }

                main.post(() -> playAudio(safeVolume, callback));

            } catch (Throwable e) {
                speaking = false;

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

            player.setOnCompletionListener(mp -> {
                releasePlayer();
                speaking = false;
                finish(callback);
            });

            player.setOnErrorListener((mp, what, extra) -> {
                releasePlayer();
                speaking = false;

                notifyReady(callback, false,
                        "Gagal memutar audio. Kode: "
                                + what + " / " + extra);

                finish(callback);
                return true;
            });

            player.setOnPreparedListener(mp -> {
                try {
                    mp.setVolume(volume, volume);
                    mp.start();
                } catch (Throwable e) {
                    releasePlayer();
                    speaking = false;

                    notifyReady(callback, false,
                            "Gagal memulai audio: " + errorMessage(e));

                    finish(callback);
                }
            });

            player.setDataSource(audioFile.getAbsolutePath());
            player.prepareAsync();

        } catch (Throwable e) {
            releasePlayer();
            speaking = false;

            notifyReady(callback, false,
                    "Gagal memutar audio: " + errorMessage(e));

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

            } catch (Exception ignored) {}

            player = null;
        }
    }

    private static void notifyReady(
            Callback callback, boolean success, String message) {

        main.post(() -> {
            if (callback != null) {
                try {
                    callback.onReady(success, message);
                } catch (Exception ignored) {}
            }
        });
    }

    private static void finish(Callback callback) {
        main.post(() -> {
            if (callback != null) {
                try {
                    callback.onFinished();
                } catch (Exception ignored) {}
            }
        });
    }

    public static boolean isReady() {
        return ready && engine != null;
    }

    public static void stop() {
        main.post(() -> {
            releasePlayer();
            speaking = false;
        });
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
            ready = false;
            initializing = false;
        });
    }
}
