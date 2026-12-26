package com.splitledger.app;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Pure JVM-testable authentication & input security helpers.
 * Follows anti-enumeration, strict validation, and rate-limit cooldown practices.
 */
final class AuthSecurity {
    static final int MIN_PASSWORD_LENGTH = 8;
    static final int MAX_PASSWORD_LENGTH = 128;
    static final int MAX_NAME_LENGTH = 60;
    static final int MAX_EMAIL_LENGTH = 254;
    static final long RESEND_COOLDOWN_MILLIS = 60_000L;

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    private static final Set<String> COMMON_WEAK_PASSWORDS = new HashSet<>(Arrays.asList(
            "password", "password1", "password123", "12345678", "123456789", "1234567890",
            "qwerty123", "qwertyui", "letmein1", "welcome1", "admin123", "iloveyou",
            "splitledger", "passw0rd", "abc12345", "11111111", "00000000"
    ));

    static final class PasswordStrength {
        final int score; // 0..4
        final String label;
        final String hint;
        PasswordStrength(int score, String label, String hint) {
            this.score = score;
            this.label = label;
            this.hint = hint;
        }
    }

    private AuthSecurity() {}

    static String normalizeEmail(String raw) {
        if (raw == null) throw new IllegalArgumentException("Enter a valid email address.");
        String e = raw.trim().toLowerCase(Locale.ROOT);
        if (e.isEmpty() || e.length() > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.matcher(e).matches()) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        return e;
    }

    static String sanitizeName(String raw) {
        if (raw == null) throw new IllegalArgumentException("Enter a valid name.");
        // Strip control characters (CR/LF/tabs/etc.) to prevent header/log injection.
        String cleaned = raw.replaceAll("[\\p{Cntrl}]+", " ").trim().replaceAll("\\s{2,}", " ");
        if (cleaned.isEmpty() || cleaned.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter a name between 1 and " + MAX_NAME_LENGTH + " characters.");
        }
        return cleaned;
    }

    static void validateNewPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Use a password with at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at most " + MAX_PASSWORD_LENGTH + " characters.");
        }
        if (COMMON_WEAK_PASSWORDS.contains(password.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Choose a less common password.");
        }
        if (allSameChar(password)) {
            throw new IllegalArgumentException("Avoid repeating a single character.");
        }
    }

    static void validatePasswordMatch(String password, String confirm) {
        if (confirm == null || !confirm.equals(password)) {
            throw new IllegalArgumentException("Passwords do not match.");
        }
    }

    static PasswordStrength assessPassword(String password) {
        if (password == null || password.isEmpty()) {
            return new PasswordStrength(0, "Too short", "Use 8+ characters with a mix of letters and numbers.");
        }
        if (COMMON_WEAK_PASSWORDS.contains(password.toLowerCase(Locale.ROOT)) || allSameChar(password)) {
            return new PasswordStrength(1, "Weak", "Avoid common passwords or repeated characters.");
        }
        int score = 0;
        if (password.length() >= 8) score++;
        if (password.length() >= 12) score++;
        boolean hasLower = false, hasUpper = false, hasDigit = false, hasSymbol = false;
        for (int i = 0; i < password.length(); i++) {
            char ch = password.charAt(i);
            if (Character.isLowerCase(ch)) hasLower = true;
            else if (Character.isUpperCase(ch)) hasUpper = true;
            else if (Character.isDigit(ch)) hasDigit = true;
            else hasSymbol = true;
        }
        int classes = (hasLower ? 1 : 0) + (hasUpper ? 1 : 0) + (hasDigit ? 1 : 0) + (hasSymbol ? 1 : 0);
        if (classes >= 2) score++;
        if (classes >= 3 && password.length() >= 10) score++;
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return new PasswordStrength(0, "Too short", "Add " + (MIN_PASSWORD_LENGTH - password.length()) + " more character(s).");
        }
        switch (Math.min(4, score)) {
            case 4: return new PasswordStrength(4, "Strong", "Great password.");
            case 3: return new PasswordStrength(3, "Good", "Consider 12+ characters or a symbol for extra strength.");
            case 2: return new PasswordStrength(2, "Fair", "Add uppercase letters, numbers, or symbols.");
            default: return new PasswordStrength(1, "Weak", "Mix letters, numbers, and symbols.");
        }
    }

    private static boolean allSameChar(String s) {
        if (s.length() < 2) return false;
        char first = s.charAt(0);
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) != first) return false;
        }
        return true;
    }

    /** Returns remaining seconds before another verification email can be sent (0 when allowed). */
    static int resendCooldownSeconds(long lastSentMillis, long nowMillis) {
        if (lastSentMillis <= 0 || nowMillis <= lastSentMillis) {
            return lastSentMillis > 0 && nowMillis == lastSentMillis ? (int) (RESEND_COOLDOWN_MILLIS / 1000L) : 0;
        }
        long elapsed = nowMillis - lastSentMillis;
        if (elapsed >= RESEND_COOLDOWN_MILLIS) return 0;
        return (int) Math.ceil((RESEND_COOLDOWN_MILLIS - elapsed) / 1000.0);
    }

    /** Short non-sensitive UID display for support/diagnostics (never exposes tokens). */
    static String shortUid(String uid) {
        if (uid == null || uid.trim().isEmpty()) return "—";
        String clean = uid.trim();
        return clean.length() <= 10 ? clean : clean.substring(0, 6) + "…" + clean.substring(clean.length() - 4);
    }

    /**
     * Maps Firebase Auth error codes to safe, actionable user messages.
     * Deliberately merges invalid credential / wrong password / unknown user to prevent account enumeration.
     */
    static String friendlyAuthError(String errorCode, String fallback) {
        if (errorCode == null) {
            return fallback == null || fallback.isEmpty() ? "Unable to complete authentication." : fallback;
        }
        switch (errorCode) {
            case "ERROR_OPERATION_NOT_ALLOWED":
                return "This sign-in method is disabled in Firebase Console. Enable it under Authentication → Sign-in method.";
            case "ERROR_INVALID_CREDENTIAL":
            case "ERROR_WRONG_PASSWORD":
            case "ERROR_USER_NOT_FOUND":
                return "The email or password is incorrect.";
            case "ERROR_INVALID_EMAIL":
                return "Enter a valid email address.";
            case "ERROR_EMAIL_ALREADY_IN_USE":
                return "An account with this email already exists. Try signing in or resetting your password.";
            case "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL":
                return "This email is already linked to another sign-in method. Sign in with your original method first.";
            case "ERROR_CREDENTIAL_ALREADY_IN_USE":
                return "This sign-in credential is already linked to a different account.";
            case "ERROR_WEAK_PASSWORD":
                return "Choose a stronger password (at least 8 characters with a mix of letters and numbers).";
            case "ERROR_TOO_MANY_REQUESTS":
                return "Too many attempts right now. Wait a minute and try again.";
            case "ERROR_USER_DISABLED":
                return "This account has been disabled. Contact the app administrator.";
            case "ERROR_REQUIRES_RECENT_LOGIN":
                return "For your security, please sign in again before completing this action.";
            case "ERROR_NETWORK_REQUEST_FAILED":
                return "Network error. Check your internet connection and try again.";
            case "ERROR_USER_TOKEN_EXPIRED":
            case "ERROR_INVALID_USER_TOKEN":
                return "Your session expired. Please sign in again.";
            default:
                return fallback == null || fallback.isEmpty() ? "Authentication failed. Please try again." : fallback;
        }
    }
}
