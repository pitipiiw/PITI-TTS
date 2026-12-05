package com.piw.ttslive;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

public final class TtsConfig {
    public static final String[] KEYS = {"comment","gift","join","follow"};
    public static final String[] TITLES = {"Komentar LIVE","Gift","Join LIVE","Follow"};
    public static final String[] DEFAULTS = {
        "{username} berkomentar: {comment}",
        "Terima kasih {username} atas gift-nya!",
        "Selamat datang {username}, mampir dulu!",
        "Terima kasih {username} sudah follow!"
    };
    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("piw_tts_settings", Context.MODE_PRIVATE);
    }
    public static boolean enabled(Context c, String key) { return p(c).getBoolean(key+"_enabled", true); }
    public static void enabled(Context c, String key, boolean v) { p(c).edit().putBoolean(key+"_enabled",v).apply(); }
    public static String template(Context c, String key) { return p(c).getString(key+"_template", DEFAULTS[index(key)]); }
    public static void template(Context c, String key, String v) { p(c).edit().putString(key+"_template",v).apply(); }
    public static String gender(Context c, String key) { return p(c).getString(key+"_gender","Wanita"); }
    public static void gender(Context c, String key, String v) { p(c).edit().putString(key+"_gender",v).apply(); }
    public static float rate(Context c, String key) { return p(c).getFloat(key+"_rate",1f); }
    public static void rate(Context c, String key, float v) { p(c).edit().putFloat(key+"_rate",v).apply(); }
    public static float volume(Context c, String key) { return p(c).getFloat(key+"_volume",1f); }
    public static void volume(Context c, String key, float v) { p(c).edit().putFloat(key+"_volume",v).apply(); }
    public static int delay(Context c, String key) { return p(c).getInt(key+"_delay",700); }
    public static void delay(Context c, String key, int v) { p(c).edit().putInt(key+"_delay",v).apply(); }
    public static int index(String key) {
        for(int i=0;i<KEYS.length;i++) if(KEYS[i].equals(key)) return i;
        return 0;
    }
    public static String render(String template, String username, String comment, String gift) {
        return template.replace("{username}", username == null ? "Penonton" : username)
                .replace("{comment}", comment == null ? "" : comment)
                .replace("{gift}", gift == null ? "" : gift);
    }
}