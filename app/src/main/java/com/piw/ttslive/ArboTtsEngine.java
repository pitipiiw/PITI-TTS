package com.piw.ttslive;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.os.Handler;
import android.os.Looper;

import androidx.webkit.WebViewAssetLoader;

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
    private final Handler main = new Handler(Looper.getMainLooper());

    private WebView webView;
    private MediaPlayer player;
    private Callback callback;
    private boolean ready = false;

    private final WebViewAssetLoader assetLoader;

    public ArboTtsEngine(Context context) {
        this.context = context;

        assetLoader = new WebViewAssetLoader.Builder()
            .addPathHandler(
                "/assets/",
                new WebViewAssetLoader.AssetsPathHandler(context)
            )
            .build();
    }

    public void initialize(Callback callback) {
        this.callback = callback;

        main.post(() -> {
            webView = new WebView(context);

            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);

            webView.setWebChromeClient(new WebChromeClient());

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view,
                    android.webkit.WebResourceRequest request
                ) {
                    return assetLoader.shouldInterceptRequest(
                        request.getUrl()
                    );
                }
            });

            webView.addJavascriptInterface(
                new Bridge(),
                "AndroidTTS"
            );

            webView.loadUrl(
                "https://appassets.androidplatform.net/assets/arbotts/bridge.html"
            );
        });
    }

    private class Bridge {

        @JavascriptInterface
        public void onReady() {
            main.post(() -> {
                ready = true;
                if (callback != null) callback.onReady();
            });
        }

        @JavascriptInterface
        public void onError(String message) {
            main.post(() -> {
                ready = false;
                if (callback != null) callback.onError(message);
            });
        }

        @JavascriptInterface
        public void onAudio(String base64, double volume) {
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

            try (FileOutputStream output = new FileOutputStream(file)) {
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

            float v = (float) Math.max(0, Math.min(1, volume));
            player.setVolume(v, v);

            player.setOnCompletionListener(mp -> {
                stopPlayback();
                if (callback != null) callback.onComplete();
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

    public void speak(String text, float speed, float volume) {
        if (!ready || webView == null) {
            if (callback != null) {
                callback.onError("ArboTTS belum siap");
            }
            return;
        }

        String safeText = org.json.JSONObject.quote(text);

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
        main.post(this::stopPlayback);
    }

    private void stopPlayback() {
        if (player != null) {
            try {
                if (player.isPlaying()) player.stop();
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    public void release() {
        ready = false;
        main.post(() -> {
            stopPlayback();

            if (webView != null) {
                webView.destroy();
                webView = null;
            }
        });
    }
}
