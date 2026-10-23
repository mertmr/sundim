package local.tv.backlight;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Backlight {
    /** Global setting the Vestel service reads for the panel backlight. */
    static final String BACKLIGHT = "picture_backlight";
    /** A running service writes this at least every 30 seconds. */
    static final long HEARTBEAT_STALE_MS = 100000L;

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
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** A television is supported when its firmware exposes the backlight key. */
    static boolean supported(Context c) {
        return Settings.Global.getString(c.getContentResolver(), BACKLIGHT) != null;
    }

    static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", false); }

    /**
     * True only when the schedule is enabled <em>and</em> the service has checked
     * in recently. After a force-stop the preference survives but the service does
     * not, so the UI must not claim the schedule is running.
     */
    static boolean running(Context c) {
        return enabled(c) && System.currentTimeMillis() - prefs(c).getLong("heartbeat", 0L) < HEARTBEAT_STALE_MS;
    }

    static void heartbeat(Context c) {
        prefs(c).edit().putLong("heartbeat", System.currentTimeMillis()).apply();
    }

    static String lastError(Context c) { return prefs(c).getString("lastError", ""); }

    /** Seconds since the last successful apply, or -1 when it never ran. */
    static long appliedAgo(Context c) {
        long at = prefs(c).getLong("appliedAt", 0L);
        return at == 0L ? -1L : Math.max(0L, System.currentTimeMillis() - at) / 1000L;
    }

    // ---------------------------------------------------------------- settings

    static String read(Context c, String key) {
        return Settings.Global.getString(c.getContentResolver(), key);
    }

    /** Adapter used by the pure backup/restore logic. */
    static Store store(final Context c) {
        return new Store() {
            public String read(String key) { return Backlight.read(c, key); }
            public void write(String key, String value) { writeGlobal(c, key, value); }
            public void delete(String key) { deleteGlobal(c, key); }
        };
    }

    private static void writeGlobal(Context c, String key, String value) {
        if (value.equals(Settings.Global.getString(c.getContentResolver(), key))) return;
        if (!Settings.Global.putString(c.getContentResolver(), key, value))
            throw new IllegalStateException("Could not update " + key);
    }

    /**
     * Re-sends the backlight value. The firmware only pushes {@link #BACKLIGHT}
     * to the panel when it observes a change, and a standby wake or an input
     * switch can reset the panel while the stored value still matches the
     * schedule. An unchanged value is therefore re-sent through one adjacent
     * step, which is imperceptible but guarantees a real change notification.
     */
    private static void writeBacklight(Context c, String value, int level) {
        if (value.equals(read(c, BACKLIGHT)))
            writeBacklightRaw(c, Integer.toString(level >= Schedule.MAX_LEVEL ? level - 1 : level + 1));
        writeBacklightRaw(c, value);
    }

    private static void writeBacklightRaw(Context c, String value) {
        if (!Settings.Global.putString(c.getContentResolver(), BACKLIGHT, value))
            throw new IllegalStateException("Could not update " + BACKLIGHT);
    }

    /**
     * Deletes through the provider's delete operation so the key regains its
     * platform default, then verifies the key is really gone. Silently leaving
     * an originally-absent key behind would make "restore" incomplete.
     */
    private static void deleteGlobal(Context c, String key) {
        c.getContentResolver().call(Settings.Global.CONTENT_URI, "DELETE_global", key, null);
        if (Settings.Global.getString(c.getContentResolver(), key) != null)
            throw new IllegalStateException("Could not remove " + key);
    }

    static String sliderKey(String mode, int source) {
        return "backlight_slider_PICTURE_MODE_" + mode + "_" + source;
    }

    /** Every key the schedule may write, in the order restore should touch them. */
    static List<String> managedKeys() {
        List<String> keys = new ArrayList<>();
        for (String key : MODE_KEYS) keys.add(key);
        for (String mode : MODES) for (int source = 0; source <= 1; source++) keys.add(sliderKey(mode, source));
        keys.addAll(PictureProfile.keys());
        keys.add(BACKLIGHT); // applied last, matching the order the panel expects
        return keys;
    }

    // ------------------------------------------------------------------ schedule

    private static double coordinate(Context c, String key, double fallback) {
        try { return Double.parseDouble(prefs(c).getString(key, Double.toString(fallback))); }
        catch (Exception e) { return fallback; }
    }

    private static double latitude(Context c) { return Math.max(-89.9, Math.min(89.9, coordinate(c, "latitude", 41.0082))); }
    private static double longitude(Context c) { return Math.max(-180, Math.min(180, coordinate(c, "longitude", 28.9784))); }

    /** Never throws: out-of-range stored coordinates are clamped, not fatal. */
    static SunTimes sun(Context c) {
        return SunTimes.forDate(Calendar.getInstance(), latitude(c), longitude(c));
    }

    private static boolean isDay(Context c) {
        return phase(c) == Schedule.DAY;
    }

    static int phase(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("solar", false)) {
            Calendar now = Calendar.getInstance();
            SunTimes today = sun(c);
            if (today.sunrise == Long.MIN_VALUE)
                return today.polarDay ? Schedule.DAY : Schedule.EVENING;
            Calendar yesterdayCal = (Calendar) now.clone();
            yesterdayCal.add(Calendar.DAY_OF_YEAR, -1);
            Calendar tomorrowCal = (Calendar) now.clone();
            tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);
            SunTimes yesterday = SunTimes.forDate(yesterdayCal, latitude(c), longitude(c));
            SunTimes tomorrow = SunTimes.forDate(tomorrowCal, latitude(c), longitude(c));
            return Schedule.phaseSolar(now.getTimeInMillis(), yesterday, today, tomorrow, lateDelayMs());
        }
        Calendar now = Calendar.getInstance();
        return Schedule.phaseFixed(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
                p.getInt("dayStart", 480), p.getInt("nightStart", 1260), lateStart(c));
    }

    static int lateStart(Context c) {
        SharedPreferences p = prefs(c);
        int late = p.getInt("lateStart", Schedule.DEFAULT_LATE_START);
        int day = p.getInt("dayStart", 480), night = p.getInt("nightStart", 1260);
        if (late != day && late != night) return late;
        // Upgrade path: installs saved before the third stage existed have no
        // lateStart; if the default collides with a custom nightStart, nudge it
        // instead of throwing on every service tick until the user re-saves.
        for (int candidate : new int[]{(night + Schedule.LATE_DELAY_MIN) % 1440,
                (night + 60) % 1440, (night + 1) % 1440}) {
            if (candidate != day && candidate != night) return candidate;
        }
        return late;
    }

    static long lateDelayMs() {
        return (long) Schedule.LATE_DELAY_MIN * 60000L;
    }

    static int desired(Context c) {
        SharedPreferences p = prefs(c);
        return Schedule.level(phase(c), p.getInt("dayLevel", 60), p.getInt("nightLevel", 25));
    }

    /** Milliseconds until the next transition, or -1 when there is none (polar day/night). */
    static long millisUntilNextChange(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("solar", false)) {
            SunTimes today = sun(c);
            if (today.sunrise == Long.MIN_VALUE) return -1L;
            Calendar tomorrowCal = Calendar.getInstance();
            tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);
            SunTimes tomorrow = SunTimes.forDate(tomorrowCal, latitude(c), longitude(c));
            return Schedule.millisUntilNextSolarChange(System.currentTimeMillis(), today, tomorrow, lateDelayMs());
        }
        return Schedule.millisUntilNextFixedChange(Calendar.getInstance(),
                p.getInt("dayStart", 480), p.getInt("nightStart", 1260), lateStart(c));
    }

    // -------------------------------------------------------------- night picture

    static boolean nightPictureEnabled(Context c) { return prefs(c).getBoolean("nightPicture", false); }

    static void setNightPictureEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean("nightPicture", on).commit();
    }

    /** @return only the keys the user chose to override, as key to string value. */
    static Map<String, String> nightPictureProfile(Context c) {
        Map<String, String> profile = new LinkedHashMap<>();
        String raw = prefs(c).getString("nightPictureProfile", null);
        if (raw == null) return profile;
        try {
            JSONObject json = new JSONObject(raw);
            for (Iterator<String> it = json.keys(); it.hasNext(); ) {
                String key = it.next();
                if (PictureProfile.isKnown(key)) profile.put(key, json.optString(key, ""));
            }
        } catch (Exception ignored) { }
        return profile;
    }

    static void saveNightPictureProfile(Context c, Map<String, String> profile) {
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<String, String> entry : profile.entrySet()) {
                if (PictureProfile.isKnown(entry.getKey()) && entry.getValue() != null) {
                    PictureProfile.Spec spec = PictureProfile.spec(entry.getKey());
                    json.put(entry.getKey(), Integer.toString(PictureProfile.clamp(spec, Integer.parseInt(entry.getValue()))));
                }
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid night picture value", e);
        }
        prefs(c).edit().putString("nightPictureProfile", json.toString()).commit();
    }

    // ------------------------------------------------------------------- backup

    private static String encode(Map<String, String> snapshot) {
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<String, String> entry : snapshot.entrySet())
                json.put(entry.getKey(), entry.getValue() == null ? Backup.ABSENT : entry.getValue());
        } catch (Exception e) {
            throw new IllegalStateException("Could not encode settings backup", e);
        }
        return json.toString();
    }

    private static Map<String, String> decode(String raw) {
        Map<String, String> snapshot = new LinkedHashMap<>();
        try {
            JSONObject json = new JSONObject(raw);
            for (Iterator<String> it = json.keys(); it.hasNext(); ) {
                String key = it.next();
                String value = json.optString(key, Backup.ABSENT);
                snapshot.put(key, Backup.ABSENT.equals(value) ? null : value);
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Corrupt settings backup", e);
        }
        return snapshot;
    }

    private static Map<String, String> originals(Context c) {
        String raw = prefs(c).getString("originals", null);
        return raw == null ? Collections.<String, String>emptyMap() : decode(raw);
    }

    // ------------------------------------------------------------------ actions

    static void enable(Context c) {
        if (!permitted(c)) throw new IllegalStateException("One-time setup permission is missing");
        if (!supported(c))
            throw new IllegalStateException("No backlight setting found. Run \"dump\" to inspect this television.");
        SharedPreferences p = prefs(c);
        if (!p.contains("originals"))
            p.edit().putString("originals", encode(Backup.capture(store(c), managedKeys()))).commit();
        p.edit().putBoolean("enabled", true).putLong("heartbeat", 0L).commit();
        c.startForegroundService(new Intent(c, ScheduleService.class));
    }

    static void apply(Context c) {
        if (!enabled(c) || !permitted(c)) return;
        heartbeat(c);
        int current = phase(c);
        SharedPreferences p = prefs(c);
        int level = Schedule.level(current, p.getInt("dayLevel", 60), p.getInt("nightLevel", 25));
        String value = Integer.toString(level);
        Store store = store(c);
        String error = "";
        try {
            // Populate remembered levels before turning off content-based Eco modes.
            for (String mode : MODES) for (int source = 0; source <= 1; source++) store.write(sliderKey(mode, source), value);
            for (String key : MODE_KEYS) store.write(key, "0");
        } catch (Exception e) {
            // One rejected auxiliary key must not keep the panel from reaching
            // the scheduled level; report it and still write the backlight.
            error = String.valueOf(e.getMessage());
        }
        writeBacklight(c, value, level);
        applyPicture(c, store, current != Schedule.DAY);
        SharedPreferences.Editor result = p.edit().putLong("appliedAt", System.currentTimeMillis());
        if (!error.equals(lastError(c))) result.putString("lastError", error);
        result.apply();
    }

    /**
     * Applies the experimental night picture profile at night and returns every
     * managed picture setting to its backed-up value during the day, or when the
     * feature is switched off. Only keys the profile actually names are touched.
     */
    private static void applyPicture(Context c, Store store, boolean night) {
        Map<String, String> originals = originals(c);
        Map<String, String> profile = nightPictureEnabled(c) ? nightPictureProfile(c) : Collections.<String, String>emptyMap();
        for (String key : PictureProfile.keys()) {
            String original = originals.get(key);
            String target = night && profile.containsKey(key) ? profile.get(key) : original;
            String current = store.read(key);
            if (target == null) {
                if (current != null) store.delete(key);
            } else if (!target.equals(current)) {
                store.write(key, target);
            }
        }
    }

    static void disable(Context c) {
        prefs(c).edit().putBoolean("enabled", false).commit();
        c.stopService(new Intent(c, ScheduleService.class));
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
            Backup.restore(store(c), decode(raw), managedKeys());
            if (finish) prefs(c).edit().remove("originals").commit();
        } catch (Exception e) {
            prefs(c).edit().putString("lastError", "Restore failed: " + e.getMessage()).commit();
        }
    }

    /** Human-readable diagnostic of the settings this app depends on. */
    static String dump(Context c) {
        StringBuilder out = new StringBuilder();
        out.append("supported=").append(supported(c)).append('\n');
        out.append("permitted=").append(permitted(c)).append('\n');
        out.append("manufacturer=").append(android.os.Build.MANUFACTURER)
           .append(" model=").append(android.os.Build.MODEL).append('\n');
        out.append(BACKLIGHT).append('=').append(read(c, BACKLIGHT)).append('\n');
        for (String key : MODE_KEYS) out.append(key).append('=').append(read(c, key)).append('\n');
        for (String key : PictureProfile.keys()) out.append(key).append('=').append(read(c, key)).append('\n');
        out.append("backlight_slider_PICTURE_MODE_STANDARD_0=").append(read(c, sliderKey("STANDARD", 0))).append('\n');
        return out.toString();
    }
}
