package com.piw.ttslive;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Color;

public class MainActivity extends Activity {
    private EditText username;
    private TextView status;
    private LinearLayout root;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().setStatusBarColor(Color.rgb(13,20,17));
        getWindow().setNavigationBarColor(Color.rgb(13,20,17));

        if(Build.VERSION.SDK_INT >= 33 &&
           checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
           != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7
            );
        }

        ScrollView scroll = new ScrollView(this);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(22),dp(18),dp(28));
        root.setBackgroundColor(Color.rgb(13,20,17));

        scroll.addView(root);
        setContentView(scroll);

        TextView title = label("PIW TTS",28,Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title,lp());

        TextView subtitle = label(
            "TikTok LIVE • Pembaca TTS",14,0xFF9CB5A7
        );
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle,lp());

        sectionTitle("KONEKSI TIKTOK LIVE");

        username = new EditText(this);
        username.setSingleLine(true);
        username.setHint("Username TikTok (tanpa password)");
        username.setTextColor(Color.WHITE);
        username.setHintTextColor(0xFF87978D);
        username.setText(getPreferences(0).getString("username",""));
        username.setPadding(dp(12),dp(10),dp(12),dp(10));
        username.setBackgroundColor(0xFF24332B);
        root.addView(username,lp());

        status = label("Status: belum terhubung",14,Color.WHITE);
        status.setPadding(0,dp(10),0,dp(4));
        root.addView(status,lp());

        Button start = button("MULAI KONEKSI");
        start.setOnClickListener(v -> startLive());
        root.addView(start,buttonLp());

        Button stop = button("STOP KONEKSI");
        stop.setOnClickListener(v -> {
            stopService(new Intent(this,LiveReaderService.class));
            status.setText("Status: dihentikan");
        });
        root.addView(stop,buttonLp());

        sectionTitle("PENGATURAN TTS PER FITUR");

        for(int i=0;i<TtsConfig.KEYS.length;i++) {
            addFeature(
                TtsConfig.KEYS[i],
                TtsConfig.TITLES[i],
                TtsConfig.DEFAULTS[i]
            );
        }

        sectionTitle("FLOATING BUTTON");

        TextView overlayInfo = label(
            "Izinkan PIW TTS tampil di atas aplikasi lain agar kontrol mengambang bisa dipakai saat bermain HOK.",
            13,0xFFFFD38A
        );
        root.addView(overlayInfo,lp());

        Button overlay = button("AKTIFKAN IZIN FLOATING BUTTON");
        overlay.setOnClickListener(v -> {
            if(Build.VERSION.SDK_INT >= 23 &&
               !Settings.canDrawOverlays(this)) {

                Intent i = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:"+getPackageName())
                );
                startActivity(i);

            } else {
                startService(new Intent(this,FloatingService.class));
                Toast.makeText(
                    this,"Floating button aktif",Toast.LENGTH_SHORT
                ).show();
            }
        });
        root.addView(overlay,buttonLp());

        Button floatingStop = button("MATIKAN FLOATING BUTTON");
        floatingStop.setOnClickListener(v ->
            stopService(new Intent(this,FloatingService.class))
        );
        root.addView(floatingStop,buttonLp());

        TextView foot = label(
            "Catatan: suara TTS keluar dari audio HP. Apakah penonton LIVE mendengarnya bergantung pada jalur mikrofon/audio TikTok dan harus diuji dari akun penonton lain.",
            12,0xFFB8C8BE
        );
        foot.setPadding(0,dp(20),0,0);
        root.addView(foot,lp());
    }

    private void addFeature(
        String key,
        String title,
        String defaultText
    ) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14),dp(12),dp(14),dp(14));
        card.setBackgroundColor(0xFF1B2922);

        LinearLayout.LayoutParams cp = lp();
        cp.topMargin = dp(12);
        root.addView(card,cp);

        TextView h = label(title,19,0xFF55D99C);
        card.addView(h,lp());

        Switch toggle = new Switch(this);
        toggle.setText("Fitur ON/OFF");
        toggle.setTextColor(Color.WHITE);
        toggle.setChecked(TtsConfig.enabled(this,key));
        toggle.setOnCheckedChangeListener((b,on) ->
            TtsConfig.enabled(this,key,on)
        );
        card.addView(toggle,lp());

        boolean isComment = key.equals("comment");
        boolean isGift = key.equals("gift");

        EditText template = null;

        if(!isComment) {
            TextView hint = label(
                "Template ucapan (bisa diedit)",
                12,0xFFB8C8BE
            );

            LinearLayout.LayoutParams hp = lp();
            hp.topMargin = dp(8);
            card.addView(hint,hp);

            template = new EditText(this);
            template.setText(TtsConfig.template(this,key));
            template.setTextColor(Color.WHITE);
            template.setHintTextColor(0xFF87978D);
            template.setMinLines(2);
            template.setGravity(Gravity.TOP);
            template.setPadding(dp(10),dp(8),dp(10),dp(8));
            template.setBackgroundColor(0xFF26382E);
            card.addView(template,lp());

            TextView vars = label(
                "Variabel: {username}  {comment}  {gift}",
                11,0xFF91A99A
            );
            card.addView(vars,lp());

        } else {
            TextView chatInfo = label(
                "Format otomatis: (username) (comment)\nTidak ada template atau tambahan kata.",
                13,0xFFB8C8BE
            );
            chatInfo.setPadding(0,dp(10),0,dp(8));
            card.addView(chatInfo,lp());
        }

        TextView voiceLabel = label("Suara",13,Color.WHITE);
        voiceLabel.setPadding(0,dp(8),0,0);
        card.addView(voiceLabel,lp());

        Spinner gender = new Spinner(this);
        gender.setAdapter(new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Wanita","Pria"}
        ));

        gender.setSelection(
            TtsConfig.gender(this,key).equals("Pria") ? 1 : 0
        );
        card.addView(gender,lp());

        addSeek(
            card,
            "Kecepatan",
            0.5f,
            2.0f,
            TtsConfig.rate(this,key),
            v -> TtsConfig.rate(this,key,v)
        );

        addSeek(
            card,
            "Volume",
            0f,
            1f,
            TtsConfig.volume(this,key),
            v -> TtsConfig.volume(this,key,v)
        );

        addDelay(card,key);

        if(isGift) {
            addGiftTest(
                card,
                template,
                gender
            );

        } else {
            Button preview = button(
                "PREVIEW TTS "+title.toUpperCase()
            );

            EditText finalTemplate = template;

            preview.setOnClickListener(v -> {
                TtsConfig.gender(
                    this,key,gender.getSelectedItem().toString()
                );

                String demo;

                if(isComment) {
                    demo = "Piti Piw Halo, ini tes komentar";
                } else {
                    String text = finalTemplate.getText().toString();
                    TtsConfig.template(this,key,text);

                    demo = TtsConfig.render(
                        text,
                        "Piti Piw",
                        "Halo, ini tes komentar",
                        "Rose"
                    );
                }

                Intent test = new Intent(
                    this,LiveReaderService.class
                );
                test.setAction(LiveReaderService.ACTION_PREVIEW);
                test.putExtra("feature",key);
                test.putExtra("text",demo);

                startService(test);
            });

            card.addView(preview,buttonLp());
        }

        Button save = button(
            "SIMPAN PENGATURAN "+title.toUpperCase()
        );

        EditText finalTemplate = template;

        save.setOnClickListener(v -> {
            TtsConfig.gender(
                this,key,gender.getSelectedItem().toString()
            );

            if(!isComment && finalTemplate != null) {
                TtsConfig.template(
                    this,key,finalTemplate.getText().toString()
                );
            }

            Toast.makeText(
                this,
                "Pengaturan "+title+" disimpan",
                Toast.LENGTH_SHORT
            ).show();
        });

        card.addView(save,buttonLp());
    }

    private void addGiftTest(
        LinearLayout card,
        EditText template,
        Spinner gender
    ) {
        TextView giftLabel = label(
            "Pilih gift untuk simulasi",
            13,0xFFB8C8BE
        );
        giftLabel.setPadding(0,dp(10),0,dp(4));
        card.addView(giftLabel,lp());

        String[] gifts = {
            "Rose",
            "TikTok",
            "Finger Heart",
            "GG",
            "Doughnut",
            "Perfume",
            "Sunglasses",
            "Cap",
            "Love You",
            "Heart Me",
            "Confetti",
            "Lion",
            "Galaxy",
            "Money Gun"
        };

        Spinner giftSpinner = new Spinner(this);
        giftSpinner.setAdapter(new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            gifts
        ));
        card.addView(giftSpinner,lp());

        EditText sender = new EditText(this);
        sender.setSingleLine(true);
        sender.setText("Piti Piw");
        sender.setHint("Nama pengirim gift");
        sender.setTextColor(Color.WHITE);
        sender.setHintTextColor(0xFF87978D);
        sender.setPadding(dp(10),dp(8),dp(10),dp(8));
        sender.setBackgroundColor(0xFF26382E);

        LinearLayout.LayoutParams senderLp = lp();
        senderLp.topMargin = dp(8);
        card.addView(sender,senderLp);

        Button preview = button("TES GIFT");

        preview.setOnClickListener(v -> {
            String user = sender.getText().toString().trim();

            if(user.isEmpty()) {
                sender.setError("Masukkan nama pengirim");
                return;
            }

            String gift = giftSpinner.getSelectedItem().toString();
            String text = template.getText().toString();

            TtsConfig.template(this,"gift",text);
            TtsConfig.gender(
                this,"gift",gender.getSelectedItem().toString()
            );

            String demo = TtsConfig.render(
                text,
                user,
                "",
                gift
            );

            if(demo == null || demo.trim().isEmpty()) {
                Toast.makeText(
                    this,
                    "Template Gift masih kosong",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }

            Intent test = new Intent(
                this,LiveReaderService.class
            );
            test.setAction(LiveReaderService.ACTION_PREVIEW);
            test.putExtra("feature","gift");
            test.putExtra("text",demo);

            startService(test);

            Toast.makeText(
                this,
                "Tes Gift: "+gift,
                Toast.LENGTH_SHORT
            ).show();
        });

        card.addView(preview,buttonLp());
    }

    private interface FloatSave {
        void save(float v);
    }

    private void addSeek(
        LinearLayout card,
        String name,
        float min,
        float max,
        float initial,
        FloatSave save
    ) {
        TextView t = label(
            name+" : "+String.format(
                java.util.Locale.US,"%.1f",initial
            ),
            13,Color.WHITE
        );
        card.addView(t,lp());

        SeekBar s = new SeekBar(this);
        s.setMax(100);
        s.setProgress((int)((initial-min)/(max-min)*100));
        card.addView(s,lp());

        s.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(
                    SeekBar b,int p,boolean user
                ) {
                    float val = min+(max-min)*p/100f;

                    t.setText(
                        name+" : "+String.format(
                            java.util.Locale.US,"%.1f",val
                        )
                    );

                    if(user) save.save(val);
                }

                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
            }
        );
    }

    private void addDelay(LinearLayout card,String key) {
        int initial = TtsConfig.delay(this,key);

        TextView t = label(
            "Jeda antarbacaan: "+initial+" ms",
            13,Color.WHITE
        );
        card.addView(t,lp());

        SeekBar s = new SeekBar(this);
        s.setMax(5000);
        s.setProgress(initial);
        card.addView(s,lp());

        s.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(
                    SeekBar b,int p,boolean u
                ) {
                    t.setText(
                        "Jeda antarbacaan: "+p+" ms"
                    );

                    if(u) {
                        TtsConfig.delay(
                            MainActivity.this,key,p
                        );
                    }
                }

                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
            }
        );
    }

    private void startLive() {
        String n = username.getText().toString()
            .trim().replace("@","");

        if(n.isEmpty()) {
            username.setError("Masukkan username TikTok");
            return;
        }

        getPreferences(0).edit()
            .putString("username",n)
            .apply();

        Intent i = new Intent(
            this,LiveReaderService.class
        );
        i.setAction(LiveReaderService.ACTION_START);
        i.putExtra("username",n);

        if(Build.VERSION.SDK_INT >= 26) {
            startForegroundService(i);
        } else {
            startService(i);
        }

        status.setText("Status: menghubungkan ke @"+n);
    }

    private void sectionTitle(String s) {
        TextView t = label(s,15,0xFF55D99C);
        t.setPadding(0,dp(22),0,dp(8));
        root.addView(t,lp());
    }

    private TextView label(String s,int size,int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(-1,-2);
    }

    private LinearLayout.LayoutParams buttonLp() {
        LinearLayout.LayoutParams p = lp();
        p.topMargin = dp(6);
        return p;
    }

    private int dp(int v) {
        return (int)(
            v*getResources().getDisplayMetrics().density+0.5f
        );
    }
}
