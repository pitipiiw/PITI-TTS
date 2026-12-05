package com.piw.ttslive;

import android.app.*;
import android.content.Intent;
import android.media.AudioAttributes;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import io.github.jwdeveloper.tiktok.client.TikTokLive;
import io.github.jwdeveloper.tiktok.client.LiveClient;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class LiveReaderService extends Service implements TextToSpeech.OnInitListener {
    public static final String ACTION_START="com.piw.ttslive.START";
    public static final String ACTION_PREVIEW="com.piw.ttslive.PREVIEW";
    public static final String ACTION_STATUS="com.piw.ttslive.STATUS";
    private static final String CHANNEL="piw_live_reader";
    private static final int NOTIFICATION_ID=2026;
    private TextToSpeech tts;
    private volatile boolean ttsReady=false, speaking=false;
    private LiveClient liveClient;
    private String currentUsername="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Queue<Job> queue=new ConcurrentLinkedQueue<>();
    private static class Job { String text,key; Job(String t,String k){text=t;key=k;} }

    @Override public void onCreate(){
        super.onCreate(); createChannel(); tts=new TextToSpeech(this,this);
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && ACTION_START.equals(intent.getAction())){
            String n=intent.getStringExtra("username");
            if(n!=null&&!n.trim().isEmpty()) connect(n.trim().replace("@",""));
        } else if(intent!=null && ACTION_PREVIEW.equals(intent.getAction())){
            String key=intent.getStringExtra("feature"), text=intent.getStringExtra("text");
            if(text!=null) enqueue(text,key==null?"comment":key,true);
        }
        return START_STICKY;
    }
    private void connect(String username){
        if(username.equalsIgnoreCase(currentUsername)&&liveClient!=null)return;
        disconnect(); currentUsername=username;
        startForeground(NOTIFICATION_ID,notification("Menghubungkan ke @"+username));
        sendStatus("Menghubungkan ke @"+username+"…");
        try {
            liveClient=TikTokLive.newClient(username)
                .onConnected((client,event)->{updateNotification("Terhubung ke @"+username);sendStatus("TERHUBUNG • @"+username);})
                .onComment((client,event)->{
                    String user=event.getUser()!=null?event.getUser().getProfileName():"Penonton";
                    String body=event.getText()==null?"":event.getText().trim();
                    if(!body.isEmpty()) eventSpeech("comment",user,body,"");
                })
                .onGift((client,event)->{
                    String user=event.getUser()!=null?event.getUser().getProfileName():"Penonton";
                    String gift=event.getGift()!=null?event.getGift().getName():"gift";
                    eventSpeech("gift",user,"",gift);
                })
                .onJoin((client,event)->{
                    String user=event.getUser()!=null?event.getUser().getProfileName():"Penonton";
                    eventSpeech("join",user,"","");
                })
                .onFollow((client,event)->{
                    String user=event.getUser()!=null?event.getUser().getProfileName():"Penonton";
                    eventSpeech("follow",user,"","");
                })
                .onError((client,event)->{
                    String m=event.getException()!=null?event.getException().getMessage():"Kesalahan koneksi";
                    sendStatus("Koneksi bermasalah: "+m); updateNotification("Koneksi bermasalah");
                    Log.e("PIW_TTS","TikTok connection error",event.getException());
                })
                .onDisconnected((client,event)->{sendStatus("Koneksi LIVE terputus");updateNotification("Koneksi LIVE terputus");})
                .buildAndConnect();
        } catch(Exception e){sendStatus("Gagal terhubung: "+e.getMessage());updateNotification("Gagal terhubung");Log.e("PIW_TTS","Could not connect",e);}
    }
    private void eventSpeech(String key,String user,String comment,String gift){
        if(!TtsConfig.enabled(this,key))return;
        String template=TtsConfig.template(this,key);
        String rendered=TtsConfig.render(template,user,comment,gift).trim();
        if(!rendered.isEmpty())enqueue(rendered,key,false);
        sendStatus(TtsConfig.TITLES[TtsConfig.index(key)]+": "+user);
    }
    private void enqueue(String text,String key,boolean preview){
        queue.offer(new Job(text,key));
        if(ttsReady) speakNext();
        if(preview && !ttsReady) sendStatus("Menyiapkan mesin TTS untuk preview…");
    }
    private void speakNext(){
        if(!ttsReady||speaking)return;
        Job job=queue.poll(); if(job==null)return;
        speaking=true;
        TtsConfig.gender(this,job.key);
        tts.setSpeechRate(TtsConfig.rate(this,job.key));
        HashMap<String,String> params=new HashMap<>();
        params.put(TextToSpeech.Engine.KEY_PARAM_VOLUME,String.valueOf(TtsConfig.volume(this,job.key)));
        String id="piw-"+System.nanoTime();
        tts.speak(job.text,TextToSpeech.QUEUE_FLUSH,params,id);
        // Queue is intentionally serialized; next job waits for utterance callback and per-feature delay.
        currentJob=job;
    }
    private Job currentJob;
    @Override public void onInit(int result){
        ttsReady=result==TextToSpeech.SUCCESS;
        if(ttsReady){
            tts.setLanguage(new Locale("id","ID"));
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){finishJob();}
                @Override public void onError(String id){finishJob();}
            });
            speakNext();
        } else sendStatus("Mesin TTS Android gagal dimulai");
    }
    private void finishJob(){
        Job done=currentJob; currentJob=null; speaking=false;
        long wait=done==null?0:TtsConfig.delay(this,done.key);
        handler.postDelayed(this::speakNext,wait);
    }
    private void disconnect(){
        try{if(liveClient!=null)liveClient.disconnect();}catch(Exception ignored){}
        liveClient=null;queue.clear();currentUsername="";
    }
    private void sendStatus(String s){
        Intent i=new Intent(ACTION_STATUS);i.setPackage(getPackageName());i.putExtra("status",s);sendBroadcast(i);
    }
    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel c=new NotificationChannel(CHANNEL,"PIW TTS",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }
    private Notification notification(String text){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setContentTitle("PIW TTS").setContentText(text).setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build();
    }
    private void updateNotification(String s){((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID,notification(s));}
    @Override public void onDestroy(){
        disconnect();handler.removeCallbacksAndMessages(null);
        if(tts!=null){tts.stop();tts.shutdown();}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}