package com.piw.tts;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.tts.*;
import androidx.core.app.NotificationCompat;
import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.api.live.LiveClient;
import java.util.*;

public class LiveReaderService extends Service implements TextToSpeech.OnInitListener {
    public static final String ACTION_START="PIW_START", ACTION_STOP="PIW_STOP", ACTION_TEST="PIW_TEST";
    private static final int NOTIF=77;
    private TextToSpeech tts;
    private LiveClient client;
    private boolean ready=false;
    private long lastSpoken=0;

    @Override public void onCreate() {
        super.onCreate();
        tts = new TextToSpeech(this, this);
        createChannel();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        if (ACTION_START.equals(action)) {
            startForeground(NOTIF, notification("Menghubungkan ke TikTok LIVE…"));
            connect();
        } else if (ACTION_STOP.equals(action)) {
            stopReader();
        } else if (ACTION_TEST.equals(action)) {
            if (Build.VERSION.SDK_INT >= 26) startForeground(NOTIF, notification("Tes suara"));
            speak("Halo, ini tes suara PIW TTS.");
            new Handler(Looper.getMainLooper()).postDelayed(() -> { stopForeground(true); stopSelf(); }, 3500);
        }
        return START_STICKY;
    }
    private void connect() {
        String user = getSharedPreferences("piw", MODE_PRIVATE).getString("username", "");
        try {
            client = TikTokLive.newClient(user)
                .onConnected((c,e) -> updateNotification("Terhubung ke @" + user))
                .onError((c,e) -> updateNotification("Gangguan koneksi TikTok LIVE"))
                .onComment((c,e) -> {
                    String name = e.getUser().getName();
                    String comment = e.getText();
                    if (!blocked(comment)) speak(name + " berkata, " + comment);
                })
                .onGift((c,e) -> speak(e.getUser().getProfileName() + " mengirim gift " + e.getGift().getName()))
                .onFollow((c,e) -> {
                    String phrase = getSharedPreferences("piw",0).getString("follow","Terima kasih sudah follow!");
                    speak(e.getUser().getProfileName() + ". " + phrase);
                })
                .onJoin((c,e) -> {
                    String phrase = getSharedPreferences("piw",0).getString("join","Selamat datang di live!");
                    speak(e.getUser().getProfileName() + ". " + phrase);
                })
                .buildAndConnect();
        } catch (Throwable ex) {
            updateNotification("Gagal memulai koneksi: " + ex.getClass().getSimpleName());
        }
    }
    private boolean blocked(String text) {
        String words = getSharedPreferences("piw",0).getString("blocked","");
        String lower = text.toLowerCase(Locale.ROOT);
        for (String w : words.split(",")) {
            String x=w.trim().toLowerCase(Locale.ROOT);
            if (!x.isEmpty() && lower.contains(x)) return true;
        }
        return false;
    }
    private void speak(String text) {
        if (!ready || tts == null) return;
        android.content.SharedPreferences p=getSharedPreferences("piw",0);
        long delay=p.getInt("delay",1)*1000L;
        long wait=Math.max(0, delay-(System.currentTimeMillis()-lastSpoken));
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!ready) return;
            tts.setSpeechRate(p.getInt("speed",100)/100f);
            float vol=p.getInt("volume",100)/100f;
            Bundle params=new Bundle(); params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,vol);
            tts.speak(text,TextToSpeech.QUEUE_ADD,params,"piw-"+System.nanoTime());
            lastSpoken=System.currentTimeMillis();
        },wait);
    }
    @Override public void onInit(int status) {
        if(status==TextToSpeech.SUCCESS) {
            ready=true; tts.setLanguage(new Locale("id","ID"));
            // Actual voices depend on voices installed in Android system TTS.
            chooseVoice();
        }
    }
    private void chooseVoice() {
        if(tts==null || Build.VERSION.SDK_INT<21) return;
        int selected=getSharedPreferences("piw",0).getInt("voice",0);
        if(selected==0) return;
        ArrayList<Voice> list=new ArrayList<>(tts.getVoices());
        ArrayList<Voice> candidates=new ArrayList<>();
        for(Voice v:list) if(v.getLocale().getLanguage().equals("id") || v.getLocale().getLanguage().equals("en")) candidates.add(v);
        if(candidates.size()>0) tts.setVoice(candidates.get(Math.min(selected-1,candidates.size()-1)));
    }
    private void createChannel() {
        if(Build.VERSION.SDK_INT>=26) {
            NotificationChannel c=new NotificationChannel("piw_tts","PIW TTS",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }
    private Notification notification(String text) {
        return new NotificationCompat.Builder(this,"piw_tts").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("PIW TTS").setContentText(text).setOngoing(true).build();
    }
    private void updateNotification(String s) {
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIF,notification(s));
    }
    private void stopReader() {
        try { if(client!=null) client.disconnect(); } catch(Throwable ignored) {}
        client=null; stopForeground(true); stopSelf();
    }
    @Override public void onDestroy() {
        try { if(client!=null) client.disconnect(); } catch(Throwable ignored) {}
        if(tts!=null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
    @Override public android.os.IBinder onBind(Intent i) { return null; }
}
