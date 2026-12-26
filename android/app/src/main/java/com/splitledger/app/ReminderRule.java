package com.splitledger.app;

import java.util.*;
import java.util.concurrent.TimeUnit;

/** Local-calendar recurrence calculations. No fixed 24-hour/week millisecond arithmetic. */
final class ReminderRule {
    static final String DAILY="daily",WEEKLY="weekly",MONTHLY="monthly",INTERVAL="interval",ONCE="once";
    final String frequency;
    final int hour,minute,weekDay,monthDay,intervalDays,year,month,day;
    ReminderRule(String frequency,int hour,int minute,int weekDay,int monthDay,int intervalDays,int year,int month,int day){
        if(!Arrays.asList(DAILY,WEEKLY,MONTHLY,INTERVAL,ONCE).contains(frequency)||hour<0||hour>23||minute<0||minute>59
            ||weekDay<1||weekDay>7||monthDay<1||monthDay>31||intervalDays<1||intervalDays>365||year<2020||year>2200||month<0||month>11||day<1||day>31)throw new IllegalArgumentException("Choose a valid reminder schedule.");
        Calendar check=new GregorianCalendar(TimeZone.getTimeZone("UTC"));check.clear();check.setLenient(false);check.set(year,month,day);try{check.getTimeInMillis();}catch(IllegalArgumentException e){throw new IllegalArgumentException("Choose a valid start date.");}
        this.frequency=frequency;this.hour=hour;this.minute=minute;this.weekDay=weekDay;this.monthDay=monthDay;this.intervalDays=intervalDays;this.year=year;this.month=month;this.day=day;
    }
    static ReminderRule monday(){return new ReminderRule(WEEKLY,10,0,Calendar.MONDAY,1,1,2026,0,1);}
    private Calendar date(TimeZone zone,int year,int month,int day){Calendar c=new GregorianCalendar(zone);c.clear();c.set(year,month,day,hour,minute,0);return c;}
    private static long ordinal(Calendar local){Calendar utc=new GregorianCalendar(TimeZone.getTimeZone("UTC"));utc.clear();utc.set(local.get(Calendar.YEAR),local.get(Calendar.MONTH),local.get(Calendar.DAY_OF_MONTH));return TimeUnit.MILLISECONDS.toDays(utc.getTimeInMillis());}
    long nextAfter(long after,TimeZone zone){
        Calendar now=new GregorianCalendar(zone);now.setTimeInMillis(after);
        Calendar next;
        if(frequency.equals(ONCE)){next=date(zone,year,month,day);return next.getTimeInMillis()>after?next.getTimeInMillis():-1;}
        if(frequency.equals(INTERVAL)){
            next=date(zone,year,month,day);long days=Math.max(0,ordinal(now)-ordinal(next));long cycles=days/intervalDays;
            if(cycles>Integer.MAX_VALUE/intervalDays)throw new IllegalArgumentException("Reminder date is out of range.");
            next.add(Calendar.DAY_OF_MONTH,(int)(cycles*intervalDays));if(next.getTimeInMillis()<=after)next.add(Calendar.DAY_OF_MONTH,intervalDays);return next.getTimeInMillis();
        }
        if(frequency.equals(MONTHLY)){
            next=date(zone,now.get(Calendar.YEAR),now.get(Calendar.MONTH),1);next.set(Calendar.DAY_OF_MONTH,Math.min(monthDay,next.getActualMaximum(Calendar.DAY_OF_MONTH)));
            if(next.getTimeInMillis()<=after){next.set(Calendar.DAY_OF_MONTH,1);next.add(Calendar.MONTH,1);next.set(Calendar.DAY_OF_MONTH,Math.min(monthDay,next.getActualMaximum(Calendar.DAY_OF_MONTH)));}
            return next.getTimeInMillis();
        }
        next=date(zone,now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH));
        if(frequency.equals(WEEKLY)){next.add(Calendar.DAY_OF_MONTH,(weekDay-next.get(Calendar.DAY_OF_WEEK)+7)%7);if(next.getTimeInMillis()<=after)next.add(Calendar.WEEK_OF_YEAR,1);}
        else if(next.getTimeInMillis()<=after)next.add(Calendar.DAY_OF_MONTH,1);
        return next.getTimeInMillis();
    }
}
