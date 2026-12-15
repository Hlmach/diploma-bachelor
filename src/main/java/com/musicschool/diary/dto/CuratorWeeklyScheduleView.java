package com.musicschool.diary.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.musicschool.diary.entity.SchoolBell;
import com.musicschool.diary.entity.SchoolShift;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.User;

public class CuratorWeeklyScheduleView {

    private final StudyGroup studyGroup;
    private final LocalDate referenceDate;
    private final LocalDate weekStart;
    private final LocalDate weekEnd;
    private final LocalDate prevWeekDate;
    private final LocalDate nextWeekDate;
    private final boolean currentWeek;
    private final boolean numeratorWeek;
    private final long semesterWeekNumber;

    private final SchoolShift effectiveShift;
    private final Map<Integer, SchoolBell> bellsByLesson;
    private final List<CuratorDayHeaderDto> days;
    private final List<Integer> lessonNumbers;
    private final Map<Integer, Map<DayOfWeek, List<CuratorScheduleItemDto>>> scheduleGrid;

    private final List<StudyGroup> subgroups;
    private final List<User> individualStudents;

    private final int totalCount;
    private final int wholeClassCount;
    private final int subgroupCount;
    private final int individualCount;
    private final int substitutedCount;

    private final boolean hideEntireGrid;
    private final String bannerReason;

    public CuratorWeeklyScheduleView(
            StudyGroup studyGroup,
            LocalDate referenceDate,
            LocalDate weekStart,
            LocalDate weekEnd,
            LocalDate prevWeekDate,
            LocalDate nextWeekDate,
            boolean currentWeek,
            boolean numeratorWeek,
            long semesterWeekNumber,
            SchoolShift effectiveShift,
            Map<Integer, SchoolBell> bellsByLesson,
            List<CuratorDayHeaderDto> days,
            List<Integer> lessonNumbers,
            Map<Integer, Map<DayOfWeek, List<CuratorScheduleItemDto>>> scheduleGrid,
            List<StudyGroup> subgroups,
            List<User> individualStudents,
            int totalCount,
            int wholeClassCount,
            int subgroupCount,
            int individualCount,
            int substitutedCount,
            boolean hideEntireGrid,
            String bannerReason) {
        this.studyGroup = studyGroup;
        this.referenceDate = referenceDate;
        this.weekStart = weekStart;
        this.weekEnd = weekEnd;
        this.prevWeekDate = prevWeekDate;
        this.nextWeekDate = nextWeekDate;
        this.currentWeek = currentWeek;
        this.numeratorWeek = numeratorWeek;
        this.semesterWeekNumber = semesterWeekNumber;
        this.effectiveShift = effectiveShift;
        this.bellsByLesson = bellsByLesson != null ? bellsByLesson : Collections.emptyMap();
        this.days = days != null ? days : Collections.emptyList();
        this.lessonNumbers = lessonNumbers != null ? lessonNumbers : Collections.emptyList();
        this.scheduleGrid = scheduleGrid != null ? scheduleGrid : Collections.emptyMap();
        this.subgroups = subgroups != null ? subgroups : Collections.emptyList();
        this.individualStudents = individualStudents != null ? individualStudents : Collections.emptyList();
        this.totalCount = totalCount;
        this.wholeClassCount = wholeClassCount;
        this.subgroupCount = subgroupCount;
        this.individualCount = individualCount;
        this.substitutedCount = substitutedCount;
        this.hideEntireGrid = hideEntireGrid;
        this.bannerReason = bannerReason;
    }

    public List<CuratorScheduleItemDto> getItems(Integer lessonNumber, DayOfWeek dayOfWeek) {
        if (lessonNumber == null || dayOfWeek == null) {
            return Collections.emptyList();
        }
        Map<DayOfWeek, List<CuratorScheduleItemDto>> byDay = scheduleGrid.get(lessonNumber);
        if (byDay == null) {
            return Collections.emptyList();
        }
        return byDay.getOrDefault(dayOfWeek, Collections.emptyList());
    }

    public SchoolBell getBell(Integer lessonNumber) {
        return lessonNumber != null ? bellsByLesson.get(lessonNumber) : null;
    }

    public StudyGroup getStudyGroup() {
        return studyGroup;
    }

    public LocalDate getReferenceDate() {
        return referenceDate;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public LocalDate getWeekEnd() {
        return weekEnd;
    }

    public LocalDate getPrevWeekDate() {
        return prevWeekDate;
    }

    public LocalDate getNextWeekDate() {
        return nextWeekDate;
    }

    public boolean isCurrentWeek() {
        return currentWeek;
    }

    public boolean isNumeratorWeek() {
        return numeratorWeek;
    }

    public long getSemesterWeekNumber() {
        return semesterWeekNumber;
    }

    public SchoolShift getEffectiveShift() {
        return effectiveShift;
    }

    public Map<Integer, SchoolBell> getBellsByLesson() {
        return bellsByLesson;
    }

    public List<CuratorDayHeaderDto> getDays() {
        return days;
    }

    public List<Integer> getLessonNumbers() {
        return lessonNumbers;
    }

    public Map<Integer, Map<DayOfWeek, List<CuratorScheduleItemDto>>> getScheduleGrid() {
        return scheduleGrid;
    }

    public List<StudyGroup> getSubgroups() {
        return subgroups;
    }

    public List<User> getIndividualStudents() {
        return individualStudents;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getWholeClassCount() {
        return wholeClassCount;
    }

    public int getSubgroupCount() {
        return subgroupCount;
    }

    public int getIndividualCount() {
        return individualCount;
    }

    public int getSubstitutedCount() {
        return substitutedCount;
    }

    public boolean isHideEntireGrid() {
        return hideEntireGrid;
    }

    public String getBannerReason() {
        return bannerReason;
    }

    public boolean hasLessons() {
        return totalCount > 0;
    }
}