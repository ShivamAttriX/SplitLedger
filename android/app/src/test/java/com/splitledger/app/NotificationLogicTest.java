package com.splitledger.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class NotificationLogicTest {
    @Test public void debtsAndReceivablesAreNotNettedAcrossGroupsOrCurrencies(){
        Map<String,NotificationLogic.Total> totals=NotificationLogic.totals(Arrays.asList(new NotificationLogic.Balance("home","INR",2500),new NotificationLogic.Balance("trip","INR",-1000),new NotificationLogic.Balance("dinner","USD",-300)),"");
        assertEquals(1000,totals.get("INR").owe);assertEquals(2500,totals.get("INR").receive);assertEquals(300,totals.get("USD").owe);assertTrue(NotificationLogic.outstanding(totals));
    }
    @Test public void groupScopeAndSettledBalances(){
        Map<String,NotificationLogic.Total> totals=NotificationLogic.totals(Arrays.asList(new NotificationLogic.Balance("home","INR",0),new NotificationLogic.Balance("trip","INR",-1000)),"home");assertFalse(NotificationLogic.outstanding(totals));
    }
    @Test public void alertsIgnoreHistoryOwnEntriesPaymentsAndDuplicateRecords(){
        List<NotificationLogic.Expense> entries=Arrays.asList(new NotificationLogic.Expense("old","g","bob",false),new NotificationLogic.Expense("mine","g","alice",false),new NotificationLogic.Expense("pay","g","bob",true),new NotificationLogic.Expense("new","g","bob",false),new NotificationLogic.Expense("new","g","bob",false),new NotificationLogic.Expense("history","just-joined","bob",false));
        assertEquals(Collections.singletonList("g:new"),NotificationLogic.unseen(entries,new HashSet<>(Collections.singletonList("g:old")),new HashSet<>(Collections.singletonList("g")),"alice"));
    }
}
