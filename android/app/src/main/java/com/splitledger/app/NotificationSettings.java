package com.splitledger.app;

import android.app.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.util.*;

final class NotificationSettings {
    
    private static int dp(Activity a,int value){return (int)(value*a.getResources().getDisplayMetrics().density+.5f);}
    private static LinearLayout column(Activity a){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);v.setPadding(dp(a,20),dp(a,8),dp(a,20),dp(a,18));return v;}
    private static TextView text(Activity a,LinearLayout p,String value,int size,boolean bold){TextView t=new TextView(a);t.setText(value);t.setTextColor(bold?UiTheme.colors(a).text:UiTheme.colors(a).muted);t.setTextSize(size);t.setPadding(0,dp(a,8),0,dp(a,6));if(bold)t.setTypeface(null,Typeface.BOLD);p.addView(t);return t;}
    private static Button button(Activity a,LinearLayout p,String title,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextColor(UiTheme.colors(a).accent);p.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->action.run());return b;}
    private static EditText input(Activity a,LinearLayout p,String title,String value,int type){text(a,p,title,13,true);EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(type);e.setText(value);p.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
    private static Spinner select(Activity a,LinearLayout p,String title,List<String> choices){text(a,p,title,13,true);Spinner s=new Spinner(a);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,choices);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setMinimumHeight(dp(a,48));p.addView(s,new LinearLayout.LayoutParams(-1,-2));return s;}
    private static AlertDialog dialog(Activity a,String title,LinearLayout body){ScrollView scroll=new ScrollView(a);scroll.addView(body);AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(scroll).setNegativeButton("Close",null).create();d.show();return d;}
    private static void toast(Activity a,String value){Toast.makeText(a,value,Toast.LENGTH_LONG).show();}
    static void show(Activity a,JSONObject state){
        String uid=NotificationCenter.uid();if(uid.isEmpty()){toast(a,"Sign in and verify your email first.");return;}
        NotificationPresenter.channels(a);LinearLayout body=column(a);
        TextView permission=text(a,body,permissionText(a),14,false);
        button(a,body,"Allow notifications",()->NotificationCenter.requestPermission(a));
        button(a,body,"Android notification settings",()->NotificationCenter.openSettings(a));
        Switch expenses=new Switch(a);expenses.setText("New expenses from other members");expenses.setPadding(0,dp(a,12),0,dp(a,12));expenses.setChecked(ReminderStore.expenses(a,uid));body.addView(expenses);
        text(a,body,"Free background checks can be delayed while your phone is idle. Open the app for the latest shared balances.",13,false);
        Spinner interval=select(a,body,"Check for new expenses",Arrays.asList("About every 15 minutes","About every 30 minutes","About every hour"));int[] minutes={15,30,60};for(int i=0;i<minutes.length;i++)if(minutes[i]==ReminderStore.interval(a,uid))interval.setSelection(i);
        expenses.setOnCheckedChangeListener((b,on)->{ReminderStore.prefs(a).edit().putBoolean("expenses-"+uid,on).apply();NotificationCenter.reconcile(a);if(on&&!NotificationPresenter.allowed(a))NotificationCenter.requestPermission(a);});
        interval.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){if(minutes[position]!=ReminderStore.interval(a,uid)){ReminderStore.prefs(a).edit().putInt("interval-"+uid,minutes[position]).apply();NotificationCenter.reconcile(a);}}});
        text(a,body,"Balance reminders",21,true);text(a,body,"See both what you owe and what you are owed. Times use this phone’s time zone: "+TimeZone.getDefault().getDisplayName()+".",13,false);
        CheckBox settled=new CheckBox(a);settled.setText("Skip reminders when all balances are settled");settled.setChecked(ReminderStore.skipSettled(a,uid));body.addView(settled);settled.setOnCheckedChangeListener((v,on)->ReminderStore.prefs(a).edit().putBoolean("skip-settled-"+uid,on).apply());
        TextView precision=text(a,body,precisionText(a),13,false);
        if(android.os.Build.VERSION.SDK_INT>=31)button(a,body,"Allow precise reminder times",()->NotificationCenter.requestPrecise(a));
        AlertDialog settings=dialog(a,"Notifications & reminders",body);
        button(a,body,"Enable Monday 10:00 AM reminder",()->{
            try{BalanceReminder r=new BalanceReminder("weekly-monday","Monday balance reminder","",ReminderRule.monday());ReminderScheduler.save(a,uid,r);NotificationCenter.reconcile(a);if(!NotificationPresenter.allowed(a))NotificationCenter.requestPermission(a);settings.dismiss();show(a,state);}catch(IllegalArgumentException e){toast(a,e.getMessage());}
        });
        button(a,body,"+ Add custom reminder",()->{settings.dismiss();edit(a,state,null);});
        for(BalanceReminder reminder:ReminderStore.reminders(a,uid)){
            text(a,body,reminder.title,17,true);text(a,body,reminder.describe()+(reminder.groupId.isEmpty()?" · All groups":" · Selected group"),13,false);
            if(reminder.enabled&&reminder.nextAt>0)text(a,body,"Next: "+android.text.format.DateFormat.getMediumDateFormat(a).format(new Date(reminder.nextAt))+" "+android.text.format.DateFormat.getTimeFormat(a).format(new Date(reminder.nextAt)),13,false);
            Switch enabled=new Switch(a);enabled.setText(reminder.enabled?"Reminder on":"Reminder off");enabled.setChecked(reminder.enabled);body.addView(enabled);
            enabled.setOnCheckedChangeListener((v,on)->{reminder.enabled=on;try{ReminderScheduler.save(a,uid,reminder);enabled.setText(on?"Reminder on":"Reminder off");if(on&&!NotificationPresenter.allowed(a))NotificationCenter.requestPermission(a);}catch(IllegalArgumentException e){toast(a,e.getMessage());settings.dismiss();edit(a,state,reminder);}});
            button(a,body,"Edit reminder",()->{settings.dismiss();edit(a,state,reminder);});
            button(a,body,"Delete reminder",()->new AlertDialog.Builder(a).setTitle("Delete this reminder?").setNegativeButton("Keep",null).setPositiveButton("Delete",(d,w)->{ReminderScheduler.remove(a,uid,reminder);settings.dismiss();show(a,state);}).show());
        }
        button(a,body,"Send a test notification",()->{if(!NotificationPresenter.test(a,uid))toast(a,"Allow balance reminder notifications in Android settings first.");else toast(a,"Test notification sent to this phone.");});
        settings.getWindow().getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(focused->{if(focused){permission.setText(permissionText(a));precision.setText(precisionText(a));}});
    }
    private static String permissionText(Activity a){return NotificationPresenter.allowed(a)?"Notifications are allowed on this phone.":"Notifications are off. Allow them to receive expense alerts and balance reminders.";}
    private static String precisionText(Activity a){return ReminderScheduler.precise(a)?"Reminders are scheduled for the selected time. Android or phone power settings can still affect delivery.":"Reminder times are approximate until you allow Alarms & reminders in Android settings.";}
    private static void edit(Activity a,JSONObject state,BalanceReminder original){
        String uid=NotificationCenter.uid();Calendar now=Calendar.getInstance();ReminderRule initial=original==null?new ReminderRule(ReminderRule.WEEKLY,10,0,Calendar.MONDAY,1,1,now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH)):original.rule;
        LinearLayout body=column(a);EditText title=input(a,body,"Reminder name",original==null?"Balance reminder":original.title,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        List<String> types=Arrays.asList(ReminderRule.DAILY,ReminderRule.WEEKLY,ReminderRule.MONTHLY,ReminderRule.INTERVAL,ReminderRule.ONCE);
        Spinner frequency=select(a,body,"Repeat",Arrays.asList("Every day","Every week","Every month","Every N days","One time"));frequency.setSelection(types.indexOf(initial.frequency));
        int[] time={initial.hour,initial.minute},date={initial.year,initial.month,initial.day};
        Button clock=button(a,body,String.format(Locale.getDefault(),"Time: %02d:%02d",time[0],time[1]),()->{});
        clock.setOnClickListener(v->new TimePickerDialog(a,(picker,h,m)->{time[0]=h;time[1]=m;clock.setText(String.format(Locale.getDefault(),"Time: %02d:%02d",h,m));},time[0],time[1],android.text.format.DateFormat.is24HourFormat(a)).show());
        LinearLayout week=column(a);body.addView(week);Spinner weekday=select(a,week,"Day of week",Arrays.asList("Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"));int[] weekdays={2,3,4,5,6,7,1};for(int i=0;i<7;i++)if(weekdays[i]==initial.weekDay)weekday.setSelection(i);
        LinearLayout month=column(a);body.addView(month);EditText monthDay=input(a,month,"Day of month (1–31)",String.valueOf(initial.monthDay),InputType.TYPE_CLASS_NUMBER);text(a,month,"Shorter months use their last day.",12,false);
        LinearLayout every=column(a);body.addView(every);EditText interval=input(a,every,"Repeat every N days (1–365)",String.valueOf(initial.intervalDays),InputType.TYPE_CLASS_NUMBER);
        LinearLayout start=column(a);body.addView(start);Button day=button(a,start,dateLabel(date),()->{});
        day.setOnClickListener(v->new DatePickerDialog(a,(picker,y,m,d)->{date[0]=y;date[1]=m;date[2]=d;day.setText(dateLabel(date));},date[0],date[1],date[2]).show());
        List<String> groupNames=new ArrayList<>(),groupIds=new ArrayList<>();groupNames.add("All my groups");groupIds.add("");JSONArray groups=state.optJSONArray("groups");if(groups!=null)for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);groupNames.add(g.optString("name"));groupIds.add(g.optString("id"));}
        Spinner scope=select(a,body,"Balance to remind me about",groupNames);if(original!=null&&groupIds.contains(original.groupId))scope.setSelection(groupIds.indexOf(original.groupId));
        frequency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){week.setVisibility(position==1?View.VISIBLE:View.GONE);month.setVisibility(position==2?View.VISIBLE:View.GONE);every.setVisibility(position==3?View.VISIBLE:View.GONE);start.setVisibility(position==3||position==4?View.VISIBLE:View.GONE);}});
        AlertDialog d=dialog(a,original==null?"Add reminder":"Edit reminder",body);
        button(a,body,"Save reminder",()->{
            try{String label=title.getText().toString().trim();if(label.isEmpty()||label.length()>60)throw new IllegalArgumentException("Enter a reminder name up to 60 characters.");
                int selected=frequency.getSelectedItemPosition();ReminderRule rule=new ReminderRule(types.get(selected),time[0],time[1],weekdays[weekday.getSelectedItemPosition()],selected==2?Integer.parseInt(monthDay.getText().toString()):1,selected==3?Integer.parseInt(interval.getText().toString()):1,date[0],date[1],date[2]);
                BalanceReminder r=new BalanceReminder(original==null?UUID.randomUUID().toString().replace("-",""):original.id,label,groupIds.get(scope.getSelectedItemPosition()),rule);ReminderScheduler.save(a,uid,r);NotificationCenter.reconcile(a);d.dismiss();if(!NotificationPresenter.allowed(a))NotificationCenter.requestPermission(a);show(a,state);
            }catch(NumberFormatException invalid){toast(a,"Enter a valid day or repeat interval.");}catch(IllegalArgumentException invalid){toast(a,invalid.getMessage());}
        });
    }
    private static String dateLabel(int[] date){return String.format(Locale.getDefault(),"Date: %04d-%02d-%02d",date[0],date[1]+1,date[2]);}
}
