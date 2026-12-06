package com.piw.tts;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.piw.ttslive.LiveReaderService;

public class MainActivity extends Activity {

    EditText username, joinPhrase, followPhrase, blockedWords;
    SeekBar speed, volume, delay;
    Spinner voice;
    TextView status;
    Button toggle;

    SharedPreferences prefs;
    boolean running = false;
    boolean dark = false;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        prefs = getSharedPreferences("piw", MODE_PRIVATE);
        dark = prefs.getBoolean("dark", false);

        buildUi();

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS},
                9
            );
        }
    }

    int bg() {
        return dark ? 0xFF121212 : 0xFFF5F5F5;
    }

    int fg() {
        return dark ? 0xFFFFFFFF : 0xFF171717;
    }

    TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(fg());
        t.setTextSize(14);
        t.setPadding(0, 12, 0, 5);
        return t;
    }

    EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(fg());
        e.setHintTextColor(dark ? 0xFF999999 : 0xFF777777);
        return e;
    }

    void buildUi() {

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg());

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(22, 20, 22, 28);

        scroll.addView(page);

        TextView logo = new TextView(this);
        logo.setText("PT");
        logo.setTextSize(38);
        logo.setTypeface(null, 1);
        logo.setTextColor(0xFF26A69A);
        logo.setGravity(Gravity.CENTER);
        page.addView(logo);

        TextView title = new TextView(this);
        title.setText("PIW TTS");
        title.setTextSize(24);
        title.setTypeface(null, 1);
        title.setTextColor(fg());
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        status = label("Status: Belum terhubung");
        status.setTextSize(15);
        page.addView(status);

        page.addView(label("USERNAME TIKTOK LIVE"));

        username = edit(
            "@username TikTok (tanpa password)",
            prefs.getString("username", "")
        );

        page.addView(username);

        toggle = new Button(this);
        toggle.setText("▶ MULAI BACA LIVE");
        toggle.setOnClickListener(v -> startStop());
        page.addView(toggle);

        page.addView(label("PENGATURAN SUARA"));

        voice = new Spinner(this);

        String[] voices = {
            "Suara sistem (default)",
            "Pria 1 (jika tersedia)",
            "Pria 2 (jika tersedia)",
            "Wanita 1 (jika tersedia)",
            "Wanita 2 (jika tersedia)"
        };

        voice.setAdapter(
            new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                voices
            )
        );

        voice.setSelection(prefs.getInt("voice", 0));
        page.addView(voice);

        speed = seek(
            page,
            "Kecepatan bicara",
            50,
            200,
            prefs.getInt("speed", 100)
        );

        volume = seek(
            page,
            "Volume suara",
            0,
            100,
            prefs.getInt("volume", 100)
        );

        delay = seek(
            page,
            "Jeda antar bacaan (detik)",
            0,
            10,
            prefs.getInt("delay", 1)
        );

        page.addView(label("PESAN OTOMATIS"));

        joinPhrase = edit(
            "Pesan saat penonton masuk",
            prefs.getString("join", "Selamat datang di live!")
        );

        page.addView(label("Pesan Join LIVE"));
        page.addView(joinPhrase);

        followPhrase = edit(
            "Pesan saat ada follower baru",
            prefs.getString("follow", "Terima kasih sudah follow!")
        );

        page.addView(label("Pesan Follow"));
        page.addView(followPhrase);

        page.addView(label("FILTER KATA KASAR"));

        blockedWords = edit(
            "Pisahkan kata dengan koma",
            prefs.getString(
                "blocked",
                "anjing,bangsat,bodoh,tolol"
            )
        );

        page.addView(blockedWords);

        Button test = new Button(this);
        test.setText("▶ TES SUARA");

        test.setOnClickListener(v -> {
            saveSettings();

            Intent i = new Intent(
                this,
                LiveReaderService.class
            );

            i.setAction(LiveReaderService.ACTION_PREVIEW);
            i.putExtra("feature", "comment");
            i.putExtra("text", "Tes suara PIW TTS");

            startService(i);
        });

        page.addView(test);

        Button theme = new Button(this);

        theme.setText(
            dark ? "Ganti ke Light Mode" : "Ganti ke Dark Mode"
        );

        theme.setOnClickListener(v -> {
            saveSettings();
            dark = !dark;
            prefs.edit().putBoolean("dark", dark).apply();
            buildUi();
        });

        page.addView(theme);

        TextView note = label(
            "Catatan: suara terdengar di HP belum tentu masuk " +
            "ke audio LIVE TikTok. Perlu tes dengan akun penonton " +
            "kedua. Aplikasi ini bukan aplikasi resmi TikTok."
        );

        note.setTextSize(12);
        page.addView(note);

        setContentView(scroll);
    }

    SeekBar seek(
        LinearLayout p,
        String title,
        int min,
        int max,
        int value
    ) {

        p.addView(label(title));

        SeekBar s = new SeekBar(this);

        s.setMax(max - min);

        s.setProgress(
            Math.max(0, Math.min(max - min, value - min))
        );

        s.setTag(min);

        p.addView(s);

        return s;
    }

    void saveSettings() {

        prefs.edit()
            .putString(
                "username",
                username.getText().toString().trim().replace("@", "")
            )
            .putString("join", joinPhrase.getText().toString())
            .putString("follow", followPhrase.getText().toString())
            .putString("blocked", blockedWords.getText().toString())
            .putInt("voice", voice.getSelectedItemPosition())
            .putInt("speed", speed.getProgress() + 50)
            .putInt("volume", volume.getProgress())
            .putInt("delay", delay.getProgress())
            .apply();
    }

    void startStop() {

        saveSettings();

        String name = username.getText()
            .toString()
            .trim()
            .replace("@", "");

        if (!running) {

            if (name.isEmpty()) {
                username.setError("Isi username TikTok LIVE");
                return;
            }

            Intent i = new Intent(
                this,
                LiveReaderService.class
            );

            i.setAction(LiveReaderService.ACTION_START);
            i.putExtra("username", name);

            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }

            running = true;
            toggle.setText("■ STOP BACA LIVE");

            status.setText(
                "Status: Menghubungkan ke @" + name
            );

        } else {

            Intent i = new Intent(
                this,
                LiveReaderService.class
            );

            i.setAction(LiveReaderService.ACTION_STOP);
            startService(i);

            running = false;
            toggle.setText("▶ MULAI BACA LIVE");
            status.setText("Status: Dihentikan");
        }
    }
}
