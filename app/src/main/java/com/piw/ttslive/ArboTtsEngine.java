package com.piw.ttslive;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Base64;

public class ArboTtsEngine {

    public interface Callback {
        void onReady();
        void onError(String message);
        void onComplete();
    }

    private final Context context;
    private WebView webView;
    private MediaPlayer player;
    private Callback callback;
    private boolean ready = false;

    public ArboTtsEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    public void initialize(Callback callback) {
        this.callback = callback;

        android.os.Handler main = new android.os.Handler(
            android.os.Looper.getMainLooper()
        );

        main.post(() -> {
            webView = new WebView(context);

            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(true);
            settings.setAllowContentAccess(true);

            webView.setWebChromeClient(new WebChromeClient());
            webView.setWebViewClient(new WebViewClient());

            webView.addJavascriptInterface(
                new Bridge(),
                "AndroidTTS"
            );

            webView.loadUrl(
                "file:///android_asset/arbotts/bridge.html"
            );
        });
    }

    private class Bridge {

        @JavascriptInterface
        public void onReady() {
            ready = true;

            if (callback != null) {
                callback.onReady();
            }
        }

        @JavascriptInterface
        public void onError(String message) {
            ready = false;

            if (callback != null) {
                callback.onError(message);
            }
        }

        @JavascriptInterface
        public void onAudio(String base64, double volume) {
            android.os.Handler main = new android.os.Handler(
                android.os.Looper.getMainLooper()
            );

            main.post(() -> playAudio(base64, volume));
        }
    }

    private void playAudio(String base64, double volume) {
        try {
            byte[] audio = Base64.getDecoder().decode(base64);

            File file = new File(
                context.getCacheDir(),
                "arbotts_output.wav"
            );

            try (FileOutputStream output =
                     new FileOutputStream(file)) {
                output.write(audio);
            }

            stopPlayback();

            player = new MediaPlayer();
            player.setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            );

            player.setDataSource(file.getAbsolutePath());
            player.setVolume(
                (float) Math.max(0, Math.min(1, volume)),
                (float) Math.max(0, Math.min(1, volume))
            );

            player.setOnCompletionListener(mp -> {
                stopPlayback();

                if (callback != null) {
                    callback.onComplete();
                }
            });

            player.setOnErrorListener((mp, what, extra) -> {
                if (callback != null) {
                    callback.onError("Gagal memutar audio ArboTTS");
                }
                stopPlayback();
                return true;
            });

            player.prepare();
            player.start();

        } catch (Exception error) {
            if (callback != null) {
                callback.onError(error.getMessage());
            }
        }
    }

    public void speak(
        String text,
        float speed,
        float volume
    ) {
        if (!ready || webView == null) {
            if (callback != null) {
                callback.onError("ArboTTS belum siap");
            }
            return;
        }

        String safeText = org.json.JSONObject.quote(text);

        android.os.Handler main = new android.os.Handler(
            android.os.Looper.getMainLooper()
        );

        main.post(() -> webView.evaluateJavascript(
            "window.ArboTTS.speak(" +
                safeText + ",'male'," +
                speed + "," +
                volume +
            ")",
            null
        ));
    }

    public boolean isReady() {
        return ready;
    }

    public void stop() {
        stopPlayback();
    }

    private void stopPlayback() {
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    public void release() {
        ready = false;
        stopPlayback();

        if (webView != null) {
            webView.post(() -> {
                webView.destroy();
                webView = null;
            });
        }
    }
}
