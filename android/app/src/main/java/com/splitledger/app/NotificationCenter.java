package com.splitledger.app;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.net.Uri;
import android.provider.Settings;
import androidx.work.*;
import com.google.firebase.auth.*;
import org.json.JSONObject;
import java.util.concurrent.TimeUnit;

final class NotificationCenter {
    static final int PERMISSION_REQUEST=6201;
    static String uid(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u!=null&&u.isEmailVerified()?u.getUid():"";}
    static boolean signedInAs(String uid){return !uid.isEmpty()&&uid.equals(uid());}
    static String tag(String uid){return "ledger-alerts-"+uid;}
    private static String periodicName(String uid){return "expense-check-"+uid;}
    static void reconcile(Context context){
        Context c=context.getApplicationContext();NotificationPresenter.channels(c);String uid=uid();if(uid.isEmpty())return;
        ReminderStore.prefs(c).edit().putString("active-uid",uid).apply();
        int minutes=ReminderStore.interval(c,uid);
        if(ReminderStore.expenses(c,uid)&&NotificationPresenter.allowed(c,NotificationPresenter.EXPENSES)){
            PeriodicWorkRequest work=new PeriodicWorkRequest.Builder(ExpenseCheckWorker.class,minutes,TimeUnit.MINUTES).setInputData(new Data.Builder().putString("uid",uid).build()).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setInitialDelay(minutes,TimeUnit.MINUTES).addTag(tag(uid)).build();
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(periodicName(uid),ExistingPeriodicWorkPolicy.UPDATE,work);
        }else WorkManager.getInstance(c).cancelUniqueWork(periodicName(uid));
        ReminderScheduler.reconcile(c,uid,false);
    }
    static void acceptState(Context c,JSONObject state){ReminderStore.consume(c.getApplicationContext(),state);}
    static void signedOut(Context c,String uid){synchronized(ReminderStore.LOCK){
        if(uid.isEmpty())return;WorkManager.getInstance(c).cancelAllWorkByTag(tag(uid));
        for(BalanceReminder r:ReminderStore.reminders(c,uid)){ReminderScheduler.cancel(c,uid,r);r.pendingAt=0;ReminderStore.save(c,uid,r);}
        NotificationPresenter.cancelUser(c,uid);ReminderStore.clearSnapshot(c,uid);if(ReminderStore.activeUid(c).equals(uid))ReminderStore.prefs(c).edit().remove("active-uid").apply();
    }}
    static void maybeOffer(Activity a){
        if(a.isFinishing()||uid().isEmpty()||NotificationPresenter.allowed(a))return;String key="permission-offered-"+uid();if(ReminderStore.prefs(a).getBoolean(key,false))return;
        ReminderStore.prefs(a).edit().putBoolean(key,true).apply();
        new AlertDialog.Builder(a).setTitle("Get expense updates?").setMessage("Allow notifications for expenses added by your friends and for balance reminders you choose. Free background checks can be delayed while your phone is idle.").setNegativeButton("Not now",null).setPositiveButton("Enable notifications",(d,w)->requestPermission(a)).show();
    }
    static void requestPermission(Activity a){
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},PERMISSION_REQUEST);return;}
        openSettings(a);
    }
    static void openSettings(Activity a){Intent i=Build.VERSION.SDK_INT>=26?new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()):new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName()));a.startActivity(i);}
    static void requestPrecise(Activity a){if(Build.VERSION.SDK_INT>=31)try{a.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+a.getPackageName())));}catch(ActivityNotFoundException ignored){}}
    static void queueReminder(Context c,String uid,BalanceReminder r,long occurrence){
        OneTimeWorkRequest work=new OneTimeWorkRequest.Builder(ExpenseCheckWorker.class).setInputData(new Data.Builder().putString("uid",uid).putString("reminderId",r.id).putLong("occurrence",occurrence).build()).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).addTag(tag(uid)).build();
        WorkManager.getInstance(c).enqueueUniqueWork("balance-reminder-"+uid+"-"+r.id+"-"+occurrence,ExistingWorkPolicy.KEEP,work);
    }
}
