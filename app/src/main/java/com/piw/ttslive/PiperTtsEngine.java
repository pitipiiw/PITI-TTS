package com.piw.ttslive;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.*;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PiperTtsEngine {

    private static OfflineTts engine;
    private static MediaPlayer player;
    private static File audioFile;
    private static boolean initializing = false;

    private static final String MODEL_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-id_ID-news_tts-medium.tar.bz2";

    private static final String MODEL_NAME =
            "id_ID-news_tts-medium.onnx";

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

        if (engine != null) {
            notifyReady(callback, true, "Piper Indonesia siap");
            return;
        }

        if (initializing) {
            notifyReady(callback, false, "Piper sedang disiapkan");
            return;
        }

        initializing = true;

        Context appContext = context.getApplicationContext();

        executor.execute(() -> {
            try {
                File dir = new File(modelPath);

                if (!modelComplete(dir)) {
                    notifyReady(callback, false,
                            "Mengunduh model suara Indonesia...");

                    downloadAndExtract(dir);
                }

                File model = new File(dir, MODEL_NAME);
                File tokens = new File(dir, "tokens.txt");
                File espeak = new File(dir, "espeak-ng-data");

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

                OfflineTtsConfig config = new OfflineTtsConfig();
                config.setModel(modelConfig);
                config.setMaxNumSentences(1);

                OfflineTts newEngine = new OfflineTts(null, config);

                File newAudioFile = new File(
                        appContext.getCacheDir(), "piw_voice.wav");

                engine = newEngine;
                audioFile = newAudioFile;
                initializing = false;

                notifyReady(callback, true, "Piper Indonesia siap");

            } catch (Exception e) {
                initializing = false;
                notifyReady(callback, false,
                        "Piper gagal: " + e.getMessage());
            }
        });
    }

    private static boolean modelComplete(File dir) {
        return new File(dir, MODEL_NAME).exists()
                && new File(dir, "tokens.txt").exists()
                && new File(dir, "espeak-ng-data").isDirectory();
    }

    private static void downloadAndExtract(File target)
            throws Exception {

        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        File archive = new File(
                parent, "piw_piper_model.tar.bz2");

        File staging = new File(
                parent, "piw_piper_extract");

        deleteRecursive(staging);

        if (!staging.mkdirs()) {
            throw new IOException("Gagal membuat folder model");
        }

        HttpURLConnection connection = null;

        try {
            URL url = new URL(MODEL_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(60000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty(
                    "User-Agent", "PIW-TTS-Android");

            int response = connection.getResponseCode();

            if (response != HttpURLConnection.HTTP_OK) {
                throw new IOException(
                        "Download gagal. HTTP " + response);
            }

            try (InputStream input =
                         new BufferedInputStream(
                                 connection.getInputStream());
                 FileOutputStream output =
                         new FileOutputStream(archive)) {

                byte[] buffer = new byte[8192];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
            }

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }

        try (InputStream fileInput =
                     new BufferedInputStream(
                             new FileInputStream(archive));
             BZip2CompressorInputStream bzInput =
                     new BZip2CompressorInputStream(fileInput);
             TarArchiveInputStream tar =
                     new TarArchiveInputStream(bzInput)) {

            TarArchiveEntry entry;

            while ((entry = tar.getNextTarEntry()) != null) {

                File outputFile = new File(staging, entry.getName());

                Path rootPath = staging.toPath().toRealPath();
                Path outputPath = outputFile.toPath().normalize();

                if (!outputPath.startsWith(staging.toPath().normalize())) {
                    throw new IOException("Arsip model tidak aman");
                }

                if (entry.isDirectory()) {
                    outputFile.mkdirs();
                    continue;
                }

                File outputParent = outputFile.getParentFile();

                if (outputParent != null && !outputParent.exists()) {
                    outputParent.mkdirs();
                }

                try (FileOutputStream output =
                             new FileOutputStream(outputFile)) {

                    byte[] buffer = new byte[8192];
                    int count;

                    while ((count = tar.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                    }
                }
            }
        }

        File modelFile = findFile(staging, MODEL_NAME);
        File tokensFile = findFile(staging, "tokens.txt");
        File espeakDir = findDirectory(staging, "espeak-ng-data");

        if (modelFile == null || tokensFile == null || espeakDir == null) {
            throw new IOException("Isi model Piper tidak lengkap");
        }

        deleteRecursive(target);

        if (!target.mkdirs()) {
            throw new IOException("Gagal membuat folder Piper");
        }

        copyFile(modelFile, new File(target, MODEL_NAME));
        copyFile(tokensFile, new File(target, "tokens.txt"));

        copyDirectory(espeakDir,
                new File(target, "espeak-ng-data"));

        deleteRecursive(staging);
        archive.delete();

        if (!modelComplete(target)) {
            throw new IOException("Ekstraksi model gagal");
        }
    }

    private static File findFile(File dir, String name) {
        File[] files = dir.listFiles();

        if (files == null) return null;

        for (File file : files) {
            if (file.isFile() && file.getName().equals(name)) {
                return file;
            }

            if (file.isDirectory()) {
                File found = findFile(file, name);
                if (found != null) return found;
            }
        }

        return null;
    }

    private static File findDirectory(File dir, String name) {
        File[] files = dir.listFiles();

        if (files == null) return null;

        for (File file : files) {
            if (file.isDirectory() && file.getName().equals(name)) {
                return file;
            }

            if (file.isDirectory()) {
                File found = findDirectory(file, name);
                if (found != null) return found;
            }
        }

        return null;
    }

    private static void copyFile(File source, File destination)
            throws IOException {

        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(destination)) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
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

        for (File file : files) {
            File dest = new File(destination, file.getName());

            if (file.isDirectory()) {
                copyDirectory(file, dest);
            } else {
                copyFile(file, dest);
            }
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;

        if (file.isDirectory()) {
            File[] files = file.listFiles();

            if (files != null) {
                for (File child : files) {
                    deleteRecursive(child);
                }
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

        final String speechText = text.trim();
        final float safeSpeed = Math.max(0.5f, Math.min(2.0f, speed));
        final float safeVolume = Math.max(0f, Math.min(1f, volume));

        executor.execute(() -> {
            try {
                GenerationConfig generation = new GenerationConfig();
                generation.setSid(0);
                generation.setSpeed(safeSpeed);
                generation.setSilenceScale(0.2f);

                GeneratedAudio audio =
                        engine.generateWithConfigAndCallback(
                                speechText, generation, samples -> 1);

                if (audio == null) {
                    finish(callback);
                    return;
                }

                audio.save(audioFile.getAbsolutePath());

                main.post(() -> playAudio(safeVolume, callback));

            } catch (Exception e) {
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
