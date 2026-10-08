package local.tv.backlight;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TimeZone;

/** Local sunrise/sunset, using Meeus solar equations and a -0.833 degree horizon. */
public final class SunTimes {
    public final long sunrise, sunset;
    public final boolean polarDay;
    private static final int CACHE_SIZE = 8;
    /** Small access-ordered cache; the UI asks for today and tomorrow every second. */
    private static final LinkedHashMap<String, SunTimes> CACHE =
            new LinkedHashMap<String, SunTimes>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, SunTimes> eldest) {
                    return size() > CACHE_SIZE;
                }
            };
    private SunTimes(long rise, long set, boolean day) { sunrise=rise; sunset=set; polarDay=day; }
    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double norm(double d) { return (d % 360 + 360) % 360; }
    private static double[] solar(double jd) {
        double t=(jd-2451545.0)/36525.0;
        double l=norm(280.46646+t*(36000.76983+t*0.0003032));
        double m=357.52911+t*(35999.05029-0.0001537*t);
        double e=0.016708634-t*(0.000042037+0.0000001267*t);
        double c=sin(m)*(1.914602-t*(0.004817+0.000014*t))+sin(2*m)*(0.019993-0.000101*t)+sin(3*m)*0.000289;
        double omega=125.04-1934.136*t;
        double apparent=l+c-0.00569-0.00478*sin(omega);
        double ob=23+(26+(21.448-t*(46.815+t*(0.00059-t*0.001813)))/60)/60+0.00256*cos(omega);
        double decl=Math.toDegrees(Math.asin(sin(ob)*sin(apparent)));
        double y=Math.pow(Math.tan(Math.toRadians(ob/2)),2);
        double eq=4*Math.toDegrees(y*sin(2*l)-2*e*sin(m)+4*e*y*sin(m)*cos(2*l)
                -0.5*y*y*sin(4*l)-1.25*e*e*sin(2*m));
        return new double[]{decl,eq};
    }
    private static double event(double jd,double latitude,double longitude,boolean rise) {
        double minute=720-4*longitude+(rise?-360:360);
        for(int i=0;i<4;i++) {
            double[] s=solar(jd+minute/1440);
            double angle=(cos(90.833)-sin(latitude)*sin(s[0]))/(cos(latitude)*cos(s[0]));
            if(angle>1) return Double.POSITIVE_INFINITY;
            if(angle<-1) return Double.NEGATIVE_INFINITY;
            double h=Math.toDegrees(Math.acos(angle));
            minute=720-4*longitude-s[1]+(rise?-4*h:4*h);
        }
        return minute;
    }
    public static synchronized SunTimes forDate(Calendar local,double latitude,double longitude) {
        if(!Double.isFinite(latitude)||!Double.isFinite(longitude)||Math.abs(latitude)>89.9||Math.abs(longitude)>180)
            throw new IllegalArgumentException("Use latitude −89.9…89.9 and longitude −180…180");
        String key=local.get(Calendar.YEAR)+":"+local.get(Calendar.DAY_OF_YEAR)+":"+latitude+":"+longitude;
        SunTimes hit = CACHE.get(key);
        if (hit != null) return hit;
        Calendar utc=Calendar.getInstance(TimeZone.getTimeZone("UTC")); utc.clear();
        utc.set(local.get(Calendar.YEAR),local.get(Calendar.MONTH),local.get(Calendar.DAY_OF_MONTH));
        long midnight=utc.getTimeInMillis(); double jd=midnight/86400000.0+2440587.5;
        double rise=event(jd,latitude,longitude,true),set=event(jd,latitude,longitude,false);
        boolean polar=Double.isInfinite(rise)||Double.isInfinite(set);
        SunTimes value=new SunTimes(polar?Long.MIN_VALUE:midnight+Math.round(rise*60000),
                polar?Long.MIN_VALUE:midnight+Math.round(set*60000),rise==Double.NEGATIVE_INFINITY);
        CACHE.put(key, value);
        return value;
    }
    public boolean isDay(long now) { return sunrise==Long.MIN_VALUE?polarDay:now>=sunrise&&now<sunset; }
    public String label(TimeZone zone) {
        if(sunrise==Long.MIN_VALUE) return polarDay?"Sun stays above the horizon":"Sun stays below the horizon";
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("HH:mm",java.util.Locale.US);f.setTimeZone(zone);
        return "Sunrise "+f.format(new java.util.Date(sunrise))+" · sunset "+f.format(new java.util.Date(sunset));
    }
}
