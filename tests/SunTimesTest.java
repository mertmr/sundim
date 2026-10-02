import local.tv.backlight.SunTimes;
import java.util.*;
public class SunTimesTest {
 static Calendar date(int y,int m,int d){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul"));c.clear();c.set(y,m-1,d,12,0);return c;}
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  Calendar c=date(2026,10,2);SunTimes s=SunTimes.forDate(c,41.0082,28.9784);
  Calendar r=(Calendar)c.clone();r.setTimeInMillis(s.sunrise);Calendar t=(Calendar)c.clone();t.setTimeInMillis(s.sunset);
  check(Math.abs(r.get(Calendar.HOUR_OF_DAY)*60+r.get(Calendar.MINUTE)-421)<=3);
  check(Math.abs(t.get(Calendar.HOUR_OF_DAY)*60+t.get(Calendar.MINUTE)-1124)<=3);
  check(!s.isDay(s.sunrise-1));check(s.isDay(s.sunrise));check(s.isDay(s.sunset-1));check(!s.isDay(s.sunset));
  check(SunTimes.forDate(date(2026,10,3),41.0082,28.9784).sunrise!=s.sunrise);
  SunTimes summer=SunTimes.forDate(date(2026,6,21),41.0082,28.9784),winter=SunTimes.forDate(date(2026,12,21),41.0082,28.9784);
  check(summer.sunset-summer.sunrise>winter.sunset-winter.sunrise);
  check(SunTimes.forDate(date(2026,6,21),80,0).polarDay);check(!SunTimes.forDate(date(2026,12,21),80,0).polarDay);
  System.out.println("Solar reference and boundary checks passed: "+s.label(c.getTimeZone()));
 }
}
