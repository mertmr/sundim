package local.tv.backlight;

public final class TimeWindow {
    private TimeWindow() {}
    public static boolean isDay(int now, int dayStart, int nightStart) {
        if (dayStart == nightStart) throw new IllegalArgumentException("Start times must differ");
        return dayStart < nightStart ? now >= dayStart && now < nightStart
                : now >= dayStart || now < nightStart;
    }
    /**
     * Three-stage clock window. Day, evening ("night") and late night divide the
     * day circularly; the most recently passed start time wins, so any ordering
     * (including overnight) works. Returns 0 for day, 1 for evening, 2 for late.
     */
    public static int phase(int now, int dayStart, int nightStart, int lateStart) {
        if (dayStart == nightStart || dayStart == lateStart || nightStart == lateStart)
            throw new IllegalArgumentException("Start times must differ");
        int sinceDay = (now - dayStart + 1440) % 1440;
        int sinceNight = (now - nightStart + 1440) % 1440;
        int sinceLate = (now - lateStart + 1440) % 1440;
        if (sinceDay < sinceNight && sinceDay < sinceLate) return 0;
        if (sinceNight < sinceLate) return 1;
        return 2;
    }
    public static int parse(String value) {
        if (!value.matches("\\d{1,2}:\\d{2}")) throw new IllegalArgumentException("Use HH:MM");
        String[] parts = value.split(":");
        int hour = Integer.parseInt(parts[0]), minute = Integer.parseInt(parts[1]);
        if (hour > 23 || minute > 59) throw new IllegalArgumentException("Use a valid 24-hour time");
        return hour * 60 + minute;
    }
    public static String format(int minutes) {
        return String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
