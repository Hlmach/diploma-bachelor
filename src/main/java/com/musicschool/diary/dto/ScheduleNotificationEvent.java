package com.musicschool.diary.dto;

public record ScheduleNotificationEvent(
        String eventKey,
        Integer recipientUserId,
        String category,
        String title,
        String message,
        String actionUrl
) {}