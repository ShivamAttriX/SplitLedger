package com.splitledger.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.text.*;

public class ReminderRuleTest {
    private long time(String text,String zone)throws Exception{SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US);f.setTimeZone(TimeZone.getTimeZone(zone));return f.parse(text).getTime();}
    private String formatted(long value,String zone){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US);f.setTimeZone(TimeZone.getTimeZone(zone));return f.format(new Date(value));}
    @Test public void mondayAtTenUsesLocalCalendarAndNeverRepeatsSameOccurrence()throws Exception{
        String zone="Asia/Kolkata";ReminderRule r=ReminderRule.monday();
        assertEquals("2026-12-07 10:00",formatted(r.nextAfter(time("2026-12-06 12:00",zone),TimeZone.getTimeZone(zone)),zone));
        assertEquals("2026-12-07 10:00",formatted(r.nextAfter(time("2026-12-07 09:59",zone),TimeZone.getTimeZone(zone)),zone));
        assertEquals("2026-12-14 10:00",formatted(r.nextAfter(time("2026-12-07 10:00",zone),TimeZone.getTimeZone(zone)),zone));
    }
    @Test public void monthlyClampsShortMonthsWithoutDrifting()throws Exception{
        String zone="Asia/Kolkata";ReminderRule r=new ReminderRule("monthly",10,0,2,31,1,2026,0,1);
        long feb=r.nextAfter(time("2027-01-31 10:00",zone),TimeZone.getTimeZone(zone));assertEquals("2027-02-28 10:00",formatted(feb,zone));
        assertEquals("2027-03-31 10:00",formatted(r.nextAfter(feb,TimeZone.getTimeZone(zone)),zone));
        assertEquals("2028-02-29 10:00",formatted(r.nextAfter(time("2028-01-31 10:00",zone),TimeZone.getTimeZone(zone)),zone));
    }
    @Test public void dailyAndIntervalKeepClockTimeAcrossDaylightSaving()throws Exception{
        String zone="America/New_York";TimeZone z=TimeZone.getTimeZone(zone);
        ReminderRule daily=new ReminderRule("daily",10,0,2,1,1,2027,2,12);
        assertEquals("2027-03-14 10:00",formatted(daily.nextAfter(time("2027-03-13 10:00",zone),z),zone));
        ReminderRule interval=new ReminderRule("interval",10,0,2,1,2,2027,2,12);
        assertEquals("2027-03-14 10:00",formatted(interval.nextAfter(time("2027-03-13 11:00",zone),z),zone));
    }
    @Test public void onceAndFutureIntervalAnchors()throws Exception{
        String zone="Asia/Kolkata";TimeZone z=TimeZone.getTimeZone(zone);
        ReminderRule once=new ReminderRule("once",10,0,2,1,1,2027,0,1);
        assertEquals(-1,once.nextAfter(time("2027-01-01 10:00",zone),z));
        ReminderRule interval=new ReminderRule("interval",9,30,2,1,3,2027,0,5);
        assertEquals("2027-01-05 09:30",formatted(interval.nextAfter(time("2027-01-01 10:00",zone),z),zone));
    }
    @Test(expected=IllegalArgumentException.class)public void invalidDateRejected(){new ReminderRule("once",10,0,2,1,1,2027,1,31);}
}
