package local.tv.backlight;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TimeZone;

public class MainActivity extends Activity {
    private static final PictureProfile.Spec[] NIGHT_SPECS = {
        PictureProfile.CONTRAST, PictureProfile.BRIGHTNESS,
        PictureProfile.GAMMA, PictureProfile.COLOR_TEMPERATURE
    };

    private EditText dayTime, nightTime, lateTime;
    private EditText latitude, longitude;
    private Switch solar, nightPicture;
    private TextView sunLabel;
    private TextView dayLabel, nightLabel, lateLabel, status;
    private final TextView[] nightLabels = new TextView[NIGHT_SPECS.length];
    private final int[] nightLevels = new int[NIGHT_SPECS.length];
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
    private LinearLayout row() { LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); return r; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences p = Backlight.prefs(this);
        dayLevel = Schedule.clampLevel(p.getInt("dayLevel", 60));
        nightLevel = Schedule.clampLevel(p.getInt("nightLevel", 25));
        Map<String, String> profile = Backlight.nightPictureProfile(this);
        for (int i = 0; i < NIGHT_SPECS.length; i++) {
            int value = NIGHT_SPECS[i].fallback;
            String stored = profile.get(NIGHT_SPECS[i].key);
            try { if (stored != null) value = Integer.parseInt(stored); } catch (Exception ignored) { }
            nightLevels[i] = PictureProfile.clamp(NIGHT_SPECS[i], value);
        }

        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(Color.rgb(16, 24, 37));
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(48), dp(24), dp(48), dp(24));
        scroll.addView(root); setContentView(scroll);
        root.addView(text("SunDim", 28));
        root.addView(text("Runs on this TV, including while you watch Fire TV over HDMI.", 16));
        status = text("", 16); status.setTextColor(Color.rgb(129, 221, 187)); root.addView(status);

        solar = new Switch(this); solar.setText("Use local sunrise and sunset (calculated offline)"); solar.setTextSize(18);
        solar.setChecked(p.getBoolean("solar", false)); root.addView(solar);
        LinearLayout location = row();
        location.addView(text("Latitude / longitude", 16), new LinearLayout.LayoutParams(dp(180), -2));
        latitude = coordinate(p.getString("latitude", "41.0082")); longitude = coordinate(p.getString("longitude", "28.9784"));
        location.addView(latitude, new LinearLayout.LayoutParams(dp(120), -2)); location.addView(longitude, new LinearLayout.LayoutParams(dp(120), -2)); root.addView(location);
        sunLabel = text("", 16); root.addView(sunLabel);

        dayTime = timeField(p.getInt("dayStart", 480)); nightTime = timeField(p.getInt("nightStart", 1260));
        lateTime = timeField(Backlight.lateStart(this));
        dayLabel = text("", 20); nightLabel = text("", 20); lateLabel = text("", 20);
        root.addView(levelRow("Day begins", dayTime, dayLabel, Schedule.DAY));
        root.addView(levelRow("Night begins", nightTime, nightLabel, Schedule.EVENING));
        root.addView(lateRow());

        root.addView(text("Night picture (experimental)", 20));
        root.addView(text("After sunset the app can also dim and warm the picture the same way the TV's own menu does. Defaults change nothing; values are restored at sunrise, when this is switched off, and when the schedule stops.", 14));
        nightPicture = new Switch(this); nightPicture.setText("Apply a night picture profile"); nightPicture.setTextSize(18);
        nightPicture.setChecked(p.getBoolean("nightPicture", false));
        root.addView(nightPicture);
        for (int i = 0; i < NIGHT_SPECS.length; i++) root.addView(nightRow(i));
        nightPicture.setOnCheckedChangeListener((v, checked) -> {
            Backlight.setNightPictureEnabled(this, checked);
            refreshNightRows();
            if (Backlight.enabled(this)) { try { Backlight.enable(this); } catch (Exception ignored) { } }
        });

        root.addView(button("Save times, levels and night picture", () -> {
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
        root.addView(text("The schedule uses your TV’s local time. While enabled, it controls backlight levels across picture modes. Stop restores the original backlight and picture settings.", 14));
        refreshNightRows(); refresh(); toggle.requestFocus();
    }

    private EditText timeField(int minutes) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(TimeWindow.format(minutes)); e.setTextColor(Color.WHITE); e.setTextSize(19);
        e.setInputType(android.text.InputType.TYPE_CLASS_DATETIME | android.text.InputType.TYPE_DATETIME_VARIATION_TIME); return e;
    }
    private EditText coordinate(String value) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(value); e.setTextColor(Color.WHITE); e.setTextSize(18);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }
    /** Late night is fixed at 15% (or the night level when lower): a time row with a static label, no steppers. */
    private LinearLayout lateRow() {
        LinearLayout row = row();
        row.addView(text("Late night begins", 18), new LinearLayout.LayoutParams(dp(145), -2));
        row.addView(lateTime, new LinearLayout.LayoutParams(dp(110), -2));
        row.addView(lateLabel, new LinearLayout.LayoutParams(dp(100), -2));
        return row;
    }
    private LinearLayout levelRow(String title, EditText time, TextView label, int phase) {
        LinearLayout row = row();
        row.addView(text(title, 18), new LinearLayout.LayoutParams(dp(145), -2));
        row.addView(time, new LinearLayout.LayoutParams(dp(110), -2));
        row.addView(label, new LinearLayout.LayoutParams(dp(100), -2));
        row.addView(button("− 5", () -> adjust(phase, -5)), new LinearLayout.LayoutParams(dp(80), -2));
        row.addView(button("+ 5", () -> adjust(phase, 5)), new LinearLayout.LayoutParams(dp(80), -2)); return row;
    }
    private LinearLayout nightRow(final int index) {
        PictureProfile.Spec spec = NIGHT_SPECS[index];
        LinearLayout row = row();
        row.addView(text(spec.label, 18), new LinearLayout.LayoutParams(dp(145), -2));
        nightLabels[index] = text("", 20);
        row.addView(nightLabels[index], new LinearLayout.LayoutParams(dp(110), -2));
        int step = spec.max <= 10 ? 1 : 5;
        row.addView(button("− " + step, () -> adjustNight(index, -step)), new LinearLayout.LayoutParams(dp(80), -2));
        row.addView(button("+ " + step, () -> adjustNight(index, step)), new LinearLayout.LayoutParams(dp(80), -2));
        return row;
    }
    private void adjust(int phase, int delta) {
        if (phase == Schedule.EVENING) nightLevel = Schedule.clampLevel(nightLevel + delta);
        else dayLevel = Schedule.clampLevel(dayLevel + delta);
        refresh();
    }
    private void adjustNight(int index, int delta) {
        nightLevels[index] = PictureProfile.clamp(NIGHT_SPECS[index], nightLevels[index] + delta);
        refreshNightRows();
    }
    private void refreshNightRows() {
        boolean on = nightPicture != null && nightPicture.isChecked();
        for (int i = 0; i < NIGHT_SPECS.length; i++) nightLabels[i].setText(nightLevels[i] + (on ? "" : " (off)"));
    }

    private double coordinateValue(EditText field, String name) {
        try { return Double.parseDouble(field.getText().toString().trim()); }
        catch (Exception e) { throw new IllegalArgumentException("Enter a numeric " + name); }
    }

    private void save() {
        SharedPreferences.Editor edit = Backlight.prefs(this).edit();
        if (solar.isChecked()) {
            // Fixed times are disabled and irrelevant in solar mode, so they are not validated.
            double lat = coordinateValue(latitude, "latitude"), lon = coordinateValue(longitude, "longitude");
            SunTimes.forDate(Calendar.getInstance(), lat, lon);
            edit.putBoolean("solar", true).putString("latitude", Double.toString(lat)).putString("longitude", Double.toString(lon));
        } else {
            int day = TimeWindow.parse(dayTime.getText().toString().trim());
            int night = TimeWindow.parse(nightTime.getText().toString().trim());
            int late = TimeWindow.parse(lateTime.getText().toString().trim());
            if (day == night || day == late || night == late)
                throw new IllegalArgumentException("Day, night and late night must start at different times");
            edit.putBoolean("solar", false).putInt("dayStart", day).putInt("nightStart", night).putInt("lateStart", late);
        }
        edit.putInt("dayLevel", Schedule.clampLevel(dayLevel)).putInt("nightLevel", Schedule.clampLevel(nightLevel));
        edit.putBoolean("nightPicture", nightPicture.isChecked());
        edit.commit();
        Map<String, String> profile = new LinkedHashMap<>();
        for (int i = 0; i < NIGHT_SPECS.length; i++) profile.put(NIGHT_SPECS[i].key, Integer.toString(nightLevels[i]));
        Backlight.saveNightPictureProfile(this, profile);
    }

    private String countdown() {
        long millis = Backlight.millisUntilNextChange(this);
        if (millis <= 0) return "no upcoming change";
        long minutes = millis / 60000;
        return "next change in " + (minutes >= 60 ? (minutes / 60) + " h " + (minutes % 60) + " min" : minutes + " min");
    }

    private void refresh() {
        dayLabel.setText(dayLevel + "%"); nightLabel.setText(nightLevel + "%"); lateLabel.setText(Schedule.level(Schedule.LATE, dayLevel, nightLevel) + "%");
        boolean enabled = Backlight.enabled(this);
        boolean automatic = Backlight.prefs(this).getBoolean("solar", false);
        if (automatic) {
            try { sunLabel.setText(Backlight.sun(this).label(TimeZone.getDefault()) + " · late night +" + Schedule.LATE_DELAY_MIN + " min · times update daily"); }
            catch (Exception e) { sunLabel.setText("Sunrise/sunset unavailable — check latitude and longitude"); }
        } else {
            sunLabel.setText("Fixed times below apply when sunrise/sunset mode is off");
        }
        dayTime.setEnabled(!automatic); nightTime.setEnabled(!automatic);
        lateTime.setEnabled(!automatic);
        toggle.setText(enabled ? "Stop schedule and restore original settings" : "Start schedule");
        try {
            String error = Backlight.lastError(this);
            String state;
            if (!Backlight.permitted(this)) state = "One-time setup is needed before starting.";
            else if (!error.isEmpty()) state = error;
            else if (Backlight.running(this)) state = "Running · level " + Backlight.desired(this) + "% · " + countdown();
            else if (enabled) state = "Schedule is enabled but not running (force-stop or update). Press Start schedule.";
            else if (Backlight.restorePending(this)) state = "Restoring original backlight settings…";
            else state = "Schedule stopped";
            status.setText(state);
        } catch (Exception e) {
            status.setText("Check the schedule settings: " + e.getMessage());
        }
    }

    @Override public void onResume() { super.onResume(); handler.post(statusUpdate); }
    @Override public void onPause() { handler.removeCallbacks(statusUpdate); super.onPause(); }
    @Override public void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
}
