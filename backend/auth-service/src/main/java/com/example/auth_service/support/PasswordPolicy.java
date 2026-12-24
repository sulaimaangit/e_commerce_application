package com.example.auth_service.support;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 8-72 characters (BCrypt ignores anything past 72 bytes) with at least one letter and one digit, and not one of the
 * passwords that every guessing tool tries first.
 */
public final class PasswordPolicy {
    public static final String MESSAGE = "Use 8 to 72 characters with at least one letter and one number.";
    public static final String TOO_COMMON = "That password is too easy to guess. Choose a less common one.";

    /** The most used passwords from public breach lists that would otherwise satisfy the rule above. */
    private static final Set<String> COMMON = Set.of(
            "password1", "password12", "password123", "password1234", "password@123", "password@1", "passw0rd",
            "passw0rd1", "p@ssw0rd", "p@ssw0rd1", "p@ssword1", "p@ssw0rd123", "pass1234", "pass@123", "pass@1234",
            "qwerty12", "qwerty123", "qwerty1234", "qwertyuiop1", "qwerty@123", "1q2w3e4r", "1q2w3e4r5t", "q1w2e3r4",
            "q1w2e3r4t5", "1qaz2wsx", "1qaz2wsx3edc", "zaq12wsx", "zxcvbnm1", "zxcvbnm123", "asdfghjkl1", "asdf1234",
            "abcd1234", "abcd@1234", "abc12345", "abc123456", "abcdef123", "a1b2c3d4", "a1234567", "a12345678",
            "a123456789", "1234567a", "12345678a", "123456789a", "1234qwer", "123456abc", "123qweasd", "123qwe123",
            "admin123", "admin1234", "admin@123", "administrator1", "root1234", "test1234", "test@123", "user1234",
            "welcome1", "welcome123", "welcome@123", "letmein1", "letmein123", "iloveyou1", "iloveyou2", "iloveyou123",
            "monkey123", "dragon123", "sunshine1", "princess1", "football1", "baseball1", "superman1", "batman123",
            "master123", "shadow123", "michael1", "charlie1", "computer1", "internet1", "samsung1", "samsung123",
            "google123", "changeme1", "changeme123", "secret123", "login123", "india123", "india@123", "krishna123",
            "ganesh123", "cricket123", "mumbai123", "rigforge1", "rigforge123");

    private PasswordPolicy() { }

    /** What is wrong with a new password, in words for its user, or empty if it is acceptable. */
    public static Optional<String> problem(String password) {
        if (!wellFormed(password)) return Optional.of(MESSAGE);
        return COMMON.contains(password.toLowerCase(Locale.ROOT)) ? Optional.of(TOO_COMMON) : Optional.empty();
    }

    private static boolean wellFormed(String password) {
        if (password == null || password.length() < 8 || password.length() > 72) return false;
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) return false;
        boolean letter = false;
        boolean digit = false;
        for (char c : password.toCharArray()) {
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
        }
        return letter && digit;
    }
}
