package com.musicschool.diary.dto;

public class SubjectStatsDTO {
    private String name;
    private long count;
    private int percentage;

    public SubjectStatsDTO(String name, long count, int percentage) {
        this.name = name;
        this.count = count;
        this.percentage = percentage;
    }

    public String getName() { return name; }
    public long getCount() { return count; }
    public int getPercentage() { return percentage; }
}