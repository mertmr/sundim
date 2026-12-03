package local.tv.backlight;

import java.util.Calendar;

/**
 * Pure day/night decision logic shared by the UI, the service and the tests.
 */
public final class Schedule {
    public static final int MIN_LEVEL = 5;
    public static final int MAX_LEVEL = 100;
    /** Late-night level: fixed, unless the evening level is already dimmer. */
    public static final int LATE_LEVEL = 15;
    /** Late-night start for fixed schedules without a stored value (23:00). */
    public static final int DEFAULT_LATE_START = 23 * 60;
    /** Minutes after sunset when late night begins in solar mode. */
    public static final int LATE_DELAY_MIN = 120;
    /** Phases: 0 = day, 1 = evening ("night"), 2 = late night. */
    public static final int DAY = 0;
    public static final int EVENING = 1;
    public static final int LATE = 2;
    private static final long MINUTES_PER_DAY = 24L * 60L;
    private static final long MILLIS_PER_DAY = MINUTES_PER_DAY * 60000L;

    private Schedule() {}

    public static int clampLevel(int level) {
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    /**
     * @param solar      when true the solar result decides, otherwise the fixed window
     * @param sunIsUp    only meaningful in solar mode
     * @param minute     minutes since local midnight
     */
    public static boolean isDay(boolean solar, boolean sunIsUp, int minute, int dayStart, int nightStart) {
        return solar ? sunIsUp : TimeWindow.isDay(minute, dayStart, nightStart);
    }

    public static int level(boolean day, int dayLevel, int nightLevel) {
        return clampLevel(day ? dayLevel : nightLevel);
    }

    public static int level(int phase, int dayLevel, int nightLevel) {
        // Late night must never be brighter than the evening before it.
        if (phase == LATE) return Math.min(LATE_LEVEL, clampLevel(nightLevel));
        if (phase == EVENING) return clampLevel(nightLevel);
        return clampLevel(dayLevel);
    }

    /** Three-stage fixed clock phase; see {@link TimeWindow#phase}. */
    public static int phaseFixed(int minute, int dayStart, int nightStart, int lateStart) {
        return TimeWindow.phase(minute, dayStart, nightStart, lateStart);
    }

    /**
     * Solar phase for an absolute time.
     *
     * @param now            absolute time in millis
     * @param yesterday      yesterday's solar events (may be null on polar transitions)
     * @param today          today's solar events
     * @param tomorrow       tomorrow's solar events (may be null; then no capping)
     * @param lateDelayMs    millis after sunset when late night begins
     * @return DAY, EVENING or LATE
     */
    public static int phaseSolar(long now, SunTimes yesterday, SunTimes today, SunTimes tomorrow, long lateDelayMs) {
        if (today == null) throw new IllegalArgumentException("Today's sun times are required");
        if (today.sunrise == Long.MIN_VALUE) {
            // Polar day/night: no transitions, and per product decision late never
            // applies without a sunset to anchor it.
            return today.polarDay ? DAY : EVENING;
        }
        if (now < today.sunrise) {
            // After midnight but before today's sunrise the late period started yesterday.
            if (yesterday != null && yesterday.sunrise != Long.MIN_VALUE) {
                long lateStart = yesterday.sunset + lateDelayMs;
                if (lateStart < today.sunrise) return now >= lateStart ? LATE : EVENING;
                return EVENING; // delay longer than the night: evening covers it all
            }
            return LATE;
        }
        if (now < today.sunset) return DAY;
        long lateStart = today.sunset + lateDelayMs;
        if (tomorrow != null && tomorrow.sunrise != Long.MIN_VALUE && lateStart >= tomorrow.sunrise)
            return EVENING; // delay longer than the coming night: late never starts
        return now >= lateStart ? LATE : EVENING;
    }

    /**
     * Late-night start actually used by a fixed schedule. A stored value that
     * collides with day or night (for example an install saved before the third
     * stage existed) is nudged instead of failing on every tick.
     */
    public static int resolveLateStart(int lateStart, int dayStart, int nightStart) {
        if (lateStart != dayStart && lateStart != nightStart) return lateStart;
        for (int candidate : new int[]{(nightStart + LATE_DELAY_MIN) % 1440,
                (nightStart + 60) % 1440, (nightStart + 1) % 1440}) {
            if (candidate != dayStart && candidate != nightStart) return candidate;
        }
        return lateStart;
    }

    /** Milliseconds from {@code now} until the next fixed-schedule boundary. */
    public static long millisUntilNextFixedChange(Calendar now, int dayStart, int nightStart) {
        if (dayStart == nightStart) throw new IllegalArgumentException("Start times must differ");
        return millisUntilNextFixedChange(now, dayStart, nightStart, -1);
    }

    /**
     * Milliseconds until the next boundary of a three-stage fixed schedule.
     * Pass a negative {@code lateStart} to keep the legacy two-stage behaviour.
     */
    public static long millisUntilNextFixedChange(Calendar now, int dayStart, int nightStart, int lateStart) {
        if (lateStart < 0) {
            if (dayStart == nightStart) throw new IllegalArgumentException("Start times must differ");
        } else if (dayStart == nightStart || dayStart == lateStart || nightStart == lateStart) {
            throw new IllegalArgumentException("Start times must differ");
        }
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        long intoMinute = now.get(Calendar.SECOND) * 1000L + now.get(Calendar.MILLISECOND);
        long best = Long.MAX_VALUE;
        int[] boundaries = lateStart < 0
                ? new int[]{dayStart, nightStart}
                : new int[]{dayStart, nightStart, lateStart};
        for (int boundary : boundaries) {
            long delta = ((boundary - minute) % (int) MINUTES_PER_DAY + MINUTES_PER_DAY) % MINUTES_PER_DAY;
            long millis = delta * 60000L - intoMinute;
            if (millis <= 0) millis += MILLIS_PER_DAY;
            best = Math.min(best, millis);
        }
        return best;
    }

    /**
     * Milliseconds until the next solar transition (sunrise, sunset or
     * sunset + delay), or -1 when there is none (polar day/night).
     */
    public static long millisUntilNextSolarChange(long now, SunTimes today, SunTimes tomorrow, long lateDelayMs) {
        return millisUntilNextSolarChange(now, null, today, tomorrow, lateDelayMs);
    }

    /**
     * As above, but also counts a late night that started from yesterday's
     * sunset and begins after midnight (late summer sunsets at high latitude).
     */
    public static long millisUntilNextSolarChange(long now, SunTimes yesterday, SunTimes today, SunTimes tomorrow, long lateDelayMs) {
        if (today == null) throw new IllegalArgumentException("Today's sun times are required");
        if (today.sunrise == Long.MIN_VALUE) return -1L;
        long best = Long.MAX_VALUE;
        if (yesterday != null && yesterday.sunrise != Long.MIN_VALUE) {
            long yesterdayLate = yesterday.sunset + lateDelayMs;
            if (yesterdayLate < today.sunrise && yesterdayLate > now) best = yesterdayLate - now;
        }
        long lateStart = today.sunset + lateDelayMs;
        boolean lateCapped = tomorrow != null && tomorrow.sunrise != Long.MIN_VALUE && lateStart >= tomorrow.sunrise;
        long[] candidates = tomorrow != null && tomorrow.sunrise != Long.MIN_VALUE
                ? new long[]{today.sunrise, today.sunset, lateCapped ? Long.MAX_VALUE : lateStart, tomorrow.sunrise}
                : new long[]{today.sunrise, today.sunset, lateStart};
        for (long event : candidates) {
            if (event > now && event != Long.MAX_VALUE) best = Math.min(best, event - now);
        }
        return best == Long.MAX_VALUE ? -1L : best;
    }
}
