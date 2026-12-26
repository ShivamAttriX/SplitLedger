package com.splitledger.app;

import android.content.*;

public class ReminderClockReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        String uid=ReminderStore.activeUid(c);if(uid.isEmpty())return;
        boolean clock=Intent.ACTION_TIME_CHANGED.equals(intent.getAction())||Intent.ACTION_TIMEZONE_CHANGED.equals(intent.getAction());
        ReminderScheduler.reconcile(c,uid,clock);
    }
}
