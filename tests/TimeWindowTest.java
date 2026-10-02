import local.tv.backlight.TimeWindow;
public class TimeWindowTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(!TimeWindow.isDay(479,480,1260)); check(TimeWindow.isDay(480,480,1260));
        check(TimeWindow.isDay(1259,480,1260)); check(!TimeWindow.isDay(1260,480,1260));
        check(!TimeWindow.isDay(0,480,1260)); check(!TimeWindow.isDay(1439,480,1260));
        check(TimeWindow.isDay(0,1260,480)); check(!TimeWindow.isDay(480,1260,480));
        check(TimeWindow.isDay(1260,1260,480)); check(TimeWindow.parse("23:59")==1439);
        check(TimeWindow.parse("00:00")==0); check(TimeWindow.format(480).equals("08:00"));
        for (String bad : new String[]{"24:00","08:60","bad","12:345","-1:00"}) {
            try { TimeWindow.parse(bad); throw new AssertionError(bad); } catch (IllegalArgumentException expected) {}
        }
        try { TimeWindow.isDay(10,60,60); throw new AssertionError(); } catch (IllegalArgumentException expected) {}
        System.out.println("Schedule boundary, overnight, and invalid-time checks passed.");
    }
}
