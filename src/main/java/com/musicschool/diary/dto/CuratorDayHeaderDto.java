package com.musicschool.diary.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;

public class CuratorDayHeaderDto {

    private final DayOfWeek dayOfWeek;
    private final String dayName;
    private final String shortDayName;
    private final LocalDate date;
    private final boolean today;
    private final boolean working;
    private final String nonWorkingReason;

    public CuratorDayHeaderDto(
            DayOfWeek dayOfWeek,
            String dayName,
            String shortDayName,
            LocalDate date,
            boolean today,
            boolean working,
            String nonWorkingReason) {
        this.dayOfWeek = dayOfWeek;
        this.dayName = dayName;
        this.shortDayName = shortDayName;
        this.date = date;
        this.today = today;
        this.working = working;
        this.nonWorkingReason = nonWorkingReason;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public int getDayNumber() {
        return dayOfWeek != null ? dayOfWeek.getValue() : 0;
    }

    public String getDayName() {
        return dayName;
    }

    public String getShortDayName() {
        return shortDayName;
    }

    public LocalDate getDate() {
        return date;
    }

    public boolean isToday() {
        return today;
    }

    public boolean isWorking() {
        return working;
    }

    public String getNonWorkingReason() {
        return nonWorkingReason;
    }
}