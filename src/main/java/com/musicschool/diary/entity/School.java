package com.musicschool.diary.entity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "schools")
public class School {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "short_name", length = 80)
    private String shortName;

    @Column(length = 100)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "school_type", nullable = false, length = 30)
    private SchoolType schoolType = SchoolType.GENERAL;

    @Column(name = "curator_label", nullable = false, length = 60)
    private String curatorLabel = "Класний керівник";

    @Column(name = "group_label", nullable = false, length = 60)
    private String groupLabel = "Клас / Група";

    @Column(name = "lesson_label", nullable = false, length = 60)
    private String lessonLabel = "Урок";

    @Column(name = "default_teaching_format", nullable = false, length = 20)
    private String defaultTeachingFormat = "GROUP";

    @Column(name = "max_grade", nullable = false)
    private Integer maxGrade = 12;

    @Column(name = "semester_start_date")
    private LocalDate semesterStartDate;

    @Column(name = "semester_end_date")
    private LocalDate semesterEndDate;

    @Column(name = "invert_week_parity", nullable = false)
    private Boolean invertWeekParity = false;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.isActive == null) {
            this.isActive = true;
        }
        if (this.maxGrade == null || this.maxGrade < 1) {
            this.maxGrade = 12;
        }
        if (this.invertWeekParity == null) {
            this.invertWeekParity = false;
        }
    }

    public boolean isNumeratorWeek(LocalDate targetDate) {
        LocalDate date = (targetDate != null) ? targetDate : LocalDate.now();
        LocalDate anchor = (this.semesterStartDate != null)
                ? this.semesterStartDate
                : LocalDate.of(date.getYear(), 9, 1);

        LocalDate anchorMonday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate targetMonday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        long weeksBetween = ChronoUnit.WEEKS.between(anchorMonday, targetMonday);
        boolean numerator = (Math.floorMod(weeksBetween, 2) == 0);

        if (Boolean.TRUE.equals(this.invertWeekParity)) {
            numerator = !numerator;
        }
        return numerator;
    }

    public long getSemesterWeekNumber(LocalDate targetDate) {
        LocalDate date = (targetDate != null) ? targetDate : LocalDate.now();
        LocalDate anchor = (this.semesterStartDate != null)
                ? this.semesterStartDate
                : LocalDate.of(date.getYear(), 9, 1);

        LocalDate anchorMonday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate targetMonday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        long weeksBetween = ChronoUnit.WEEKS.between(anchorMonday, targetMonday);
        return weeksBetween >= 0 ? weeksBetween + 1 : weeksBetween;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public SchoolType getSchoolType() {
        return schoolType;
    }

    public void setSchoolType(SchoolType schoolType) {
        this.schoolType = schoolType;
    }

    public String getCuratorLabel() {
        return curatorLabel;
    }

    public void setCuratorLabel(String curatorLabel) {
        this.curatorLabel = curatorLabel;
    }

    public String getGroupLabel() {
        return groupLabel;
    }

    public void setGroupLabel(String groupLabel) {
        this.groupLabel = groupLabel;
    }

    public String getLessonLabel() {
        return lessonLabel;
    }

    public void setLessonLabel(String lessonLabel) {
        this.lessonLabel = lessonLabel;
    }

    public String getDefaultTeachingFormat() {
        return defaultTeachingFormat;
    }

    public void setDefaultTeachingFormat(String defaultTeachingFormat) {
        this.defaultTeachingFormat = defaultTeachingFormat;
    }

    public Integer getMaxGrade() {
        return maxGrade;
    }

    public void setMaxGrade(Integer maxGrade) {
        this.maxGrade = maxGrade;
    }

    public LocalDate getSemesterStartDate() {
        return semesterStartDate;
    }

    public void setSemesterStartDate(LocalDate semesterStartDate) {
        this.semesterStartDate = semesterStartDate;
    }

    public LocalDate getSemesterEndDate() {
        return semesterEndDate;
    }

    public void setSemesterEndDate(LocalDate semesterEndDate) {
        this.semesterEndDate = semesterEndDate;
    }

    public Boolean getInvertWeekParity() {
        return invertWeekParity;
    }

    public void setInvertWeekParity(Boolean invertWeekParity) {
        this.invertWeekParity = invertWeekParity;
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

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}