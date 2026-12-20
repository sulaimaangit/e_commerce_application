package com.example.auth_service.support;

import java.nio.charset.StandardCharsets;

/** 8-72 characters (BCrypt ignores anything past 72 bytes) with at least one letter and one digit. */
public final class PasswordPolicy {
    public static final String MESSAGE = "Use 8 to 72 characters with at least one letter and one number.";

    private PasswordPolicy() { }

    public static boolean acceptable(String password) {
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
