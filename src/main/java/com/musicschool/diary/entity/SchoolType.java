package com.musicschool.diary.entity;

public enum SchoolType {
    GENERAL("Загальноосвітній заклад (ЗЗСО)"),
    ARTS_AND_SPORTS("Мистецькі та спортивні (школи, ліцеї, коледжі)"),
    MILITARY("Військові (військові ліцеї)"),
    SCIENTIFIC("Наукові (дослідницькі та наукові ліцеї)"),
    CULTURAL("Культурологічні заклади");

    private final String displayName;

    SchoolType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}