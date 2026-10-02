package local.tv.backlight;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.*;
import android.widget.*;
import android.view.*;

public class MainActivity extends Activity {
    private EditText dayTime, nightTime;
    private EditText latitude, longitude;
    private Switch solar;
    private TextView sunLabel;
    private TextView dayLabel, nightLabel, status;
    private int dayLevel, nightLevel;
    private Button toggle;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable statusUpdate = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 1000); }
    };
    private int dp(int x) { return (int)(x * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(Color.WHITE); t.setPadding(0, dp(5), 0, dp(5)); return t;
    }
    private Button button(String value, Runnable action) {
        Button b = new Button(this); b.setText(value); b.setOnClickListener(v -> action.run()); return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences p = Backlight.prefs(this);
        dayLevel = p.getInt("dayLevel", 60); nightLevel = p.getInt("nightLevel", 25);
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(Color.rgb(16, 24, 37));
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(48), dp(24), dp(48), dp(24));
        scroll.addView(root); setContentView(scroll);
        root.addView(text("SunDim", 28));
        root.addView(text("Runs on this TV, including while you watch Fire TV over HDMI.", 16));
        status = text("", 16); status.setTextColor(Color.rgb(129, 221, 187)); root.addView(status);
        solar = new Switch(this); solar.setText("Use local sunrise and sunset (calculated offline)"); solar.setTextSize(18);
        solar.setChecked(p.getBoolean("solar",false)); root.addView(solar);
        LinearLayout location=new LinearLayout(this); location.setGravity(Gravity.CENTER_VERTICAL);
        location.addView(text("Latitude / longitude",16),new LinearLayout.LayoutParams(dp(180),-2));
        latitude=coordinate(p.getString("latitude","41.0082")); longitude=coordinate(p.getString("longitude","28.9784"));
        location.addView(latitude,new LinearLayout.LayoutParams(dp(120),-2));location.addView(longitude,new LinearLayout.LayoutParams(dp(120),-2));root.addView(location);
        sunLabel=text("",16);root.addView(sunLabel);
        dayTime = timeField(p.getInt("dayStart", 480)); nightTime = timeField(p.getInt("nightStart", 1260));
        dayLabel = text("", 20); nightLabel = text("", 20);
        root.addView(row("Day begins", dayTime, dayLabel, true));
        root.addView(row("Night begins", nightTime, nightLabel, false));
        root.addView(button("Save times and levels", () -> {
            try { save(); if (Backlight.enabled(this)) Backlight.enable(this); Toast.makeText(this, "Schedule saved", Toast.LENGTH_SHORT).show(); refresh(); }
            catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
        }));
        toggle = button("", () -> {
            try {
                if (Backlight.enabled(this)) { Backlight.disable(this); handler.postDelayed(this::refresh, 2400); }
                else { save(); Backlight.enable(this); }
                refresh();
            } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
        root.addView(toggle);
        root.addView(text("The schedule uses your TV’s local time. While enabled, it controls backlight levels across picture modes. Stop restores the original backlight settings.", 14));
        refresh(); toggle.requestFocus();
    }
    private EditText timeField(int minutes) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(TimeWindow.format(minutes)); e.setTextColor(Color.WHITE); e.setTextSize(19);
        e.setInputType(android.text.InputType.TYPE_CLASS_DATETIME | android.text.InputType.TYPE_DATETIME_VARIATION_TIME); return e;
    }
    private EditText coordinate(String value) {
        EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);e.setTextColor(Color.WHITE);e.setTextSize(18);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);return e;
    }
    private LinearLayout row(String title, EditText time, TextView label, boolean day) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(title, 18), new LinearLayout.LayoutParams(dp(145), -2));
        row.addView(time, new LinearLayout.LayoutParams(dp(110), -2));
        row.addView(label, new LinearLayout.LayoutParams(dp(100), -2));
        row.addView(button("− 5", () -> adjust(day, -5)), new LinearLayout.LayoutParams(dp(80), -2));
        row.addView(button("+ 5", () -> adjust(day, 5)), new LinearLayout.LayoutParams(dp(80), -2)); return row;
    }
    private void adjust(boolean day, int delta) {
        if (day) dayLevel = Math.max(5, Math.min(100, dayLevel + delta));
        else nightLevel = Math.max(5, Math.min(100, nightLevel + delta));
        refresh();
    }
    private void save() {
        int day = TimeWindow.parse(dayTime.getText().toString().trim()), night = TimeWindow.parse(nightTime.getText().toString().trim());
        if (day == night) throw new IllegalArgumentException("Day and night must start at different times");
        double lat=Double.parseDouble(latitude.getText().toString().trim()),lon=Double.parseDouble(longitude.getText().toString().trim());
        SunTimes.forDate(java.util.Calendar.getInstance(),lat,lon);
        Backlight.prefs(this).edit().putBoolean("solar",solar.isChecked()).putString("latitude",Double.toString(lat)).putString("longitude",Double.toString(lon))
                .putInt("dayStart", day).putInt("nightStart", night).putInt("dayLevel", dayLevel).putInt("nightLevel", nightLevel).commit();
    }
    private void refresh() {
        dayLabel.setText(dayLevel + "%"); nightLabel.setText(nightLevel + "%");
        boolean enabled = Backlight.enabled(this);
        boolean automatic=Backlight.prefs(this).getBoolean("solar",false);
        sunLabel.setText(automatic?Backlight.sun(this).label(java.util.TimeZone.getDefault())+" · times update daily":"Fixed times below apply when sunrise/sunset mode is off");
        dayTime.setEnabled(!solar.isChecked());nightTime.setEnabled(!solar.isChecked());
        toggle.setText(enabled ? "Stop schedule and restore original settings" : "Start schedule");
        String error = Backlight.prefs(this).getString("lastError", "");
        status.setText(!Backlight.permitted(this) ? "One-time setup is needed before starting."
                : !error.isEmpty() ? error : enabled ? "Running · current scheduled level " + Backlight.desired(this) + "%"
                : Backlight.prefs(this).contains("originals") ? "Restoring original backlight settings…"
                : "Schedule stopped");
    }
    @Override public void onResume() { super.onResume(); handler.post(statusUpdate); }
    @Override public void onPause() { handler.removeCallbacks(statusUpdate); super.onPause(); }
    @Override public void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
