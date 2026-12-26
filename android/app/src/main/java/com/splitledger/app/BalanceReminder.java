package com.splitledger.app;

import org.json.*;
import java.util.*;

final class BalanceReminder {
    String id,title,groupId,zoneId="";
    ReminderRule rule;
    boolean enabled=true;
    long nextAt,lastFiredAt,pendingAt;
    BalanceReminder(String id,String title,String groupId,ReminderRule rule){this.id=id;this.title=title;this.groupId=groupId;this.rule=rule;}
    JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("title",title).put("groupId",groupId).put("enabled",enabled).put("nextAt",nextAt).put("lastFiredAt",lastFiredAt).put("pendingAt",pendingAt).put("zoneId",zoneId)
        .put("frequency",rule.frequency).put("hour",rule.hour).put("minute",rule.minute).put("weekDay",rule.weekDay).put("monthDay",rule.monthDay).put("intervalDays",rule.intervalDays).put("year",rule.year).put("month",rule.month).put("day",rule.day);}
    static BalanceReminder read(JSONObject o){
        ReminderRule rule=new ReminderRule(o.optString("frequency"),o.optInt("hour"),o.optInt("minute"),o.optInt("weekDay",2),o.optInt("monthDay",1),o.optInt("intervalDays",1),o.optInt("year",2026),o.optInt("month"),o.optInt("day",1));
        BalanceReminder r=new BalanceReminder(o.optString("id"),o.optString("title","Balance reminder"),o.optString("groupId"),rule);r.enabled=o.optBoolean("enabled",true);r.nextAt=o.optLong("nextAt");r.lastFiredAt=o.optLong("lastFiredAt");r.pendingAt=o.optLong("pendingAt");r.zoneId=o.optString("zoneId");return r;
    }
    String describe(){
        String time=String.format(Locale.getDefault(),"%02d:%02d",rule.hour,rule.minute);
        if(rule.frequency.equals(ReminderRule.DAILY))return "Daily at "+time;
        if(rule.frequency.equals(ReminderRule.WEEKLY)){String[] days=new java.text.DateFormatSymbols().getWeekdays();return "Every "+days[rule.weekDay]+" at "+time;}
        if(rule.frequency.equals(ReminderRule.MONTHLY))return "Monthly on day "+rule.monthDay+" at "+time;
        if(rule.frequency.equals(ReminderRule.INTERVAL))return "Every "+rule.intervalDays+" day(s) at "+time;
        return String.format(Locale.getDefault(),"Once: %04d-%02d-%02d at %s",rule.year,rule.month+1,rule.day,time);
    }
}
