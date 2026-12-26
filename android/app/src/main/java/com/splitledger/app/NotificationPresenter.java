package com.splitledger.app;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.net.Uri;
import android.graphics.Color;
import org.json.*;
import java.util.*;

final class NotificationPresenter {
    static final String EXPENSES="expense_updates",REMINDERS="balance_reminders";
    static final String OPEN="com.splitledger.app.OPEN_NOTIFICATION";
    private static NotificationManager manager(Context c){return (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);}
    static void channels(Context c){if(Build.VERSION.SDK_INT>=26){NotificationChannel e=new NotificationChannel(EXPENSES,"New group expenses",NotificationManager.IMPORTANCE_DEFAULT);e.setDescription("Expenses added by other members of your groups");e.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);NotificationChannel r=new NotificationChannel(REMINDERS,"Balance reminders",NotificationManager.IMPORTANCE_DEFAULT);r.setDescription("Your chosen balance reminder schedules");r.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);manager(c).createNotificationChannels(Arrays.asList(e,r));}}
    static boolean allowed(Context c){return manager(c).areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED);}
    static boolean allowed(Context c,String channel){if(!allowed(c))return false;if(Build.VERSION.SDK_INT>=26){NotificationChannel value=manager(c).getNotificationChannel(channel);return value==null||value.getImportance()!=NotificationManager.IMPORTANCE_NONE;}return true;}
    private static Notification.Builder builder(Context c,String channel,String uid,String groupId,String title,String text){
        channels(c);Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,channel):new Notification.Builder(c);
        Intent open=new Intent(c,MainActivity.class).setAction(OPEN).setData(new Uri.Builder().scheme("splitledger-local").authority("open").appendPath(uid).appendPath(groupId).build()).putExtra("notificationUid",uid).putExtra("notificationGroup",groupId).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder publicView=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,channel):new Notification.Builder(c);
        publicView.setSmallIcon(R.drawable.ic_notification).setContentTitle("SplitLedger").setContentText("Open the app for details.");
        return b.setSmallIcon(R.drawable.ic_notification).setColor(Color.rgb(21,133,111)).setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicView.build());
    }
    static void expenses(Context c,String uid,List<JSONObject> entries){
        if(entries.isEmpty()||!NotificationCenter.signedInAs(uid)||!allowed(c,EXPENSES))return;
        String title,text,group;
        if(entries.size()==1){JSONObject e=entries.get(0);title="New expense in "+e.optString("groupName");text=e.optString("authorName","A member")+" added "+e.optString("description")+" · "+money(e.optLong("cents"),e.optString("currency"));group=e.optString("groupId");}
        else{title=entries.size()+" new group expenses";StringBuilder lines=new StringBuilder();for(int i=0;i<Math.min(entries.size(),7);i++){JSONObject e=entries.get(i);if(i>0)lines.append('\n');lines.append(e.optString("groupName")).append(": ").append(e.optString("description")).append(" · ").append(money(e.optLong("cents"),e.optString("currency")));}text=lines.toString();group="";}
        StringBuilder batch=new StringBuilder();for(JSONObject e:entries)batch.append(e.optString("id"));
        try{manager(c).notify(uid+":expense:"+java.util.UUID.nameUUIDFromBytes(batch.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)),1,builder(c,EXPENSES,uid,group,title,text).setCategory(Notification.CATEGORY_EVENT).build());}catch(SecurityException ignored){}
    }
    static String money(long cents,String currency){return currency+" "+String.format(Locale.getDefault(),"%,.2f",cents/100.0);}
    static boolean reminder(Context c,String uid,BalanceReminder reminder,JSONObject snapshot){
        if(!NotificationCenter.signedInAs(uid)||!allowed(c,REMINDERS))return false;
        Map<String,NotificationLogic.Total> totals=NotificationLogic.totals(ReminderStore.balances(snapshot,uid),reminder.groupId);
        boolean known=snapshot.has("syncedAt");
        if(known&&ReminderStore.skipSettled(c,uid)&&!NotificationLogic.outstanding(totals)){cancelReminder(c,uid,reminder.id);return false;}
        StringBuilder text=new StringBuilder();
        if(!known)text.append("Open SplitLedger to check what you owe and what you are owed.");
        else if(!NotificationLogic.outstanding(totals))text.append("You are all settled up. No outstanding balance.");
        else for(Map.Entry<String,NotificationLogic.Total> entry:totals.entrySet()){NotificationLogic.Total t=entry.getValue();if(t.owe==0&&t.receive==0)continue;if(text.length()>0)text.append('\n');text.append("You owe ").append(money(t.owe,entry.getKey())).append(" · You are owed ").append(money(t.receive,entry.getKey()));}
        if(known){Date date=new Date(snapshot.optLong("syncedAt"));text.append("\nLast synced ").append(android.text.format.DateFormat.getMediumDateFormat(c).format(date)).append(' ').append(android.text.format.DateFormat.getTimeFormat(c).format(date));}
        try{manager(c).notify(uid+":reminder:"+reminder.id,2,builder(c,REMINDERS,uid,reminder.groupId,reminder.title,text.toString()).setCategory(Notification.CATEGORY_REMINDER).build());return true;}catch(SecurityException ignored){return false;}
    }
    static void cancelReminder(Context c,String uid,String id){manager(c).cancel(uid+":reminder:"+id,2);}
    static void cancelUser(Context c,String uid){for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications())if(n.getTag()!=null&&n.getTag().startsWith(uid+":"))manager(c).cancel(n.getTag(),n.getId());}
    static boolean test(Context c,String uid){if(!NotificationCenter.signedInAs(uid)||!allowed(c,REMINDERS))return false;try{manager(c).notify(uid+":test",3,builder(c,REMINDERS,uid,"","SplitLedger notifications are ready","Your balance reminders will appear here.").build());return true;}catch(SecurityException e){return false;}}
}
