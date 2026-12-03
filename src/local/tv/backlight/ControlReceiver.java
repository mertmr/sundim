package local.tv.backlight;

import android.content.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** ADB / automation surface. Protected by android.permission.DUMP in the manifest. */
public class ControlReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            String action = i.getStringExtra("command");
            SharedPreferences p = Backlight.prefs(c);
            if ("configure".equals(action)) {
                // Anything not passed keeps its stored value, so a single
                // setting can be changed without resetting the others.
                int dayStart = intExtra(i, "dayStart", p.getInt("dayStart", 480));
                int nightStart = intExtra(i, "nightStart", p.getInt("nightStart", 1260));
                int lateStart = intExtra(i, "lateStart", Schedule.resolveLateStart(
                        p.getInt("lateStart", Schedule.DEFAULT_LATE_START), dayStart, nightStart));
                int day = intExtra(i, "dayLevel", p.getInt("dayLevel", 60));
                int night = intExtra(i, "nightLevel", p.getInt("nightLevel", 25));
                if (dayStart < 0 || dayStart > 1439 || nightStart < 0 || nightStart > 1439
                        || lateStart < 0 || lateStart > 1439
                        || dayStart == nightStart || dayStart == lateStart || nightStart == lateStart
                        || day < 5 || day > 100 || night < 5 || night > 100)
                    throw new IllegalArgumentException("Invalid schedule");
                SharedPreferences.Editor edit = Backlight.prefs(c).edit();
                // --ez solar false switches to the fixed times; omitted keeps the current mode.
                if (extra(i, "solar") != null) edit.putBoolean("solar", booleanExtra(i, "solar", true));
                edit.putInt("dayStart", dayStart).putInt("nightStart", nightStart)
                        .putInt("lateStart", lateStart)
                        .putInt("dayLevel", day).putInt("nightLevel", night).commit();
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("enable".equals(action)) Backlight.enable(c);
            else if ("solar".equals(action)) {
                // Coordinates may be sent with --ed, --ef, --ei or --es; missing ones keep the stored value.
                double lat = doubleExtra(i, "latitude", Backlight.latitude(c));
                double lon = doubleExtra(i, "longitude", Backlight.longitude(c));
                SunTimes.forDate(java.util.Calendar.getInstance(), lat, lon);
                Backlight.prefs(c).edit().putBoolean("solar", true).putString("latitude", Double.toString(lat)).putString("longitude", Double.toString(lon)).commit();
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("night".equals(action)) {
                Backlight.setNightPictureEnabled(c, booleanExtra(i, "enabled", Backlight.nightPictureEnabled(c)));
                Map<String, String> profile = new LinkedHashMap<>(Backlight.nightPictureProfile(c));
                boolean changed = putIfPresent(profile, PictureProfile.CONTRAST, i, "contrast");
                changed |= putIfPresent(profile, PictureProfile.BRIGHTNESS, i, "brightness");
                changed |= putIfPresent(profile, PictureProfile.GAMMA, i, "gamma");
                changed |= putIfPresent(profile, PictureProfile.COLOR_TEMPERATURE, i, "colorTemperature");
                if (changed) Backlight.saveNightPictureProfile(c, profile);
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("reapply".equals(action)) {
                // Pushes the current level to the panel again without stopping
                // the schedule, even when the setting already matches.
                Backlight.apply(c, true);
            } else if ("dump".equals(action)) {
                setResultCode(0);
                setResultData(Backlight.dump(c));
                return;
            } else if ("disable".equals(action)) {
                PendingResult pending = goAsync();
                Backlight.disable(c);
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    pending.setResultCode(0);
                    pending.setResultData("enabled=false; actual=" + Backlight.read(c, Backlight.BACKLIGHT));
                    pending.finish();
                }, 2500);
                return;
            } else if (action != null && !"status".equals(action)) {
                throw new IllegalArgumentException("Unknown command: " + action);
            }
            setResultCode(0);
            setResultData("enabled=" + Backlight.enabled(c) + "; running=" + Backlight.running(c)
                    + "; desired=" + Backlight.desired(c)
                    + "; actual=" + Backlight.read(c, Backlight.BACKLIGHT)
                    + "; nightPicture=" + Backlight.nightPictureEnabled(c)
                    + "; applied=" + Backlight.appliedAgo(c) + "s"
                    + "; error=" + Backlight.lastError(c));
            if (p.getBoolean("solar", false)) setResultData(getResultData() + "; " + Backlight.sun(c).label(java.util.TimeZone.getDefault()));
        } catch (Exception e) { setResultCode(1); setResultData(e.toString()); }
    }

    private static boolean putIfPresent(Map<String, String> profile, PictureProfile.Spec spec, Intent i, String extra) {
        if (!i.hasExtra(extra)) return false;
        profile.put(spec.key, Integer.toString(PictureProfile.clamp(spec, intExtra(i, extra, spec.fallback))));
        return true;
    }

    /**
     * Reads a numeric extra whatever type {@code am} sent it as. The typed
     * Intent getters silently return their default on a type mismatch (for
     * example {@code getDoubleExtra} on an {@code --ef} value), which would
     * report success while saving the wrong value.
     */
    private static Object extra(Intent i, String key) {
        return i.getExtras() == null ? null : i.getExtras().get(key);
    }

    static int intExtra(Intent i, String key, int fallback) {
        Object value = extra(i, key);
        if (value == null) return fallback;
        try {
            if (value instanceof Integer || value instanceof Long || value instanceof Short) return ((Number) value).intValue();
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid whole number for " + key + ": " + value);
        }
    }

    static double doubleExtra(Intent i, String key, double fallback) {
        Object value = extra(i, key);
        if (value == null) return fallback;
        try {
            // Float.toString keeps a value such as 40.99f exact instead of 40.9900016784668.
            return Double.parseDouble(value.toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number for " + key + ": " + value);
        }
    }

    static boolean booleanExtra(Intent i, String key, boolean fallback) {
        Object value = extra(i, key);
        if (value == null) return fallback;
        if (value instanceof Boolean) return (Boolean) value;
        String text = value.toString().trim();
        if ("true".equalsIgnoreCase(text) || "1".equals(text)) return true;
        if ("false".equalsIgnoreCase(text) || "0".equals(text)) return false;
        throw new IllegalArgumentException("Invalid true/false for " + key + ": " + value);
    }
}
