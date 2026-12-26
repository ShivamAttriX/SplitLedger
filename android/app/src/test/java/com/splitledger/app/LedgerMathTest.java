package com.splitledger.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class LedgerMathTest {
    @Test public void moneyAndModes() {
        assertEquals(1001,LedgerMath.amount("10.01"));
        assertArrayEquals(new long[]{334,334,333},LedgerMath.split(1001,Arrays.asList("a","b","c"),"equal",Collections.emptyList()));
        assertArrayEquals(new long[]{400,601},LedgerMath.split(1001,Arrays.asList("a","b"),"exact",Arrays.asList("4.00","6.01")));
        assertArrayEquals(new long[]{601,400},LedgerMath.split(1001,Arrays.asList("a","b"),"percent",Arrays.asList("60","40")));
        assertArrayEquals(new long[]{667,334},LedgerMath.split(1001,Arrays.asList("a","b"),"shares",Arrays.asList("2","1")));
    }
    @Test public void conservationAndLargeValues() {
        for(int n=1;n<=7;n++)for(long total:new long[]{1,2,3,99,1001,9999999999L}) {
            List<String> people=new ArrayList<>(),weights=new ArrayList<>();for(int i=0;i<n;i++){people.add("p"+i);weights.add("99999.99");}
            long sum=0;for(long value:LedgerMath.split(total,people,"shares",weights)){assertTrue(value>=0);sum+=value;}assertEquals(total,sum);
        }
    }
    @Test public void invalidInputsRejected() {
        for(String value:new String[]{"0","-1","NaN","1.001","100000000.00",""})try{LedgerMath.amount(value);fail(value);}catch(IllegalArgumentException expected){}
        try{LedgerMath.split(100,Arrays.asList("a","a"),"equal",Collections.emptyList());fail();}catch(IllegalArgumentException expected){}
        try{LedgerMath.split(100,Arrays.asList("a","b"),"percent",Arrays.asList("40","40"));fail();}catch(IllegalArgumentException expected){}
        try{LedgerMath.split(100,Arrays.asList("a","b"),"shares",Arrays.asList("0","0"));fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void debtSimplificationPreservesBalance() {
        Map<String,Long> balance=new LinkedHashMap<>();balance.put("a",600L);balance.put("b",-300L);balance.put("c",-300L);
        for(LedgerMath.Debt d:LedgerMath.debts(balance)){balance.put(d.from,balance.get(d.from)+d.cents);balance.put(d.to,balance.get(d.to)-d.cents);}
        for(long value:balance.values())assertEquals(0,value);
    }
}
