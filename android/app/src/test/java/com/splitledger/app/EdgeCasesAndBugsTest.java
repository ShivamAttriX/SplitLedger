package com.splitledger.app;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** Regression tests for bugs and edge cases uncovered during code audit. */
public class EdgeCasesAndBugsTest {
    @Test public void ledgerMathSplitRejectsZeroAndNegativeTotals() {
        for (long bad : new long[]{0L, -1L, -5000L}) {
            try {
                LedgerMath.split(bad, Arrays.asList("a", "b"), "equal", Collections.emptyList());
                fail("Expected IllegalArgumentException for total=" + bad);
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("greater than zero"));
            }
        }
    }

    @Test public void ledgerMathRejectsExactMismatchAndInvalidMode() {
        try {
            LedgerMath.split(1000, Arrays.asList("a", "b"), "exact", Arrays.asList("4.00", "5.99"));
            fail("Expected mismatch error");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("add up"));
        }
        try {
            LedgerMath.split(1000, Arrays.asList("a", "b"), "unknown", Collections.emptyList());
            fail("Expected invalid mode error");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test public void recoveryPolicyHandlesNullUserIdSafely() {
        assertFalse(RecoveryPolicy.authorized(null, "alice", "bob"));
        assertFalse(RecoveryPolicy.authorized("", "alice", "bob"));
        assertTrue(RecoveryPolicy.authorized("alice", "alice", null));
        assertTrue(RecoveryPolicy.authorized("bob", null, "bob"));
    }

    @Test public void ledgerInsightsHandlesNullOrMalformedDatesSafely() {
        LedgerInsights.Result r = LedgerInsights.summarize(Arrays.asList(
                new LedgerInsights.Entry(null, 500, 250, false),
                new LedgerInsights.Entry("bad-date", 300, 150, false),
                new LedgerInsights.Entry("2026-12-26", 200, 100, false)
        ));
        assertEquals(1000, r.expenses);
        assertEquals(500, r.share);
        assertEquals(3, r.count);
        assertEquals(1, r.months.size());
        assertEquals(Long.valueOf(200), r.months.get("2026-12"));
    }

    @Test public void notificationLogicHandlesNullAuthorWithoutCrashing() {
        List<NotificationLogic.Expense> entries = Collections.singletonList(
                new NotificationLogic.Expense("e1", "g1", null, false)
        );
        List<String> result = NotificationLogic.unseen(
                entries, Collections.emptySet(), new HashSet<>(Collections.singletonList("g1")), "alice"
        );
        assertEquals(Collections.singletonList("g1:e1"), result);
    }

    @Test public void calculatorReportsOverflowClearly() {
        try {
            AmountCalculator.evaluate("99999999.999");
            fail("Expected overflow error");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("too large"));
        }
        assertEquals("10.00", AmountCalculator.evaluate("10÷3×3"));
        assertEquals("100.50", AmountCalculator.evaluate(" 50.25 + 50.25 "));
    }

    @Test public void sapphireThemeColorsPassContrastChecksInBothModes() {
        for (ThemeColors c : new ThemeColors[]{ThemeColors.light(), ThemeColors.dark()}) {
            assertTrue(contrast(c.text, c.background) >= 4.5);
            assertTrue(contrast(c.text, c.surface) >= 4.5);
            assertTrue(contrast(c.muted, c.background) >= 4.5);
            assertTrue(contrast(c.muted, c.surface) >= 4.5);
            assertTrue(contrast(c.onPrimary, c.primary) >= 4.5);
            assertTrue(contrast(c.accent, c.surface) >= 4.5);
            assertTrue(contrast(c.debt, c.surface) >= 4.5);
        }
    }

    private double channel(int n) {
        double s = n / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    private double luminance(int c) {
        return 0.2126 * channel((c >> 16) & 255)
                + 0.7152 * channel((c >> 8) & 255)
                + 0.0722 * channel(c & 255);
    }

    private double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }
}
