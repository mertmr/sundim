import local.tv.backlight.PictureProfile;
import local.tv.backlight.Schedule;
import local.tv.backlight.SunTimes;

import java.util.Calendar;
import java.util.TimeZone;

public class ScheduleTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        levels();
        windows();
        countdown();
        threeStage();
        solarThreeStage();
        pictureProfileBounds();
        System.out.println("Schedule level, window, countdown and clamping checks passed.");
    }

    static void levels() {
        check(Schedule.clampLevel(0) == 5, "floor level");
        check(Schedule.clampLevel(4) == 5, "clamps below floor");
        check(Schedule.clampLevel(50) == 50, "keeps valid level");
        check(Schedule.clampLevel(101) == 100, "clamps above ceiling");
        check(Schedule.level(true, 200, 25) == 100, "day level clamped");
        check(Schedule.level(false, 60, 0) == 5, "night level clamped");
        check(Schedule.level(Schedule.DAY, 60, 25) == 60, "three-stage day");
        check(Schedule.level(Schedule.EVENING, 60, 25) == 25, "three-stage evening");
        check(Schedule.level(Schedule.LATE, 60, 25) == 15, "three-stage late fixed at 15");
        check(Schedule.level(Schedule.LATE, 60, 10) == 10, "late never brighter than a dimmer night");
        check(Schedule.level(Schedule.LATE, 60, 0) == 5, "late follows clamped night");
        check(Schedule.LATE_LEVEL == 15, "late fixed at 15");
        check(Schedule.LATE_DELAY_MIN == 120, "delay fixed at 120");
    }

    static void windows() {
        check(Schedule.isDay(false, false, 480, 480, 1260), "fixed day starts at boundary");
        check(Schedule.isDay(false, true, 480, 480, 1260), "fixed mode ignores sun");
        check(Schedule.isDay(true, true, 0, 480, 1260), "solar mode ignores clock window");
        check(!Schedule.isDay(true, false, 720, 480, 1260), "solar night");
        check(Schedule.isDay(false, false, 60, 1260, 480), "overnight window");
    }

    static void countdown() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear(); c.set(2026, Calendar.OCTOBER, 2, 7, 59, 58);
        long toDay = Schedule.millisUntilNextFixedChange(c, 480, 1260);
        check(toDay == 2000L, "two seconds to day boundary, got " + toDay);
        c.set(2026, Calendar.OCTOBER, 2, 8, 0, 0);
        long full = Schedule.millisUntilNextFixedChange(c, 480, 1260);
        check(full == 13 * 60 * 60000L, "boundary rolls to 21:00, got " + full);
        c.set(2026, Calendar.OCTOBER, 2, 23, 0, 0);
        long overnight = Schedule.millisUntilNextFixedChange(c, 1260, 480);
        check(overnight == 9 * 60 * 60000L, "overnight countdown reaches 08:00, got " + overnight);
        try { Schedule.millisUntilNextFixedChange(c, 60, 60); throw new AssertionError("equal times accepted"); }
        catch (IllegalArgumentException expected) { }
    }

    static void threeStage() {
        check(Schedule.phaseFixed(480, 480, 1260, 1380) == Schedule.DAY, "day at boundary");
        check(Schedule.phaseFixed(1259, 480, 1260, 1380) == Schedule.DAY, "day before night");
        check(Schedule.phaseFixed(1260, 480, 1260, 1380) == Schedule.EVENING, "evening at boundary");
        check(Schedule.phaseFixed(1379, 480, 1260, 1380) == Schedule.EVENING, "evening before late");
        check(Schedule.phaseFixed(1380, 480, 1260, 1380) == Schedule.LATE, "late at boundary");
        check(Schedule.phaseFixed(0, 480, 1260, 1380) == Schedule.LATE, "late after midnight");
        check(Schedule.phaseFixed(479, 480, 1260, 1380) == Schedule.LATE, "late before day");
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear(); c.set(2026, Calendar.OCTOBER, 2, 22, 59, 58);
        long toLate = Schedule.millisUntilNextFixedChange(c, 480, 1260, 1380);
        check(toLate == 2000L, "two seconds to late boundary, got " + toLate);
        c.clear(); c.set(2026, Calendar.OCTOBER, 2, 23, 0, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long toDay = Schedule.millisUntilNextFixedChange(c, 480, 1260, 1380);
        check(toDay == 9 * 60 * 60000L, "late countdown reaches 08:00, got " + toDay);
        try { Schedule.millisUntilNextFixedChange(c, 60, 120, 60); throw new AssertionError("equal times accepted"); }
        catch (IllegalArgumentException expected) { }
        check(Schedule.resolveLateStart(1380, 480, 1260) == 1380, "valid late kept");
        check(Schedule.resolveLateStart(1380, 480, 1380) == 60, "late colliding with night nudged");
        check(Schedule.resolveLateStart(480, 480, 1260) == 1380, "late colliding with day nudged");
    }

    static Calendar date(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul"));
        c.clear(); c.set(y, m - 1, d, 12, 0);
        return c;
    }

    static void solarThreeStage() {
        Calendar base = date(2026, 10, 2);
        SunTimes yesterday = SunTimes.forDate(date(2026, 10, 1), 41.0082, 28.9784);
        SunTimes today = SunTimes.forDate(base, 41.0082, 28.9784);
        Calendar tomorrowCal = date(2026, 10, 3);
        SunTimes tomorrow = SunTimes.forDate(tomorrowCal, 41.0082, 28.9784);
        long delay = 120L * 60000L;
        check(Schedule.phaseSolar(today.sunrise - 1, yesterday, today, tomorrow, delay) == Schedule.LATE, "late before sunrise");
        check(Schedule.phaseSolar(today.sunrise, yesterday, today, tomorrow, delay) == Schedule.DAY, "day at sunrise");
        check(Schedule.phaseSolar(today.sunset - 1, yesterday, today, tomorrow, delay) == Schedule.DAY, "day before sunset");
        check(Schedule.phaseSolar(today.sunset, yesterday, today, tomorrow, delay) == Schedule.EVENING, "evening at sunset");
        check(Schedule.phaseSolar(today.sunset + delay - 1, yesterday, today, tomorrow, delay) == Schedule.EVENING, "evening before late");
        check(Schedule.phaseSolar(today.sunset + delay, yesterday, today, tomorrow, delay) == Schedule.LATE, "late after delay");
        // Delay longer than the night: evening covers everything, late never starts.
        long huge = 720L * 60000L;
        check(Schedule.phaseSolar(today.sunset + 1000, yesterday, today, tomorrow, huge) == Schedule.EVENING, "huge delay stays evening");
        // Polar night never drops to late; polar day stays day.
        SunTimes polarNight = SunTimes.forDate(date(2026, 12, 21), 80, 0);
        check(!polarNight.polarDay, "december polar night setup");
        check(Schedule.phaseSolar(today.sunset + delay, null, polarNight, null, delay) == Schedule.EVENING, "polar night is evening");
        check(Schedule.millisUntilNextSolarChange(0L, polarNight, null, delay) == -1L, "polar countdown none");
        SunTimes polarDay = SunTimes.forDate(date(2026, 6, 21), 80, 0);
        check(polarDay.polarDay, "june polar day setup");
        check(Schedule.phaseSolar(today.sunset + delay, null, polarDay, null, delay) == Schedule.DAY, "polar day is day");
        // Solar countdown hits sunset, then late start, then tomorrow sunrise.
        long toSunset = Schedule.millisUntilNextSolarChange(today.sunrise, today, tomorrow, delay);
        check(toSunset == today.sunset - today.sunrise, "countdown sunrise->sunset, got " + toSunset);
        long toLate = Schedule.millisUntilNextSolarChange(today.sunset, today, tomorrow, delay);
        check(toLate == delay, "countdown sunset->late, got " + toLate);
        long toMorning = Schedule.millisUntilNextSolarChange(today.sunset + delay, today, tomorrow, delay);
        check(toMorning == tomorrow.sunrise - (today.sunset + delay), "countdown late->sunrise, got " + toMorning);
        // High-latitude summer: late night starts after midnight from yesterday's
        // sunset; the countdown must stop there, not jump to sunrise.
        SunTimes oslo0 = SunTimes.forDate(date(2026, 6, 20), 59.91, 10.75);
        SunTimes oslo1 = SunTimes.forDate(date(2026, 6, 21), 59.91, 10.75);
        SunTimes oslo2 = SunTimes.forDate(date(2026, 6, 22), 59.91, 10.75);
        long lateAfterMidnight = oslo0.sunset + delay;
        check(lateAfterMidnight < oslo1.sunrise, "oslo setup: late starts before sunrise");
        long now = lateAfterMidnight - 60000L;
        check(Schedule.millisUntilNextSolarChange(now, oslo0, oslo1, oslo2, delay) == 60000L, "countdown reaches late after midnight");
        check(Schedule.millisUntilNextSolarChange(lateAfterMidnight, oslo0, oslo1, oslo2, delay) == oslo1.sunrise - lateAfterMidnight, "then sunrise");
    }

    static void pictureProfileBounds() {
        check(PictureProfile.spec("picture_contrast") != null, "contrast known");
        check(PictureProfile.clamp(PictureProfile.GAMMA, 9) == PictureProfile.GAMMA.max, "gamma clamped");
        check(PictureProfile.clamp(PictureProfile.GAMMA, -2) == PictureProfile.GAMMA.min, "gamma floor");
        check(!PictureProfile.isKnown("picture_nope"), "unknown key rejected");
    }
}
