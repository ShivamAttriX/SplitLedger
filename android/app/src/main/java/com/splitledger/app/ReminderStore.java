package com.splitledger.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class ReminderStore {
    static final Object LOCK=new Object();
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("splitledger-notifications",Context.MODE_PRIVATE);}
    static String activeUid(Context c){return prefs(c).getString("active-uid","");}
    static boolean expenses(Context c,String uid){return prefs(c).getBoolean("expenses-"+uid,true);}
    static int interval(Context c,String uid){int n=prefs(c).getInt("interval-"+uid,15);return n==30||n==60?n:15;}
    static boolean skipSettled(Context c,String uid){return prefs(c).getBoolean("skip-settled-"+uid,true);}
    static List<BalanceReminder> reminders(Context c,String uid){synchronized(LOCK){List<BalanceReminder> list=new ArrayList<>();try{JSONArray a=new JSONArray(prefs(c).getString("reminders-"+uid,"[]"));for(int i=0;i<a.length();i++)try{list.add(BalanceReminder.read(a.getJSONObject(i)));}catch(Exception ignored){}}catch(Exception ignored){}return list;}}
    static BalanceReminder find(Context c,String uid,String id){for(BalanceReminder r:reminders(c,uid))if(r.id.equals(id))return r;return null;}
    static void save(Context c,String uid,BalanceReminder value){synchronized(LOCK){List<BalanceReminder> list=reminders(c,uid);boolean replaced=false;for(int i=0;i<list.size();i++)if(list.get(i).id.equals(value.id)){list.set(i,value);replaced=true;break;}if(!replaced){if(list.size()>=20)throw new IllegalArgumentException("You can save up to 20 reminders.");list.add(value);}write(c,uid,list);}}
    static void delete(Context c,String uid,String id){synchronized(LOCK){List<BalanceReminder> list=reminders(c,uid);list.removeIf(r->r.id.equals(id));write(c,uid,list);}}
    private static void write(Context c,String uid,List<BalanceReminder> list){JSONArray a=new JSONArray();for(BalanceReminder r:list)try{a.put(r.json());}catch(JSONException e){throw new IllegalArgumentException(e);}prefs(c).edit().putString("reminders-"+uid,a.toString()).apply();}
    static JSONObject snapshot(Context c,String uid){try{return new JSONObject(prefs(c).getString("snapshot-"+uid,"{}"));}catch(JSONException e){return new JSONObject();}}
    static JSONObject normalize(JSONObject state)throws JSONException{
        String uid=state.getJSONObject("user").getString("id");JSONArray groups=new JSONArray(),expenses=new JSONArray();Map<String,String> names=new HashMap<>();
        JSONArray users=state.optJSONArray("users");if(users!=null)for(int i=0;i<users.length();i++){JSONObject p=users.optJSONObject(i);names.put(p.optString("id"),p.optString("name"));}
        JSONArray gs=state.optJSONArray("groups");if(gs!=null)for(int i=0;i<gs.length();i++){JSONObject g=gs.getJSONObject(i);groups.put(new JSONObject().put("id",g.getString("id")).put("name",g.optString("name")).put("currency",g.optString("currency")).put("revision",g.optLong("revision")).put("balances",new JSONObject().put(uid,g.getJSONObject("balances").optLong(uid))));}
        JSONArray es=state.optJSONArray("expenses");if(es!=null)for(int i=0;i<es.length();i++){JSONObject e=es.getJSONObject(i);expenses.put(new JSONObject().put("id",e.getString("id")).put("groupId",e.getString("groupId")).put("createdBy",e.optString("createdBy")).put("authorName",e.optString("authorName",names.getOrDefault(e.optString("createdBy"),"A member"))).put("description",e.optString("description")).put("cents",e.optLong("cents")).put("currency",e.optString("currency")).put("mode",e.optString("mode")));}
        return new JSONObject().put("user",new JSONObject().put("id",uid)).put("groups",groups).put("expenses",expenses).put("syncedAt",System.currentTimeMillis());
    }
    private static Set<String> readSet(SharedPreferences prefs,String key){Set<String> values=new HashSet<>();try{JSONArray a=new JSONArray(prefs.getString(key,"[]"));for(int i=0;i<a.length();i++)values.add(a.getString(i));}catch(JSONException ignored){}return values;}
    static void consume(Context c,JSONObject state){
        synchronized(LOCK){try{
            JSONObject incoming=normalize(state);String uid=incoming.getJSONObject("user").getString("id");if(!NotificationCenter.signedInAs(uid))return;
            SharedPreferences prefs=prefs(c);Set<String> known=readSet(prefs,"known-"+uid),knownGroups=readSet(prefs,"known-groups-"+uid);
            JSONArray entries=incoming.getJSONArray("expenses"),groups=incoming.getJSONArray("groups");List<NotificationLogic.Expense> candidates=new ArrayList<>();Map<String,JSONObject> byKey=new HashMap<>(),groupById=new HashMap<>();
            for(int i=0;i<groups.length();i++){JSONObject g=groups.getJSONObject(i);groupById.put(g.getString("id"),g);}
            for(int i=0;i<entries.length();i++){JSONObject e=entries.getJSONObject(i);String key=e.getString("groupId")+":"+e.getString("id");byKey.put(key,e);candidates.add(new NotificationLogic.Expense(e.getString("id"),e.getString("groupId"),e.optString("createdBy"),e.optString("mode").equals("payment")));}
            List<String> newKeys=NotificationLogic.unseen(candidates,known,knownGroups,uid);
            known.addAll(byKey.keySet());knownGroups.addAll(groupById.keySet());
            // Keep the newest known revision when UI and background reads finish out of order.
            JSONObject old=snapshot(c,uid);JSONArray oldGroups=old.optJSONArray("groups"),oldEntries=old.optJSONArray("expenses");Map<String,JSONObject> oldById=new HashMap<>();if(oldGroups!=null)for(int i=0;i<oldGroups.length();i++){JSONObject g=oldGroups.getJSONObject(i);oldById.put(g.getString("id"),g);}
            JSONArray mergedGroups=new JSONArray(),mergedEntries=new JSONArray();
            for(int i=0;i<groups.length();i++){JSONObject g=groups.getJSONObject(i),previous=oldById.get(g.getString("id"));boolean useOld=previous!=null&&previous.optLong("revision")>g.optLong("revision");mergedGroups.put(useOld?previous:g);JSONArray source=useOld?oldEntries:entries;if(source!=null)for(int n=0;n<source.length();n++){JSONObject e=source.getJSONObject(n);if(e.getString("groupId").equals(g.getString("id")))mergedEntries.put(e);}}
            incoming.put("groups",mergedGroups).put("expenses",mergedEntries);
            prefs.edit().putString("snapshot-"+uid,incoming.toString()).putString("known-"+uid,new JSONArray(known).toString()).putString("known-groups-"+uid,new JSONArray(knownGroups).toString()).apply();
            if(expenses(c,uid)&&!newKeys.isEmpty()){List<JSONObject> fresh=new ArrayList<>();for(String key:newKeys){JSONObject e=byKey.get(key);JSONObject g=groupById.get(e.getString("groupId"));if(g!=null){JSONObject copy=new JSONObject(e.toString());copy.put("groupName",g.optString("name"));fresh.add(copy);}}NotificationPresenter.expenses(c,uid,fresh);}
        }catch(JSONException ignored){/* A malformed saved copy must not create misleading alerts. */}}
    }
    static List<NotificationLogic.Balance> balances(JSONObject snapshot,String uid){List<NotificationLogic.Balance> result=new ArrayList<>();JSONArray groups=snapshot.optJSONArray("groups");if(groups!=null)for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);if(g!=null&&g.optJSONObject("balances")!=null)result.add(new NotificationLogic.Balance(g.optString("id"),g.optString("currency"),g.optJSONObject("balances").optLong(uid)));}return result;}
    static void clearSnapshot(Context c,String uid){synchronized(LOCK){prefs(c).edit().remove("snapshot-"+uid).remove("known-"+uid).remove("known-groups-"+uid).apply();}}
}
