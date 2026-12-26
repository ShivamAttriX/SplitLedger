package com.splitledger.app;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import java.util.*;

final class ReminderScheduler {
    private static AlarmManager alarms(Context c){return (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);}
    static boolean precise(Context c){return Build.VERSION.SDK_INT<31||alarms(c).canScheduleExactAlarms();}
    private static PendingIntent intent(Context c,String uid,BalanceReminder r,int flags){
        Intent i=new Intent(c,BalanceReminderReceiver.class).setAction("com.splitledger.app.BALANCE_REMINDER").setData(new Uri.Builder().scheme("splitledger-local").authority("reminder").appendPath(uid).appendPath(r.id).build()).putExtra("uid",uid).putExtra("reminderId",r.id).putExtra("scheduledAt",r.nextAt);
        return PendingIntent.getBroadcast(c,0,i,flags|PendingIntent.FLAG_IMMUTABLE);
    }
    static void cancel(Context c,String uid,BalanceReminder r){PendingIntent p=intent(c,uid,r,PendingIntent.FLAG_NO_CREATE);if(p!=null){alarms(c).cancel(p);p.cancel();}}
    static void schedule(Context c,String uid,BalanceReminder r){
        if(!r.enabled||r.nextAt<=0){cancel(c,uid,r);return;}
        PendingIntent pending=intent(c,uid,r,PendingIntent.FLAG_UPDATE_CURRENT);
        try{if(precise(c))alarms(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,r.nextAt,pending);else alarms(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,r.nextAt,pending);}
        catch(SecurityException denied){alarms(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,r.nextAt,pending);}
    }
    static void reconcile(Context c,String uid,boolean resetClock){synchronized(ReminderStore.LOCK){
        long now=System.currentTimeMillis();String zone=TimeZone.getDefault().getID();
        for(BalanceReminder r:ReminderStore.reminders(c,uid)){
            if(!r.enabled){cancel(c,uid,r);continue;}
            if(resetClock||!zone.equals(r.zoneId)||r.nextAt<=0)r.nextAt=r.rule.nextAfter(now,TimeZone.getDefault());
            else if(r.nextAt<=now){if(now-r.nextAt<24L*60*60*1000)r.nextAt=now+1000;else r.nextAt=r.rule.nextAfter(now,TimeZone.getDefault());}
            r.zoneId=zone;if(r.nextAt<0){r.enabled=false;r.nextAt=0;}ReminderStore.save(c,uid,r);schedule(c,uid,r);
        }
    }}
    static void save(Context c,String uid,BalanceReminder r){r.nextAt=r.enabled?r.rule.nextAfter(System.currentTimeMillis(),TimeZone.getDefault()):0;r.zoneId=TimeZone.getDefault().getID();r.pendingAt=0;if(r.enabled&&r.nextAt<0)throw new IllegalArgumentException("Choose a future reminder date and time.");ReminderStore.save(c,uid,r);schedule(c,uid,r);if(!r.enabled)NotificationPresenter.cancelReminder(c,uid,r.id);}
    static void remove(Context c,String uid,BalanceReminder r){synchronized(ReminderStore.LOCK){cancel(c,uid,r);ReminderStore.delete(c,uid,r.id);NotificationPresenter.cancelReminder(c,uid,r.id);}}
}
