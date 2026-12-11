package com.musicschool.diary.entity;

public enum BreakType {
    AUTUMN("Осінні канікули"),
    WINTER("Зимові канікули"),
    SPRING("Весняні канікули"),
    FIRST_GRADE_EXTRA("Додаткові канікули (1 клас)"),
    HOLIDAY("Вихідний / святковий день");

    private final String defaultTitle;

    BreakType(String defaultTitle) {
        this.defaultTitle = defaultTitle;
    }

    public String getDefaultTitle() {
        return defaultTitle;
    }
}