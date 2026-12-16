package com.parkourai.core.model;

public enum AttemptOutcome {
    SUCCESS,
    FAILURE,
    INVALID;

    public static AttemptOutcome fromString(String value) {
        if (value == null) {
            return FAILURE;
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return FAILURE;
        }
    }
}
