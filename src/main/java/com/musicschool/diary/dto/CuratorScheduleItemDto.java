package com.musicschool.diary.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public class CuratorScheduleItemDto {

    private final Integer slotId;
    private final Integer enrollmentId;
    private final DayOfWeek dayOfWeek;
    private final LocalDate date;
    private final Integer lessonNumber;
    private final LocalTime startTime;
    private final LocalTime endTime;
    private final String subjectName;
    private final String teacherName;
    private final String originalTeacherName;
    private final String roomName;
    private final String lessonType;
    private final String weekParity;
    private final CuratorScheduleCategory category;
    private final Integer subgroupId;
    private final Integer studentId;
    private final String targetLabel;
    private final String fullTargetName;
    private final boolean substituted;
    private final String substitutionNote;

    public CuratorScheduleItemDto(
            Integer slotId,
            Integer enrollmentId,
            DayOfWeek dayOfWeek,
            LocalDate date,
            Integer lessonNumber,
            LocalTime startTime,
            LocalTime endTime,
            String subjectName,
            String teacherName,
            String originalTeacherName,
            String roomName,
            String lessonType,
            String weekParity,
            CuratorScheduleCategory category,
            Integer subgroupId,
            Integer studentId,
            String targetLabel,
            String fullTargetName,
            boolean substituted,
            String substitutionNote) {
        this.slotId = slotId;
        this.enrollmentId = enrollmentId;
        this.dayOfWeek = dayOfWeek;
        this.date = date;
        this.lessonNumber = lessonNumber;
        this.startTime = startTime;
        this.endTime = endTime;
        this.subjectName = subjectName;
        this.teacherName = teacherName;
        this.originalTeacherName = originalTeacherName;
        this.roomName = roomName;
        this.lessonType = lessonType;
        this.weekParity = weekParity;
        this.category = category;
        this.subgroupId = subgroupId;
        this.studentId = studentId;
        this.targetLabel = targetLabel;
        this.fullTargetName = fullTargetName;
        this.substituted = substituted;
        this.substitutionNote = substitutionNote;
    }

    public Integer getSlotId() {
        return slotId;
    }

    public Integer getEnrollmentId() {
        return enrollmentId;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public LocalDate getDate() {
        return date;
    }

    public Integer getLessonNumber() {
        return lessonNumber;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public String getOriginalTeacherName() {
        return originalTeacherName;
    }

    public String getRoomName() {
        return roomName;
    }

    public String getLessonType() {
        return lessonType;
    }

    public String getWeekParity() {
        return weekParity;
    }

    public CuratorScheduleCategory getCategory() {
        return category;
    }

    public String getCategoryCode() {
        return category != null ? category.name() : CuratorScheduleCategory.WHOLE_CLASS.name();
    }

    public Integer getSubgroupId() {
        return subgroupId;
    }

    public Integer getStudentId() {
        return studentId;
    }

    public String getTargetLabel() {
        return targetLabel;
    }

    public String getFullTargetName() {
        return fullTargetName;
    }

    public boolean isSubstituted() {
        return substituted;
    }

    public String getSubstitutionNote() {
        return substitutionNote;
    }

    public boolean isWholeClass() {
        return category == CuratorScheduleCategory.WHOLE_CLASS;
    }

    public boolean isSubgroup() {
        return category == CuratorScheduleCategory.SUBGROUP;
    }

    public boolean isIndividual() {
        return category == CuratorScheduleCategory.INDIVIDUAL;
    }
}