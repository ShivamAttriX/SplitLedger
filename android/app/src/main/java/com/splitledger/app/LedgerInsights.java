package com.splitledger.app;
import java.util.*;
/** Currency is scoped to one group. Payment records are not spending. */
final class LedgerInsights {
    static final class Entry {final String date;final long cents,share;final boolean payment;Entry(String date,long cents,long share,boolean payment){this.date=date;this.cents=cents;this.share=share;this.payment=payment;}}
    static final class Result {long expenses,payments,share;int count;final SortedMap<String,Long> months=new TreeMap<>();}
    static Result summarize(List<Entry> entries){Result r=new Result();for(Entry e:entries){if(e.payment){r.payments=Math.addExact(r.payments,e.cents);continue;}r.expenses=Math.addExact(r.expenses,e.cents);r.share=Math.addExact(r.share,e.share);r.count++;if(e.date!=null&&e.date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")){String month=e.date.substring(0,7);r.months.put(month,Math.addExact(r.months.getOrDefault(month,0L),e.cents));}}return r;}
}
