package com.splitledger.app;

import java.net.URI;
import java.net.URLEncoder;

/** Invitation content and strict link parsing, independent of Android UI classes. */
final class InviteLinks {
    static final String HOST="splitledger-35b74.web.app";
    static final String BASE="https://"+HOST;
    static boolean validCode(String value){return value!=null&&value.matches("[a-f0-9]{32}");}
    static String appLink(String id){if(!validCode(id))throw new IllegalArgumentException("Invalid invitation code.");return "splitledger://invite/"+id;}
    static String webLink(String id){if(!validCode(id))throw new IllegalArgumentException("Invalid invitation code.");return BASE+"/invite/"+id;}
    static String parse(String value){
        if(value==null)return "";String input=value.trim();if(validCode(input))return input;
        try{
            URI uri=new URI(input);
            if(uri.getRawUserInfo()!=null||uri.getPort()!=-1||uri.getRawQuery()!=null||uri.getRawFragment()!=null)return "";
            String path=uri.getPath();String id;
            if("https".equals(uri.getScheme())&&HOST.equals(uri.getHost())&&path!=null&&path.startsWith("/invite/"))id=path.substring(8);
            else if("splitledger".equals(uri.getScheme())&&"invite".equals(uri.getHost())&&path!=null&&path.startsWith("/"))id=path.substring(1);
            else return "";
            if(id.endsWith("/"))id=id.substring(0,id.length()-1);
            return validCode(id)?id:"";
        }catch(Exception e){return "";}
    }
    static String subject(String group){return "Join "+group.replace('\r',' ').replace('\n',' ')+" on SplitLedger";}
    static String body(String group,String email,String id,boolean webReady){
        String message="Hi,\n\nI'd like you to join \""+group+"\" on SplitLedger so we can share expenses.\n\n";
        if(webReady)message+="Join the group:\n"+webLink(id)+"\n\nInstall SplitLedger for Android 7.0+:\n"+BASE+"/downloads/SplitLedger.apk\n\n";
        else message+="Open in SplitLedger after installing the APK I share with you:\n"+appLink(id)+"\n\n";
        return message+"Invitation code: "+id+"\n\nSign in or create an account using "+email+", verify your email, then review and accept the invitation.\n\nIf the link does not open, go to Friends > Paste invitation link or code in the app and paste the code above.\n\nThis invitation expires in 7 days.";
    }
    private static String encode(String value){try{return URLEncoder.encode(value,"UTF-8").replace("+","%20");}catch(Exception e){throw new IllegalStateException(e);}}
    static String mailto(String email,String subject,String body){return "mailto:"+encode(email)+"?subject="+encode(subject)+"&body="+encode(body);}
}
