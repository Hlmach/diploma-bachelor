package com.musicschool.diary.dto;

public enum CuratorScheduleCategory {
    WHOLE_CLASS("Увесь клас"),
    SUBGROUP("Підгрупа"),
    INDIVIDUAL("Індивідуальне");

    private final String displayName;

    CuratorScheduleCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}