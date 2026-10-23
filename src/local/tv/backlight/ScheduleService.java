package local.tv.backlight;

import android.app.*;
import android.content.*;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;

public class ScheduleService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ContentObserver observer;
    private BroadcastReceiver receiver;
    private final Runnable update = new Runnable() {
        public void run() {
            if (!Backlight.enabled(ScheduleService.this)) { stopSelf(); return; }
            PowerManager power = (PowerManager)getSystemService(POWER_SERVICE);
            if (power.isInteractive()) {
                try { Backlight.apply(ScheduleService.this); }
                catch (Exception e) { Backlight.prefs(ScheduleService.this).edit().putString("lastError", e.getMessage()).apply(); }
            } else {
                // Still report liveness so the UI does not call a sleeping service interrupted.
                Backlight.heartbeat(ScheduleService.this);
            }
            handler.removeCallbacks(this);
            handler.postDelayed(this, 30000);
        }
    };
    private void refresh() { handler.removeCallbacks(update); handler.postDelayed(update, 750); }
    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel("schedule") == null)
            nm.createNotificationChannel(new NotificationChannel("schedule", "Backlight schedule", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification note = new Notification.Builder(this, "schedule")
                .setSmallIcon(R.drawable.ic_notification).setContentTitle("SunDim is running")
                .setContentText("Day and night levels apply automatically. Open to edit or stop.")
                .setContentIntent(open).setOngoing(true).build();
        startForeground(1, note);
        observer = new ContentObserver(handler) { @Override public void onChange(boolean self) { refresh(); } };
        // Only picture_mode is observed: apply() now re-sends picture_backlight
        // even when it is unchanged, so observing that key would make the
        // service react to its own write every 30 seconds.
        getContentResolver().registerContentObserver(Settings.Global.getUriFor("picture_mode"), false, observer);
        receiver = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { refresh(); } };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_TIME_CHANGED); filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (!Backlight.enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        handler.removeCallbacks(update); handler.post(update);
        return START_STICKY;
    }
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (observer != null) getContentResolver().unregisterContentObserver(observer);
        if (receiver != null) unregisterReceiver(receiver);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
