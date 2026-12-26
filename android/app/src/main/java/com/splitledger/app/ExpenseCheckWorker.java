package com.splitledger.app;

import android.content.Context;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import org.json.JSONObject;

public class ExpenseCheckWorker extends Worker {
    public ExpenseCheckWorker(Context context,WorkerParameters parameters){super(context,parameters);}
    @Override public Result doWork(){
        Context c=getApplicationContext();String uid=getInputData().getString("uid"),reminderId=getInputData().getString("reminderId");long occurrence=getInputData().getLong("occurrence",0);
        if(uid==null||!NotificationCenter.signedInAs(uid)||!NotificationPresenter.allowed(c))return Result.success();
        if(reminderId==null&&!ReminderStore.expenses(c,uid))return Result.success();
        if(reminderId!=null){BalanceReminder r=ReminderStore.find(c,uid,reminderId);if(r==null||r.pendingAt!=occurrence||System.currentTimeMillis()-occurrence>86400000)return Result.success();}
        FirebaseApi api=new FirebaseApi();
        try{
            JSONObject state=api.notificationState(ReminderStore.snapshot(c,uid));if(!NotificationCenter.signedInAs(uid))return Result.success();ReminderStore.consume(c,state);
            if(reminderId!=null)synchronized(ReminderStore.LOCK){BalanceReminder r=ReminderStore.find(c,uid,reminderId);if(r!=null&&r.pendingAt==occurrence&&NotificationCenter.signedInAs(uid)){NotificationPresenter.reminder(c,uid,r,ReminderStore.snapshot(c,uid));r.pendingAt=0;ReminderStore.save(c,uid,r);}}
            return Result.success();
        }catch(Exception e){
            if(getRunAttemptCount()<2)return Result.retry();
            if(reminderId!=null)synchronized(ReminderStore.LOCK){BalanceReminder r=ReminderStore.find(c,uid,reminderId);if(r!=null&&r.pendingAt==occurrence){NotificationPresenter.reminder(c,uid,r,ReminderStore.snapshot(c,uid));r.pendingAt=0;ReminderStore.save(c,uid,r);}}
            return Result.success();
        }finally{api.close();}
    }
}
