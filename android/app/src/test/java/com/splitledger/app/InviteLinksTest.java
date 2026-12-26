package com.splitledger.app;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.URLDecoder;

public class InviteLinksTest {
    private static final String ID="0123456789abcdef0123456789abcdef";
    @Test public void acceptsOnlyOwnLinksAndCodes(){
        assertEquals(ID,InviteLinks.parse(ID));assertEquals(ID,InviteLinks.parse(InviteLinks.appLink(ID)));assertEquals(ID,InviteLinks.parse(InviteLinks.webLink(ID)));assertEquals(ID,InviteLinks.parse(InviteLinks.webLink(ID)+"/"));
        for(String value:new String[]{"https://evil.example/invite/"+ID,"http://"+InviteLinks.HOST+"/invite/"+ID,"https://"+InviteLinks.HOST+".evil.test/invite/"+ID,"https://user@"+InviteLinks.HOST+"/invite/"+ID,"splitledger://invite/"+ID+"/other",InviteLinks.webLink(ID)+"?email=other@example.com",InviteLinks.webLink(ID)+"#extra","javascript:alert(1)","short",null})assertEquals("",InviteLinks.parse(value));
    }
    @Test public void prefilledEmailContainsEncodedRecipientSubjectAndFullBody()throws Exception{
        String subject=InviteLinks.subject("Food & friends"),body=InviteLinks.body("Food & friends","friend+test@example.com",ID,true);
        String mailto=InviteLinks.mailto("friend+test@example.com",subject,body);
        assertTrue(mailto.startsWith("mailto:friend%2Btest%40example.com?subject="));
        String[] query=mailto.substring(mailto.indexOf('?')+1).split("&");assertEquals(2,query.length);
        assertEquals(subject,URLDecoder.decode(query[0].substring(8),"UTF-8"));assertEquals(body,URLDecoder.decode(query[1].substring(5),"UTF-8"));
        assertTrue(body.contains(InviteLinks.webLink(ID)));assertTrue(body.contains("/downloads/SplitLedger.apk"));assertFalse(mailto.contains("\n"));
    }
    @Test public void unhostedInvitationStillContainsWorkingCodeAndAppRoute(){
        String body=InviteLinks.body("Home","friend@example.com",ID,false);
        assertTrue(body.contains(InviteLinks.appLink(ID)));assertTrue(body.contains("Invitation code: "+ID));assertFalse(body.contains(InviteLinks.BASE));
    }
    @Test public void linkNeverIncludesPrivateEmailAndHeaderCannotInjectNewline(){
        assertFalse(InviteLinks.webLink(ID).contains("@"));assertFalse(InviteLinks.subject("Home\r\nBcc: other").contains("\n"));
    }
}
