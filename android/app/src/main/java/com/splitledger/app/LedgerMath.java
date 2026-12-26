package com.splitledger.app;

import java.util.*;

/** Integer-cent calculations shared by Firebase mutations and local JVM tests. */
final class LedgerMath {
    static long amount(String value) { return decimal(value, false); }
    private static long decimal(String value, boolean zeroAllowed) {
        if (value == null || !value.matches("\\d{1,8}(\\.\\d{1,2})?")) throw new IllegalArgumentException("Enter an amount with at most two decimal places.");
        String[] parts=value.split("\\.");
        long cents=Long.parseLong(parts[0])*100;
        if(parts.length==2)cents+=Long.parseLong((parts[1]+"00").substring(0,2));
        if(!zeroAllowed&&cents==0)throw new IllegalArgumentException("Amount must be greater than zero.");
        return cents;
    }
    static long[] split(long total, List<String> people, String mode, List<String> values) {
        int size=people.size();
        if (total <= 0) throw new IllegalArgumentException("Amount must be greater than zero.");
        if(size==0||size>7||new HashSet<>(people).size()!=size)throw new IllegalArgumentException("Choose 1 to 7 different participants.");
        if(!Arrays.asList("equal","exact","percent","shares").contains(mode))throw new IllegalArgumentException("Choose a valid split method.");
        long[] result=new long[size],weights=new long[size],remainders=new long[size];
        if(mode.equals("exact")) {
            if(values.size()!=size)throw new IllegalArgumentException("Enter every participant’s amount.");
            long sum=0;for(int i=0;i<size;i++){result[i]=decimal(values.get(i),true);sum+=result[i];}
            if(sum!=total)throw new IllegalArgumentException("Exact amounts must add up to the expense.");
            return result;
        }
        long sum=0;
        for(int i=0;i<size;i++) {
            if(mode.equals("equal"))weights[i]=1;
            else {
                if(values.size()!=size||!values.get(i).matches("\\d{1,5}(\\.\\d{1,2})?"))throw new IllegalArgumentException("Enter nonnegative weights with at most two decimals.");
                weights[i]=decimal(values.get(i),true);
            }
            sum+=weights[i];
        }
        if(sum==0)throw new IllegalArgumentException("At least one share must be positive.");
        if(mode.equals("percent")&&sum!=10000)throw new IllegalArgumentException("Percentages must add up to 100.");
        long remaining=total;
        for(int i=0;i<size;i++){result[i]=total*weights[i]/sum;remainders[i]=total*weights[i]%sum;remaining-=result[i];}
        for(int j=0;j<remaining;j++){int best=0;for(int i=1;i<size;i++)if(remainders[i]>remainders[best])best=i;result[best]++;remainders[best]=-1;}
        return result;
    }
    static final class Debt {
        final String from,to; final long cents;
        Debt(String from,String to,long cents){this.from=from;this.to=to;this.cents=cents;}
    }
    static List<Debt> debts(Map<String,Long> balances) {
        Map<String,Long> remaining=new LinkedHashMap<>(balances);List<Debt> debts=new ArrayList<>();
        for(String from:remaining.keySet())if(remaining.get(from)<0)for(String to:remaining.keySet())if(remaining.get(to)>0){
            long cents=Math.min(-remaining.get(from),remaining.get(to));
            if(cents>0){debts.add(new Debt(from,to,cents));remaining.put(from,remaining.get(from)+cents);remaining.put(to,remaining.get(to)-cents);}
        }
        return debts;
    }
}
