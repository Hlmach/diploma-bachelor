package com.musicschool.diary.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "lesson_sessions")
public class LessonSession {

    public static final String STATUS_PLANNED = "PLANNED";
    public static final String STATUS_CONDUCTED = "CONDUCTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(name = "lesson_date", nullable = false)
    private LocalDateTime lessonDate;

    @Column(name = "lesson_type", nullable = false)
    private String lessonType = "PRACTICAL";

    @Column(length = 255)
    private String topic;

    @Column
    private String homework;

    @Column(name = "status", nullable = false, length = 20)
    private String status = STATUS_CONDUCTED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LessonRecord> records = new ArrayList<>();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "conducted_by_teacher_id")
    private User conductedByTeacher;

    public LessonSession() {
    }

    @PrePersist
    @PreUpdate
    protected void ensureNormalizedStatus() {
        if (status == null || status.isBlank()) {
            status = STATUS_CONDUCTED;
        } else {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            status = STATUS_PLANNED.equals(normalized) ? STATUS_PLANNED : STATUS_CONDUCTED;
        }
    }

    public void addRecord(LessonRecord record) {
        records.add(record);
        record.setSession(this);
    }

    public void removeRecord(LessonRecord record) {
        records.remove(record);
        record.setSession(null);
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Enrollment enrollment) {
        this.enrollment = enrollment;
    }

    public LocalDateTime getLessonDate() {
        return lessonDate;
    }

    public void setLessonDate(LocalDateTime lessonDate) {
        this.lessonDate = lessonDate;
    }

    public String getLessonType() {
        return lessonType;
    }

    public void setLessonType(String lessonType) {
        this.lessonType = lessonType;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getHomework() {
        return homework;
    }

    public void setHomework(String homework) {
        this.homework = homework;
    }

    public String getStatus() {
        return (status != null && !status.isBlank()) ? status : STATUS_CONDUCTED;
    }

    public void setStatus(String status) {
        if (status == null || status.isBlank()) {
            this.status = STATUS_CONDUCTED;
        } else {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            this.status = STATUS_PLANNED.equals(normalized) ? STATUS_PLANNED : STATUS_CONDUCTED;
        }
    }

    public boolean isPlanned() {
        return STATUS_PLANNED.equalsIgnoreCase(getStatus());
    }

    public boolean isConducted() {
        return !isPlanned();
    }

    public void markConducted() {
        this.status = STATUS_CONDUCTED;
    }

    public void markPlanned() {
        this.status = STATUS_PLANNED;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<LessonRecord> getRecords() {
        return records;
    }

    public void setRecords(List<LessonRecord> records) {
        this.records = records;
    }

    public User getConductedByTeacher() {
        return conductedByTeacher;
    }

    public void setConductedByTeacher(User conductedByTeacher) {
        this.conductedByTeacher = conductedByTeacher;
    }

    public User getEffectiveTeacher() {
        if (conductedByTeacher != null) {
            return conductedByTeacher;
        }
        return enrollment != null ? enrollment.getTeacher() : null;
    }

    public boolean isSubstitutedLesson() {
        return conductedByTeacher != null
                && enrollment != null
                && enrollment.getTeacher() != null
                && !Objects.equals(conductedByTeacher.getId(), enrollment.getTeacher().getId());
    }

    public boolean isSubstituted() {
        return isSubstitutedLesson();
    }
}