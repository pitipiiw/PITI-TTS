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
import android.widget.*;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {

    private EditText username;
    private TextView status;
    private LinearLayout root;

    private final String[][] gifts = {
        {"Rose","1","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/eba3a9bb85c33e017f3648eaf88d7189~tplv-obj.webp"},
        {"TikTok","1","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/802a21ae29f9fae5abe3693de9f874bd~tplv-obj.webp"},
        {"GG","1","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/3f02fa9594bd1495ff4e8aa5ae265eef~tplv-obj.webp"},
        {"Ice Cream Cone","1","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/968820bc85e274713c795a6aef3f7c67~tplv-obj.webp"},
        {"Finger Heart","5","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/a4c4dc437fd3a6632aba149769491f49.png~tplv-obj.webp"},
        {"Perfume","20","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/20b8f61246c7b6032777bb81bf4ee055~tplv-obj.webp"},
        {"Doughnut","30","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/4e7ad6bdf0a1d860c538f38026d4e812~tplv-obj.webp"},
        {"Paper Crane","99","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/0f158a08f7886189cdabf496e8a07c21~tplv-obj.webp"},
        {"Confetti","100","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/cb4e11b3834e149f08e1cdcc93870b26~tplv-obj.webp"},
        {"Sunglasses","199","https://p16-webcast.tiktokcdn.com/img/maliva/webcast-va/08af67ab13a8053269bf539fd27f3873.png~tplv-obj.webp"}
    };

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().setStatusBarColor(Color.rgb(13,20,17));
        getWindow().setNavigationBarColor(Color.rgb(13,20,17));

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS},7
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

        for (int i=0;i<TtsConfig.KEYS.length;i++) {
            addFeature(
                TtsConfig.KEYS[i],
                TtsConfig.TITLES[i]
            );
        }

        sectionTitle("FILTER KATA");

        Switch filter = new Switch(this);
        filter.setText("Aktifkan filter kata kasar");
        filter.setTextColor(Color.WHITE);
        filter.setChecked(TtsConfig.filterEnabled(this));
        filter.setOnCheckedChangeListener((v,on) ->
            TtsConfig.filterEnabled(this,on)
        );
        root.addView(filter,lp());

        EditText blocked = new EditText(this);
        blocked.setHint("Kata yang diblokir, pisahkan dengan koma");
        blocked.setTextColor(Color.WHITE);
        blocked.setHintTextColor(0xFF87978D);
        blocked.setMinLines(2);
        blocked.setText(TtsConfig.blockedWords(this));
        blocked.setBackgroundColor(0xFF24332B);
        root.addView(blocked,lp());

        Button saveFilter = button("SIMPAN FILTER");
        saveFilter.setOnClickListener(v -> {
            TtsConfig.blockedWords(
                this,blocked.getText().toString()
            );
            Toast.makeText(
                this,"Filter disimpan",Toast.LENGTH_SHORT
            ).show();
        });
        root.addView(saveFilter,buttonLp());

        sectionTitle("FLOATING BUTTON");

        TextView overlayInfo = label(
            "Izinkan PIW TTS tampil di atas aplikasi lain agar kontrol mengambang bisa dipakai saat bermain HOK.",
            13,0xFFFFD38A
        );
        root.addView(overlayInfo,lp());

        Button overlay = button("AKTIFKAN IZIN FLOATING BUTTON");
        overlay.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23 &&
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
            "Suara TTS keluar dari audio HP. Suara yang terdengar oleh penonton bergantung pada jalur audio TikTok.",
            12,0xFFB8C8BE
        );
        foot.setPadding(0,dp(20),0,0);
        root.addView(foot,lp());
    }

    private void addFeature(String key,String title) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14),dp(12),dp(14),dp(14));
        card.setBackgroundColor(0xFF1B2922);

        LinearLayout.LayoutParams cp = lp();
        cp.topMargin = dp(12);
        root.addView(card,cp);

        card.addView(label(title,19,0xFF55D99C),lp());

        Switch toggle = new Switch(this);
        toggle.setText("Fitur ON/OFF");
        toggle.setTextColor(Color.WHITE);
        toggle.setChecked(TtsConfig.enabled(this,key));
        toggle.setOnCheckedChangeListener((v,on) ->
            TtsConfig.enabled(this,key,on)
        );
        card.addView(toggle,lp());

        TextView templateLabel = label(
            "Template ucapan (boleh dikosongkan)",
            12,0xFFB8C8BE
        );
        templateLabel.setPadding(0,dp(10),0,dp(4));
        card.addView(templateLabel,lp());

        EditText template = new EditText(this);
        template.setText(TtsConfig.template(this,key));
        template.setHint("Tulis ucapan sesuai keinginan...");
        template.setTextColor(Color.WHITE);
        template.setHintTextColor(0xFF87978D);
        template.setMinLines(2);
        template.setGravity(Gravity.TOP);
        template.setPadding(dp(10),dp(8),dp(10),dp(8));
        template.setBackgroundColor(0xFF26382E);
        card.addView(template,lp());

        card.addView(label(
            "Variabel: {username}  {comment}  {gift}",
            11,0xFF91A99A
        ),lp());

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

        addSeek(card,"Kecepatan",0.5f,2.0f,
            TtsConfig.rate(this,key),
            v -> TtsConfig.rate(this,key,v));

        addSeek(card,"Volume",0f,1f,
            TtsConfig.volume(this,key),
            v -> TtsConfig.volume(this,key,v));

        addDelay(card,key);

        if (key.equals("gift")) {
            addGiftTest(card,template,gender);
        } else {
            Button preview = button("PREVIEW TTS "+title.toUpperCase());

            preview.setOnClickListener(v -> {
                String text = template.getText().toString();

                if (text.trim().isEmpty()) {
                    Toast.makeText(
                        this,"Isi template terlebih dahulu",
                        Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                TtsConfig.template(this,key,text);
                TtsConfig.gender(
                    this,key,gender.getSelectedItem().toString()
                );

                String demo;

                if (key.equals("comment")) {
                    demo = TtsConfig.render(
                        text,"Piti Piw","Halo, ini tes komentar",""
                    );
                } else {
                    demo = TtsConfig.render(
                        text,"Piti Piw","",""
                    );
                }

                playPreview(key,demo);
            });

            card.addView(preview,buttonLp());
        }

        Button save = button("SIMPAN PENGATURAN "+title.toUpperCase());

        save.setOnClickListener(v -> {
            TtsConfig.template(
                this,key,template.getText().toString()
            );
            TtsConfig.gender(
                this,key,gender.getSelectedItem().toString()
            );

            Toast.makeText(
                this,"Pengaturan "+title+" disimpan",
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
        TextView heading = label(
            "PILIH GIFT UNTUK TES",
            14,0xFF55D99C
        );
        heading.setPadding(0,dp(12),0,dp(8));
        card.addView(heading,lp());

        TextView selectedInfo = label(
            "Gift dipilih: Rose",
            14,Color.WHITE
        );
        selectedInfo.setPadding(0,dp(8),0,dp(8));
        card.addView(selectedInfo,lp());

        final String[] selectedGift = {"Rose"};

        android.widget.GridLayout grid =
            new android.widget.GridLayout(this);
        grid.setColumnCount(3);

        for (int i=0;i<gifts.length;i++) {

            final String giftName = gifts[i][0];

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(5),dp(8),dp(5),dp(8));
            item.setBackgroundColor(0xFF26382E);

            android.widget.GridLayout.LayoutParams gp =
                new android.widget.GridLayout.LayoutParams();

            gp.width = 0;
            gp.height = dp(125);
            gp.columnSpec =
                android.widget.GridLayout.spec(i%3,1f);
            gp.rowSpec =
                android.widget.GridLayout.spec(i/3);
            gp.setMargins(dp(3),dp(3),dp(3),dp(3));

            grid.addView(item,gp);

            ImageView icon = new ImageView(this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);

            LinearLayout.LayoutParams ip =
                new LinearLayout.LayoutParams(dp(55),dp(55));

            item.addView(icon,ip);

            loadGiftIcon(icon,gifts[i][2]);

            TextView name = label(giftName,12,Color.WHITE);
            name.setGravity(Gravity.CENTER);
            item.addView(name,lp());

            TextView price = label(
                gifts[i][1]+" koin",
                11,0xFFFFD38A
            );
            price.setGravity(Gravity.CENTER);
            item.addView(price,lp());

            item.setOnClickListener(v -> {
                selectedGift[0] = giftName;
                selectedInfo.setText(
                    "Gift dipilih: "+giftName
                );

                Toast.makeText(
                    this,giftName+" dipilih",
                    Toast.LENGTH_SHORT
                ).show();
            });
        }

        card.addView(grid,lp());

        EditText sender = new EditText(this);
        sender.setSingleLine(true);
        sender.setText("Piti Piw");
        sender.setHint("Nama pengirim gift");
        sender.setTextColor(Color.WHITE);
        sender.setHintTextColor(0xFF87978D);
        sender.setBackgroundColor(0xFF26382E);
        card.addView(sender,buttonLp());

        Button test = button("TES GIFT TANPA KOIN");

        test.setOnClickListener(v -> {

            String user = sender.getText().toString().trim();
            String text = template.getText().toString();

            if (user.isEmpty()) {
                sender.setError("Isi nama pengirim");
                return;
            }

            if (text.trim().isEmpty()) {
                Toast.makeText(
                    this,"Isi template Gift terlebih dahulu",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }

            TtsConfig.template(this,"gift",text);
            TtsConfig.gender(
                this,"gift",
                gender.getSelectedItem().toString()
            );

            String demo = TtsConfig.render(
                text,user,"",selectedGift[0]
            );

            playPreview("gift",demo);

            Toast.makeText(
                this,"Tes "+selectedGift[0],
                Toast.LENGTH_SHORT
            ).show();
        });

        card.addView(test,buttonLp());
    }

    private void loadGiftIcon(ImageView image,String imageUrl) {

        new android.os.AsyncTask<Void,Void,Bitmap>() {

            protected Bitmap doInBackground(Void... v) {
                try {
                    URL url = new URL(imageUrl);
                    HttpURLConnection connection =
                        (HttpURLConnection)url.openConnection();

                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(10000);
                    connection.setDoInput(true);
                    connection.connect();

                    Bitmap bitmap = BitmapFactory.decodeStream(
                        connection.getInputStream()
                    );

                    connection.disconnect();
                    return bitmap;

                } catch(Exception e) {
                    return null;
                }
            }

            protected void onPostExecute(Bitmap bitmap) {
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                } else {
                    image.setImageResource(
                        android.R.drawable.ic_menu_gallery
                    );
                }
            }

        }.execute();
    }

    private void playPreview(String key,String text) {
        if (text == null || text.trim().isEmpty()) return;

        Intent test = new Intent(this,LiveReaderService.class);
        test.setAction(LiveReaderService.ACTION_PREVIEW);
        test.putExtra("feature",key);
        test.putExtra("text",text);

        startService(test);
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

                    if (user) save.save(val);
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
                    t.setText("Jeda antarbacaan: "+p+" ms");

                    if (u) {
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

        if (n.isEmpty()) {
            username.setError("Masukkan username TikTok");
            return;
        }

        getPreferences(0).edit()
            .putString("username",n)
            .apply();

        Intent i = new Intent(this,LiveReaderService.class);
        i.setAction(LiveReaderService.ACTION_START);
        i.putExtra("username",n);

        if (Build.VERSION.SDK_INT >= 26) {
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
