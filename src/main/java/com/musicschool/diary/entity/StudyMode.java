package com.musicschool.diary.entity;

public enum StudyMode {
    ONSITE("Очна"),
    INDIVIDUAL("Індивідуальна");

    private final String displayName;

    StudyMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static StudyMode fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return ONSITE;
        }
        try {
            return StudyMode.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ONSITE;
        }
    }
}