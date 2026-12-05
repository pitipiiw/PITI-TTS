package com.piw.ttslive;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.regex.Pattern;

public final class TtsConfig {

    public static final String[] KEYS = {
            "comment", "gift", "join", "follow"
    };

    public static final String[] TITLES = {
            "Komentar LIVE", "Gift", "Join LIVE", "Follow"
    };

    public static final String[] DEFAULTS = {
            "{username} {comment}",
            "Terima kasih {username} atas {gift} nya!",
            "Selamat datang {username}, mampir dulu!",
            "Terima kasih {username} sudah follow!"
    };

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences(
                "piw_tts_settings",
                Context.MODE_PRIVATE
        );
    }

    public static boolean enabled(Context c, String key) {
        return p(c).getBoolean(key + "_enabled", true);
    }

    public static void enabled(Context c, String key, boolean value) {
        p(c).edit().putBoolean(key + "_enabled", value).apply();
    }

    public static String template(Context c, String key) {
        String saved = p(c).getString(
                key + "_template",
                DEFAULTS[index(key)]
        );

        if ("gift".equals(key) &&
                "Terima kasih {username} atas gift-nya!".equals(saved)) {

            saved = DEFAULTS[index(key)];
            template(c, key, saved);
        }

        return saved;
    }

    public static void template(Context c, String key, String value) {
        p(c).edit().putString(key + "_template", value).apply();
    }

    public static String gender(Context c, String key) {
        return p(c).getString(key + "_gender", "Wanita");
    }

    public static void gender(Context c, String key, String value) {
        p(c).edit().putString(key + "_gender", value).apply();
    }

    public static float rate(Context c, String key) {
        return p(c).getFloat(key + "_rate", 1.0f);
    }

    public static void rate(Context c, String key, float value) {
        p(c).edit().putFloat(key + "_rate", value).apply();
    }

    public static float volume(Context c, String key) {
        return p(c).getFloat(key + "_volume", 1.0f);
    }

    public static void volume(Context c, String key, float value) {
        p(c).edit().putFloat(key + "_volume", value).apply();
    }

    public static int delay(Context c, String key) {
        return p(c).getInt(key + "_delay", 700);
    }

    public static void delay(Context c, String key, int value) {
        p(c).edit().putInt(
                key + "_delay",
                Math.max(0, value)
        ).apply();
    }

    public static boolean filterEnabled(Context c) {
        return p(c).getBoolean("profanity_filter_enabled", true);
    }

    public static void filterEnabled(Context c, boolean value) {
        p(c).edit()
                .putBoolean("profanity_filter_enabled", value)
                .apply();
    }

    public static String blockedWords(Context c) {
        return p(c).getString("blocked_words", "");
    }

    public static void blockedWords(Context c, String words) {
        p(c).edit()
                .putString("blocked_words", words == null ? "" : words)
                .apply();
    }

    public static String filterText(Context c, String text) {
        if (text == null || text.isEmpty() || !filterEnabled(c)) {
            return text == null ? "" : text;
        }

        String result = text;
        String words = blockedWords(c);

        if (words.trim().isEmpty()) {
            return result;
        }

        String[] blocked = words.split("[,\\n]");

        for (String word : blocked) {
            word = word.trim();

            if (word.isEmpty()) continue;

            String regex = "(?iu)(?<![\\p{L}\\p{N}_])"
                    + Pattern.quote(word)
                    + "(?![\\p{L}\\p{N}_])";

            result = result.replaceAll(regex, "disensor");
        }

        return result;
    }

    public static int index(String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return i;
            }
        }

        return 0;
    }

    public static String render(
            String template,
            String username,
            String comment,
            String gift
    ) {
        if (template == null) {
            template = "";
        }

        return template
                .replace(
                        "{username}",
                        username == null ? "Penonton" : username
                )
                .replace(
                        "{comment}",
                        comment == null ? "" : comment
                )
                .replace(
                        "{gift}",
                        gift == null ? "" : gift
                );
    }
}
