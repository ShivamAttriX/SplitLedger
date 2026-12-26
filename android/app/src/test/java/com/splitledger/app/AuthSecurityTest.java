package com.splitledger.app;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** Security & validation unit tests for authentication hardening helpers. */
public class AuthSecurityTest {
    @Test public void emailNormalizationTrimsLowercasesAndRejectsInvalid() {
        assertEquals("alice@example.com", AuthSecurity.normalizeEmail("  Alice@Example.COM "));
        for (String bad : new String[]{null, "", "not-an-email", "a@b", "a b@example.com", "@example.com", "user@domain."}) {
            try {
                AuthSecurity.normalizeEmail(bad);
                fail("Expected error for email: " + bad);
            } catch (IllegalArgumentException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }

    @Test public void nameSanitizerStripsControlCharsAndEnforcesBounds() {
        assertEquals("Shivam Attri", AuthSecurity.sanitizeName("  Shivam\r\n\tAttri  "));
        try {
            AuthSecurity.sanitizeName("\n\r  ");
            fail("Blank name should fail");
        } catch (IllegalArgumentException expected) {}
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 65; i++) tooLong.append('a');
        try {
            AuthSecurity.sanitizeName(tooLong.toString());
            fail("Overlong name should fail");
        } catch (IllegalArgumentException expected) {}
    }

    @Test public void passwordValidationRejectsShortCommonAndRepeated() {
        for (String weak : new String[]{null, "short", "12345678", "password", "Password123", "aaaaaaaa"}) {
            try {
                AuthSecurity.validateNewPassword(weak);
                fail("Expected weak password rejection for: " + weak);
            } catch (IllegalArgumentException expected) {
                assertNotNull(expected.getMessage());
            }
        }
        AuthSecurity.validateNewPassword("Split!2026#Safe");
        AuthSecurity.validatePasswordMatch("Split!2026#Safe", "Split!2026#Safe");
        try {
            AuthSecurity.validatePasswordMatch("Split!2026#Safe", "different");
            fail("Mismatch must fail");
        } catch (IllegalArgumentException expected) {}
    }

    @Test public void passwordStrengthAssessmentScalesCorrectly() {
        assertEquals(0, AuthSecurity.assessPassword("abc").score);
        assertEquals(1, AuthSecurity.assessPassword("password123").score);
        assertEquals(1, AuthSecurity.assessPassword("abcdefgh").score);
        assertTrue(AuthSecurity.assessPassword("Correct!Horse99").score >= 3);
        assertEquals("Strong", AuthSecurity.assessPassword("SplitLedger!2026#Secure").label);
    }

    @Test public void errorMapperPreventsAccountEnumeration() {
        String wrongPw = AuthSecurity.friendlyAuthError("ERROR_WRONG_PASSWORD", "raw");
        String noUser = AuthSecurity.friendlyAuthError("ERROR_USER_NOT_FOUND", "raw");
        String invalidCred = AuthSecurity.friendlyAuthError("ERROR_INVALID_CREDENTIAL", "raw");
        assertEquals(wrongPw, noUser);
        assertEquals(noUser, invalidCred);
        assertTrue(AuthSecurity.friendlyAuthError("ERROR_TOO_MANY_REQUESTS", "").toLowerCase(Locale.ROOT).contains("minute"));
        assertTrue(AuthSecurity.friendlyAuthError("ERROR_REQUIRES_RECENT_LOGIN", "").toLowerCase(Locale.ROOT).contains("sign in again"));
        assertTrue(AuthSecurity.friendlyAuthError("ERROR_EMAIL_ALREADY_IN_USE", "").toLowerCase(Locale.ROOT).contains("already exists"));
    }

    @Test public void resendCooldownComputesRemainingSecondsSafely() {
        long t0 = 1_700_000_000_000L;
        assertEquals(0, AuthSecurity.resendCooldownSeconds(0, t0));
        assertEquals(60, AuthSecurity.resendCooldownSeconds(t0, t0));
        assertEquals(30, AuthSecurity.resendCooldownSeconds(t0, t0 + 30_000L));
        assertEquals(1, AuthSecurity.resendCooldownSeconds(t0, t0 + 59_500L));
        assertEquals(0, AuthSecurity.resendCooldownSeconds(t0, t0 + 60_000L));
    }

    @Test public void shortUidMasksFullIdentifierAndHandlesNull() {
        assertEquals("—", AuthSecurity.shortUid(null));
        assertEquals("—", AuthSecurity.shortUid(""));
        assertEquals("abc123", AuthSecurity.shortUid("abc123"));
        assertEquals("abcdef…6789", AuthSecurity.shortUid("abcdefghijklmnop6789"));
    }
}
