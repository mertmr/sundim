package local.tv.backlight;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
        if (Backlight.enabled(c)) c.startForegroundService(new Intent(c, ScheduleService.class));
        else if (Backlight.prefs(c).contains("originals")) {
            PendingResult pending = goAsync();
            Backlight.restore(c, false);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                Backlight.restore(c, true); pending.finish();
            }, 2000);
        }
    }
}
