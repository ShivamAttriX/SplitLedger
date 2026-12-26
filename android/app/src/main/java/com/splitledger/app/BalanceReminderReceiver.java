package com.splitledger.app;

import android.content.*;
import java.util.*;

public class BalanceReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        String uid=intent.getStringExtra("uid"),id=intent.getStringExtra("reminderId");long occurrence=intent.getLongExtra("scheduledAt",0);
        if(uid==null||id==null||!uid.equals(ReminderStore.activeUid(c)))return;
        synchronized(ReminderStore.LOCK){
            BalanceReminder r=ReminderStore.find(c,uid,id);long now=System.currentTimeMillis();
            if(r==null||!r.enabled||r.nextAt!=occurrence||occurrence<=0||occurrence>now+2000)return;
            if(r.lastFiredAt==occurrence){r.nextAt=r.rule.nextAfter(Math.max(now,occurrence),TimeZone.getDefault());if(r.nextAt<0){r.enabled=false;r.nextAt=0;}ReminderStore.save(c,uid,r);ReminderScheduler.schedule(c,uid,r);return;}
            r.lastFiredAt=occurrence;r.pendingAt=occurrence;r.nextAt=r.rule.nextAfter(now,TimeZone.getDefault());r.zoneId=TimeZone.getDefault().getID();if(r.nextAt<0){r.enabled=false;r.nextAt=0;}ReminderStore.save(c,uid,r);ReminderScheduler.schedule(c,uid,r);
            if(!NotificationCenter.signedInAs(uid)||!NotificationPresenter.allowed(c))return;
            NotificationPresenter.reminder(c,uid,r,ReminderStore.snapshot(c,uid));NotificationCenter.queueReminder(c,uid,r,occurrence);
        }
    }
}
