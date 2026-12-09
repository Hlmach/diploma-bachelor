package com.musicschool.diary.entity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "schedule_slots")
public class ScheduleSlot {

    public static final String PARITY_EVERY = "EVERY";
    public static final String PARITY_NUMERATOR = "NUMERATOR";
    public static final String PARITY_DENOMINATOR = "DENOMINATOR";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 16)
    private DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "lesson_number")
    private Integer lessonNumber;

    @Column(name = "room", length = 100)
    private String room;

    @Column(name = "lesson_type", length = 32)
    private String lessonType = "PRACTICAL";

    @Column(name = "week_parity", nullable = false, length = 16)
    private String weekParity = PARITY_EVERY;

    @Column(name = "valid_from")
    private LocalDate validFrom;

    @Column(name = "valid_to")
    private LocalDate validTo;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public ScheduleSlot() {
    }

    public boolean isActiveOnDate(LocalDate date) {
        if (!Boolean.TRUE.equals(this.isActive) || date == null) {
            return false;
        }
        if (this.dayOfWeek != null && date.getDayOfWeek() != this.dayOfWeek) {
            return false;
        }
        if (this.validFrom != null && date.isBefore(this.validFrom)) {
            return false;
        }
        if (this.validTo != null && date.isAfter(this.validTo)) {
            return false;
        }

        String parity = getNormalizedParity();
        if (PARITY_EVERY.equals(parity)) {
            return true;
        }

        boolean numeratorWeek = resolveNumeratorWeek(date);
        if (PARITY_NUMERATOR.equals(parity)) {
            return numeratorWeek;
        }
        if (PARITY_DENOMINATOR.equals(parity)) {
            return !numeratorWeek;
        }
        return true;
    }

    public boolean conflictsWithParity(String otherParity) {
        String p1 = getNormalizedParity();
        String p2 = normalizeParity(otherParity);
        if (PARITY_EVERY.equals(p1) || PARITY_EVERY.equals(p2)) {
            return true;
        }
        return p1.equals(p2);
    }

    public String getNormalizedParity() {
        return normalizeParity(this.weekParity);
    }

    public static String normalizeParity(String value) {
        if (value == null || value.isBlank()) {
            return PARITY_EVERY;
        }
        String upper = value.trim().toUpperCase();
        if (PARITY_NUMERATOR.equals(upper) || PARITY_DENOMINATOR.equals(upper)) {
            return upper;
        }
        return PARITY_EVERY;
    }

    private boolean resolveNumeratorWeek(LocalDate date) {
        School targetSchool = (this.school != null)
                ? this.school
                : (this.enrollment != null ? this.enrollment.getSchool() : null);

        if (targetSchool != null) {
            return targetSchool.isNumeratorWeek(date);
        }

        LocalDate anchor = LocalDate.of(date.getYear(), 9, 1);
        LocalDate anchorMonday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate targetMonday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        long weeksBetween = ChronoUnit.WEEKS.between(anchorMonday, targetMonday);
        return Math.floorMod(weeksBetween, 2) == 0;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public School getSchool() {
        return school;
    }

    public void setSchool(School school) {
        this.school = school;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Enrollment enrollment) {
        this.enrollment = enrollment;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(DayOfWeek dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public Integer getLessonNumber() {
        return lessonNumber;
    }

    public void setLessonNumber(Integer lessonNumber) {
        this.lessonNumber = lessonNumber;
    }

    public String getRoom() {
        return room;
    }

    public void setRoom(String room) {
        this.room = room;
    }

    public String getLessonType() {
        return lessonType;
    }

    public void setLessonType(String lessonType) {
        this.lessonType = lessonType;
    }

    public String getWeekParity() {
        return weekParity;
    }

    public void setWeekParity(String weekParity) {
        this.weekParity = normalizeParity(weekParity);
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}