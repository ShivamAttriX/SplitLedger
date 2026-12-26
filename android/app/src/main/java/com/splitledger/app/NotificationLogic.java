package com.splitledger.app;

import java.util.*;

final class NotificationLogic {
    static final class Balance {final String groupId,currency;final long cents;Balance(String groupId,String currency,long cents){this.groupId=groupId;this.currency=currency;this.cents=cents;}}
    static final class Total {long owe,receive;}
    static Map<String,Total> totals(List<Balance> balances,String groupId){
        Map<String,Total> totals=new TreeMap<>();for(Balance b:balances){if(!groupId.isEmpty()&&!groupId.equals(b.groupId))continue;Total t=totals.get(b.currency);if(t==null){t=new Total();totals.put(b.currency,t);}if(b.cents<0)t.owe-=b.cents;else t.receive+=b.cents;}return totals;
    }
    static boolean outstanding(Map<String,Total> totals){for(Total t:totals.values())if(t.owe>0||t.receive>0)return true;return false;}
    static final class Expense {final String id,groupId,author;final boolean payment;Expense(String id,String groupId,String author,boolean payment){this.id=id;this.groupId=groupId;this.author=author;this.payment=payment;}}
    static List<String> unseen(List<Expense> expenses,Set<String> knownKeys,Set<String> knownGroups,String self){
        List<String> ids=new ArrayList<>();Set<String> emitted=new HashSet<>();for(Expense e:expenses){String key=e.groupId+":"+e.id;if(knownGroups.contains(e.groupId)&&!knownKeys.contains(key)&&!Objects.equals(e.author,self)&&!e.payment&&emitted.add(key))ids.add(key);}return ids;
    }
}
