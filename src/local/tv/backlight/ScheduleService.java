package local.tv.backlight;

import android.app.*;
import android.content.*;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;

import java.util.HashSet;
import java.util.Set;

public class ScheduleService extends Service {
    /** Upper bound between checks; scheduled transitions are timed exactly. */
    static final long CHECK_INTERVAL_MS = 30000L;
    /** Lands just after a transition so the new phase is already current. */
    static final long TRANSITION_MARGIN_MS = 1000L;
    /**
     * After a wake or picture-pipeline change the panel may miss the level
     * while the firmware settles, so it is pushed again a few times. These
     * pushes are forced (see Backlight.writeBacklight); the regular check only
     * corrects a wrong setting, so the panel is not stepped every 30 seconds.
     */
    static final long[] FOLLOW_UP_MS = { 750L, 3000L, 8000L };
    /** Debounce for a foreign change to the backlight setting. */
    static final long BACKLIGHT_CHECK_MS = 400L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /**
     * The firmware may answer this app's own backlight write by updating other
     * picture keys; those echoes must not start another apply.
     */
    static final long ECHO_WINDOW_MS = 1500L;

    private ContentObserver observer;
    private long lastApplyAt;
    /** Set by a burst: the next regular apply also re-pushes an unchanged level. */
    private boolean forceNext;
    private BroadcastReceiver receiver;
    private Set<String> ownKeys;

    private final Runnable update = new Runnable() {
        public void run() {
            if (!Backlight.enabled(ScheduleService.this)) { stopSelf(); return; }
            boolean force = forceNext;
            forceNext = false;
            applyNow(force ? "wake/settle" : "check", force);
            handler.removeCallbacks(this);
            handler.postDelayed(this, nextCheckDelay());
        }
    };
    /** One extra apply that does not move the regular check. */
    private final Runnable followUp = new Runnable() {
        public void run() { if (Backlight.enabled(ScheduleService.this)) applyNow("follow-up", true); }
    };
    private final Runnable followUpLate = new Runnable() {
        public void run() { if (Backlight.enabled(ScheduleService.this)) applyNow("follow-up", true); }
    };
    /** Re-applies only if something other than this app moved the backlight. */
    private final Runnable backlightCheck = new Runnable() {
        public void run() {
            if (!Backlight.enabled(ScheduleService.this) || !interactive()) return;
            try {
                if (!Integer.toString(Backlight.desired(ScheduleService.this))
                        .equals(Backlight.read(ScheduleService.this, Backlight.BACKLIGHT))) burst("backlight changed elsewhere");
            } catch (Exception ignored) { }
        }
    };

    private boolean interactive() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
    }

    private void applyNow(String reason, boolean force) {
        if (interactive()) {
            android.util.Log.i("SunDim", "apply (" + reason + ")");
            try { Backlight.apply(this, force); }
            catch (Exception e) { Backlight.prefs(this).edit().putString("lastError", String.valueOf(e.getMessage())).apply(); }
            lastApplyAt = SystemClock.uptimeMillis();
        } else {
            // Still report liveness so the UI does not call a sleeping service interrupted.
            Backlight.heartbeat(this);
        }
    }

    /** Waits for the next transition when it is due before the regular check. */
    private long nextCheckDelay() {
        try {
            long next = Backlight.millisUntilNextChange(this);
            if (next >= 0 && next + TRANSITION_MARGIN_MS < CHECK_INTERVAL_MS) return Math.max(TRANSITION_MARGIN_MS, next + TRANSITION_MARGIN_MS);
        } catch (Exception ignored) { }
        return CHECK_INTERVAL_MS;
    }

    /**
     * Applies shortly, then again while the firmware settles. Repeated events
     * restart the sequence instead of stacking applies.
     */
    private void burst(String reason) {
        android.util.Log.i("SunDim", "burst: " + reason);
        handler.removeCallbacks(update); handler.removeCallbacks(followUp); handler.removeCallbacks(followUpLate);
        forceNext = true;
        handler.postDelayed(update, FOLLOW_UP_MS[0]);
        handler.postDelayed(followUp, FOLLOW_UP_MS[1]);
        handler.postDelayed(followUpLate, FOLLOW_UP_MS[2]);
    }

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

        ownKeys = new HashSet<>(Backlight.managedKeys());
        ownKeys.addAll(PictureProfile.keys());
        observer = new ContentObserver(handler) {
            @Override public void onChange(boolean self) { burst("settings changed"); }
            @Override public void onChange(boolean self, Uri uri) {
                String key = uri == null ? null : uri.getLastPathSegment();
                if (key == null) { burst("settings changed"); return; }
                if (Backlight.BACKLIGHT.equals(key)) {
                    // This app re-sends the level itself, so only a value that
                    // differs from the schedule after things settle counts.
                    handler.removeCallbacks(backlightCheck);
                    handler.postDelayed(backlightCheck, BACKLIGHT_CHECK_MS);
                } else if (!ownKeys.contains(key) && pictureKey(key)
                        && SystemClock.uptimeMillis() - lastApplyAt > ECHO_WINDOW_MS) {
                    // Picture mode, HDR/Dolby mode, format and similar keys are
                    // rewritten by the firmware on input switches and signal
                    // changes, which is when it may reset the panel.
                    burst(key);
                }
            }
        };
        getContentResolver().registerContentObserver(Settings.Global.CONTENT_URI, true, observer);

        receiver = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { burst(i.getAction()); } };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_DREAMING_STOPPED);
        filter.addAction(Intent.ACTION_TIME_CHANGED); filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
    }

    static boolean pictureKey(String key) {
        return key.startsWith("picture_") || key.startsWith("tv_picture_") || key.startsWith("last_live_tv_");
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
