package local.tv.backlight;

import android.content.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** ADB / automation surface. Protected by android.permission.DUMP in the manifest. */
public class ControlReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            String action = i.getStringExtra("command");
            if ("configure".equals(action)) {
                int dayStart = i.getIntExtra("dayStart", 480), nightStart = i.getIntExtra("nightStart", 1260);
                int storedLateStart = Backlight.prefs(c).getInt("lateStart", -1);
                int fallbackLate = storedLateStart >= 0 ? storedLateStart : (nightStart + Schedule.LATE_DELAY_MIN) % 1440;
                if (fallbackLate == dayStart || fallbackLate == nightStart) fallbackLate = Schedule.DEFAULT_LATE_START;
                int lateStart = i.getIntExtra("lateStart", fallbackLate);
                int day = i.getIntExtra("dayLevel", 60), night = i.getIntExtra("nightLevel", 25);
                if (dayStart < 0 || dayStart > 1439 || nightStart < 0 || nightStart > 1439
                        || lateStart < 0 || lateStart > 1439
                        || dayStart == nightStart || dayStart == lateStart || nightStart == lateStart
                        || day < 5 || day > 100 || night < 5 || night > 100)
                    throw new IllegalArgumentException("Invalid schedule");
                Backlight.prefs(c).edit().putInt("dayStart", dayStart).putInt("nightStart", nightStart)
                        .putInt("lateStart", lateStart)
                        .putInt("dayLevel", day).putInt("nightLevel", night).commit();
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("enable".equals(action)) Backlight.enable(c);
            else if ("solar".equals(action)) {
                double lat = i.getDoubleExtra("latitude", 41.0082), lon = i.getDoubleExtra("longitude", 28.9784);
                SunTimes.forDate(java.util.Calendar.getInstance(), lat, lon);
                Backlight.prefs(c).edit().putBoolean("solar", true).putString("latitude", Double.toString(lat)).putString("longitude", Double.toString(lon)).commit();
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("night".equals(action)) {
                Backlight.setNightPictureEnabled(c, i.getBooleanExtra("enabled", true));
                Map<String, String> profile = new LinkedHashMap<>(Backlight.nightPictureProfile(c));
                boolean changed = putIfPresent(profile, PictureProfile.CONTRAST, i, "contrast");
                changed |= putIfPresent(profile, PictureProfile.BRIGHTNESS, i, "brightness");
                changed |= putIfPresent(profile, PictureProfile.GAMMA, i, "gamma");
                changed |= putIfPresent(profile, PictureProfile.COLOR_TEMPERATURE, i, "colorTemperature");
                if (changed) Backlight.saveNightPictureProfile(c, profile);
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("reapply".equals(action)) {
                // Re-sends the current level without stopping the schedule; the
                // firmware is only notified about backlight changes, so this is
                // the quickest way to confirm the panel follows the schedule.
                Backlight.apply(c);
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
            if (Backlight.prefs(c).getBoolean("solar", false)) setResultData(getResultData() + "; " + Backlight.sun(c).label(java.util.TimeZone.getDefault()));
        } catch (Exception e) { setResultCode(1); setResultData(e.toString()); }
    }

    private static boolean putIfPresent(Map<String, String> profile, PictureProfile.Spec spec, Intent i, String extra) {
        if (!i.hasExtra(extra)) return false;
        profile.put(spec.key, Integer.toString(PictureProfile.clamp(spec, i.getIntExtra(extra, spec.fallback))));
        return true;
    }
}
