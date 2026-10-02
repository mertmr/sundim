package local.tv.backlight;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Backlight {
    static final String ABSENT = "__absent__";
    static final String[] MODE_KEYS = {
        "picture_auto_backlight", "key_picture_mode_standard_auto_backlight",
        "key_picture_mode_game_auto_backlight", "key_picture_mode_sport_auto_backlight",
        "key_picture_mode_vivid_auto_backlight", "key_picture_mode_movie_auto_backlight",
        "key_picture_mode_energy_saving_auto_backlight", "key_picture_mode_user_auto_backlight",
        "key_picture_mode_others_auto_backlight"
    };
    static final String[] MODES = {
        "AI_PQ", "DOLBY_VISION_BRIGHT", "DOLBY_VISION_DARK", "DOLBY_VISION_GAME",
        "DOLBY_VISION_IQ", "DOLBY_VISION_VIVID", "ENERGY_SAVING", "ENERGY_SAVING_HDR",
        "ENERGY_SAVING_HDR_PLUS", "ENERGY_SAVING_HLG", "FILMMAKER", "FILMMAKER_DOLBY_VISION",
        "FILMMAKER_DOLBY_VISION_IQ", "FILMMAKER_HDR", "GAME", "GAME_HDR", "GAME_HDR_PLUS",
        "GAME_HLG", "HI_BRIGHT", "IMAX", "MOVIE", "MOVIE_HDR", "MOVIE_HDR_PLUS", "MOVIE_HLG",
        "SPORT", "SPORT_HDR", "SPORT_HDR_PLUS", "SPORT_HLG", "STANDARD", "STANDARD_HDR",
        "STANDARD_HDR_PLUS", "STANDARD_HLG", "USER", "USER_HDR", "USER_HDR_PLUS", "USER_HLG",
        "VIVID", "VIVID_HDR", "VIVID_HDR_PLUS", "VIVID_HLG"
    };
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("schedule", 0); }
    static boolean permitted(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    static boolean supported(Context c) {
        return android.os.Build.MANUFACTURER.equalsIgnoreCase("vestel")
                && Settings.Global.getString(c.getContentResolver(), "picture_backlight") != null;
    }
    static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", false); }
    static int desired(Context c) {
        SharedPreferences p = prefs(c);
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        boolean day = p.getBoolean("solar", false)
                ? sun(c).isDay(now.getTimeInMillis())
                : TimeWindow.isDay(minute, p.getInt("dayStart", 480), p.getInt("nightStart", 1260));
        return p.getInt(day ? "dayLevel" : "nightLevel", day ? 60 : 25);
    }
    static SunTimes sun(Context c) {
        SharedPreferences p=prefs(c);
        return SunTimes.forDate(Calendar.getInstance(),Double.parseDouble(p.getString("latitude","41.0082")),
                Double.parseDouble(p.getString("longitude","28.9784")));
    }
    static Map<String, String> originals(Context c) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("picture_backlight", read(c, "picture_backlight"));
        for (String key : MODE_KEYS) values.put(key, read(c, key));
        for (String mode : MODES) for (int source = 0; source <= 1; source++) {
            String key = "backlight_slider_PICTURE_MODE_" + mode + "_" + source;
            values.put(key, read(c, key));
        }
        return values;
    }
    static String read(Context c, String key) {
        String value = Settings.Global.getString(c.getContentResolver(), key);
        return value == null ? ABSENT : value;
    }
    static void write(Context c, String key, String value) {
        if (ABSENT.equals(value)) {
            // Use the provider's deletion operation so absent keys regain their defaults.
            c.getContentResolver().call(Settings.Global.CONTENT_URI, "DELETE_global", key, null);
        } else if (!value.equals(read(c, key))) {
            if (!Settings.Global.putString(c.getContentResolver(), key, value))
                throw new IllegalStateException("Could not update " + key);
        }
    }
    static void enable(Context c) {
        if (!permitted(c)) throw new IllegalStateException("One-time setup permission is missing");
        if (!supported(c)) throw new IllegalStateException("This app requires the tested Vestel backlight service");
        SharedPreferences p = prefs(c);
        if (!p.contains("originals")) {
            p.edit().putString("originals", new JSONObject(originals(c)).toString()).commit();
        }
        p.edit().putBoolean("enabled", true).commit();
        c.startForegroundService(new android.content.Intent(c, ScheduleService.class));
    }
    static void apply(Context c) {
        if (!enabled(c) || !permitted(c)) return;
        String value = Integer.toString(desired(c));
        // Populate remembered levels before turning off content-based Eco modes.
        for (String mode : MODES) for (int source = 0; source <= 1; source++)
            write(c, "backlight_slider_PICTURE_MODE_" + mode + "_" + source, value);
        for (String key : MODE_KEYS) write(c, key, "0");
        write(c, "picture_backlight", value);
        prefs(c).edit().putString("lastError", "").apply();
    }
    static void disable(Context c) {
        prefs(c).edit().putBoolean("enabled", false).commit();
        c.stopService(new android.content.Intent(c, ScheduleService.class));
        restore(c, false);
        // Vestel can save the last manual slider during an Eco-mode transition.
        // Restore remembered values again after that transition has settled.
        new Handler(Looper.getMainLooper()).postDelayed(() -> restore(c, true), 2000);
    }
    static void restore(Context c, boolean finish) {
        if (enabled(c)) return;
        String raw = prefs(c).getString("originals", null);
        if (raw == null) return;
        try {
            JSONObject values = new JSONObject(raw);
            for (String key : MODE_KEYS) write(c, key, values.getString(key));
            java.util.Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key.startsWith("backlight_slider_")) write(c, key, values.getString(key));
            }
            write(c, "picture_backlight", values.getString("picture_backlight"));
            if (finish) prefs(c).edit().remove("originals").commit();
        } catch (Exception e) {
            prefs(c).edit().putString("lastError", "Restore failed: " + e.getMessage()).commit();
        }
    }
}
