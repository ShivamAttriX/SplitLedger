package com.splitledger.app;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/** Recycles translucent liquid-glass transaction cards for smooth scrolling. */
final class LedgerHistoryAdapter extends BaseAdapter {
    static final class Row {
        final JSONObject expense,archive;final String groupName,subtitle,sortKey;
        Row(JSONObject expense,JSONObject archive,String groupName,String subtitle,String sortKey){this.expense=expense;this.archive=archive;this.groupName=groupName;this.subtitle=subtitle;this.sortKey=sortKey;}
        boolean deleted(){return archive!=null;}
    }
    private final Context context;private final ThemeColors colors;private final String self;private final org.json.JSONArray users;private final List<Row> rows=new ArrayList<>();
    LedgerHistoryAdapter(Context context,ThemeColors colors,String self,org.json.JSONArray users){this.context=context;this.colors=colors;this.self=self;this.users=users;}
    private String name(String id){if(id.equals(self))return "You";for(int i=0;i<users.length();i++){JSONObject u=users.optJSONObject(i);if(id.equals(u.optString("id")))return u.optString("name");}return "A member";}
    void submit(List<Row> values){rows.clear();rows.addAll(values);notifyDataSetChanged();}
    @Override public int getCount(){return rows.size();}
    @Override public Row getItem(int position){return rows.get(position);}
    @Override public long getItemId(int position){return position;}
    private int dp(int n){return (int)(n*context.getResources().getDisplayMetrics().density+.5f);}
    private TextView label(int size,int color,boolean bold){TextView t=new TextView(context);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    private String month(Row r){if(r.deleted())return new java.text.SimpleDateFormat("MMMM yyyy",Locale.getDefault()).format(new Date(r.archive.optLong("deletedAtMillis")));String date=r.expense.optString("date");try{return new java.text.SimpleDateFormat("MMMM yyyy",Locale.getDefault()).format(new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date));}catch(Exception e){return "Transactions";}}
    private static final class Holder {TextView month,date,title,subtitle,contribution,amount,receipt;LinearLayout entry;}
    @Override public View getView(int position,View convert,ViewGroup parent){
        Holder h;
        if(convert==null){
            LinearLayout root=new LinearLayout(context);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(0,0,0,dp(8));
            h=new Holder();
            h.month=label(12,colors.muted,true);h.month.setPadding(dp(4),dp(12),0,dp(8));root.addView(h.month);

            LinearLayout row=new LinearLayout(context);h.entry=row;
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12),dp(12),dp(14),dp(12));
            row.setMinimumHeight(dp(78));
            row.setBackground(LiquidGlass.cardRipple(context,colors,16));
            root.addView(row);

            LinearLayout leading=new LinearLayout(context);leading.setGravity(Gravity.CENTER);leading.setOrientation(LinearLayout.VERTICAL);
            h.date=label(11,colors.muted,true);h.date.setGravity(Gravity.CENTER);leading.addView(h.date);
            h.receipt=new TextView(context);
            h.receipt.setBackground(LiquidGlass.chip(context,colors,false,12));
            h.receipt.setPadding(dp(10),dp(10),0,0);
            leading.addView(h.receipt,new LinearLayout.LayoutParams(dp(40),dp(40)));
            row.addView(leading,new LinearLayout.LayoutParams(dp(46),-2));

            LinearLayout copy=new LinearLayout(context);copy.setOrientation(LinearLayout.VERTICAL);copy.setPadding(dp(12),0,dp(8),0);
            h.title=label(15,colors.text,true);h.title.setMaxLines(2);h.title.setEllipsize(TextUtils.TruncateAt.END);copy.addView(h.title);
            h.subtitle=label(12,colors.muted,false);h.subtitle.setMaxLines(2);h.subtitle.setPadding(0,dp(3),0,0);copy.addView(h.subtitle);
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));

            LinearLayout right=new LinearLayout(context);right.setOrientation(LinearLayout.VERTICAL);right.setGravity(Gravity.END);
            h.contribution=label(11,colors.muted,false);h.contribution.setGravity(Gravity.END);h.contribution.setMaxLines(2);right.addView(h.contribution);
            h.amount=label(14,colors.accent,true);h.amount.setGravity(Gravity.END);right.addView(h.amount);
            row.addView(right,new LinearLayout.LayoutParams(-2,-2));
            root.setTag(h);convert=root;
        } else h=(Holder)convert.getTag();

        Row r=getItem(position);JSONObject e=r.expense;
        String month=month(r);h.month.setText(month.toUpperCase(Locale.ROOT));
        h.month.setVisibility(position==0||!month.equals(month(getItem(position-1)))?View.VISIBLE:View.GONE);
        String date=r.deleted()?new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date(r.archive.optLong("deletedAtMillis"))):e.optString("date");
        h.date.setText(date.length()>=10?date.substring(8):"");
        h.title.setText(e.optString("description"));

        boolean payment=e.optString("mode").equals("payment");
        android.graphics.drawable.Drawable icon=LedgerVisuals.icon(payment?"wallet":"receipt",r.deleted()?colors.muted:(payment?colors.accent:colors.text));
        icon.setBounds(0,0,dp(20),dp(20));
        h.receipt.setCompoundDrawables(icon,null,null,null);

        long paid=0,owed=0;String payer="";
        org.json.JSONArray splits=e.optJSONArray("splits");
        if(splits!=null)for(int i=0;i<splits.length();i++){
            JSONObject split=splits.optJSONObject(i);
            if(self.equals(split.optString("userId"))){paid=split.optLong("paid");owed=split.optLong("owed");}
            if(split.optLong("paid")>0)payer=split.optString("userId").equals(self)?"You paid":"Paid by "+name(split.optString("userId"));
        }
        h.subtitle.setText(r.groupName+" · "+(r.deleted()?r.subtitle:payer));
        long net=paid-owed;
        h.contribution.setText(r.deleted()?"Deleted · review":net==0?"Your share":payment?(net>0?"You paid":"You received"):(net>0?"You lent":"You borrowed"));
        h.amount.setText(NotificationPresenter.money(r.deleted()?e.optLong("cents"):net==0?owed:Math.abs(net),e.optString("currency")));
        h.amount.setTextColor(r.deleted()?colors.muted:net<0&&!payment?colors.debt:colors.accent);
        convert.setContentDescription(month+". "+date+". "+e.optString("description")+". "+h.subtitle.getText()+". "+h.contribution.getText()+" "+h.amount.getText());
        return convert;
    }
}
