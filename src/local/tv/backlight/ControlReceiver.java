package local.tv.backlight;
import android.content.*;
public class ControlReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            String action = i.getStringExtra("command");
            if ("configure".equals(action)) {
                int dayStart = i.getIntExtra("dayStart", 480), nightStart = i.getIntExtra("nightStart", 1260);
                int day = i.getIntExtra("dayLevel", 60), night = i.getIntExtra("nightLevel", 25);
                if (dayStart < 0 || dayStart > 1439 || nightStart < 0 || nightStart > 1439 || dayStart == nightStart
                        || day < 5 || day > 100 || night < 5 || night > 100) throw new IllegalArgumentException("Invalid schedule");
                Backlight.prefs(c).edit().putInt("dayStart", dayStart).putInt("nightStart", nightStart)
                        .putInt("dayLevel", day).putInt("nightLevel", night).commit();
                if (Backlight.enabled(c)) Backlight.enable(c);
            } else if ("enable".equals(action)) Backlight.enable(c);
            else if ("solar".equals(action)) {
                double lat=i.getDoubleExtra("latitude",41.0082),lon=i.getDoubleExtra("longitude",28.9784);
                SunTimes.forDate(java.util.Calendar.getInstance(),lat,lon);
                Backlight.prefs(c).edit().putBoolean("solar",true).putString("latitude",Double.toString(lat)).putString("longitude",Double.toString(lon)).commit();
                if(Backlight.enabled(c)) Backlight.enable(c);
            }
            else if ("disable".equals(action)) {
                PendingResult pending = goAsync();
                Backlight.disable(c);
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    pending.setResultCode(0);
                    pending.setResultData("enabled=false; actual=" + Backlight.read(c, "picture_backlight"));
                    pending.finish();
                }, 2500);
                return;
            }
            setResultCode(0);
            setResultData("enabled=" + Backlight.enabled(c) + "; desired=" + Backlight.desired(c)
                    + "; actual=" + Backlight.read(c, "picture_backlight") + "; error=" + Backlight.prefs(c).getString("lastError", ""));
            if(Backlight.prefs(c).getBoolean("solar",false)) setResultData(getResultData()+"; "+Backlight.sun(c).label(java.util.TimeZone.getDefault()));
        } catch (Exception e) { setResultCode(1); setResultData(e.toString()); }
    }
}
