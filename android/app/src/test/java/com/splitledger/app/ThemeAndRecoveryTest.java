package com.splitledger.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThemeAndRecoveryTest {
    private double channel(int n){double s=n/255.0;return s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}
    private double luminance(int c){return .2126*channel((c>>16)&255)+.7152*channel((c>>8)&255)+.0722*channel(c&255);}
    private double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    @Test public void bothThemesKeepBodyAndButtonsReadable(){for(ThemeColors c:new ThemeColors[]{ThemeColors.light(),ThemeColors.dark()}){assertTrue(contrast(c.text,c.background)>=4.5);assertTrue(contrast(c.text,c.surface)>=4.5);assertTrue(contrast(c.muted,c.surface)>=4.5);assertTrue(contrast(c.muted,c.background)>=4.5);assertTrue(contrast(c.onPrimary,c.primary)>=4.5);assertTrue(contrast(c.debt,c.surface)>=4.5);}}
    @Test public void actionAndBannerTextKeepContrast(){assertTrue(contrast(0xFF291007,0xFFF45B25)>=4.5);assertTrue(contrast(0xFFFFFFFF,0xFF850E31)>=4.5);for(ThemeColors c:new ThemeColors[]{ThemeColors.light(),ThemeColors.dark()})assertTrue(contrast(c.accent,c.surface)>=4.5);}
    @Test public void recoveryWindowIsThirtyDaysAndRejectsFutureOrUnknownTimestamps(){long deleted=1700000000000L;assertTrue(RecoveryPolicy.available(deleted,deleted));assertTrue(RecoveryPolicy.available(deleted,deleted+RecoveryPolicy.WINDOW_MILLIS-1));assertFalse(RecoveryPolicy.available(deleted,deleted+RecoveryPolicy.WINDOW_MILLIS));assertFalse(RecoveryPolicy.available(deleted,deleted-1));assertFalse(RecoveryPolicy.available(0,deleted));}
    @Test public void onlyCreatorOrOwnerCanOfferRestore(){assertTrue(RecoveryPolicy.authorized("alice","alice","bob"));assertTrue(RecoveryPolicy.authorized("bob","alice","bob"));assertFalse(RecoveryPolicy.authorized("eve","alice","bob"));assertFalse(RecoveryPolicy.authorized("","alice","bob"));}
}
