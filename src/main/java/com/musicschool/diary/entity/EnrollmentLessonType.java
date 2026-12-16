package com.musicschool.diary.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "enrollment_lesson_types",
    uniqueConstraints = @UniqueConstraint(columnNames = {"enrollment_id", "school_lesson_type_id"})
)
public class EnrollmentLessonType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_lesson_type_id", nullable = false)
    private SchoolLessonType schoolLessonType;

    @Column(name = "custom_weight")
    private Double customWeight;

    @Column(name = "counts_toward_thematic", nullable = false)
    private Boolean countsTowardThematic = true;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public EnrollmentLessonType() {
    }

    public EnrollmentLessonType(
            Enrollment enrollment,
            SchoolLessonType schoolLessonType,
            Double customWeight,
            Boolean countsTowardThematic,
            Integer sortOrder,
            Boolean isActive) {
        this.enrollment = enrollment;
        this.schoolLessonType = schoolLessonType;
        this.customWeight = customWeight;
        this.countsTowardThematic = (countsTowardThematic != null) ? countsTowardThematic : true;
        this.sortOrder = (sortOrder != null) ? sortOrder : 0;
        this.isActive = (isActive != null) ? isActive : true;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.countsTowardThematic == null) {
            this.countsTowardThematic = true;
        }
        if (this.sortOrder == null) {
            this.sortOrder = 0;
        }
        if (this.isActive == null) {
            this.isActive = true;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public double getEffectiveWeight() {
        if (this.customWeight != null && this.customWeight > 0) {
            return this.customWeight;
        }
        if (this.schoolLessonType != null
                && this.schoolLessonType.getWeight() != null
                && this.schoolLessonType.getWeight() > 0) {
            return this.schoolLessonType.getWeight();
        }
        return 1.0;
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

    public SchoolLessonType getSchoolLessonType() {
        return schoolLessonType;
    }

    public void setSchoolLessonType(SchoolLessonType schoolLessonType) {
        this.schoolLessonType = schoolLessonType;
    }

    public Double getCustomWeight() {
        return customWeight;
    }

    public void setCustomWeight(Double customWeight) {
        this.customWeight = customWeight;
    }

    public Boolean getCountsTowardThematic() {
        return countsTowardThematic;
    }

    public void setCountsTowardThematic(Boolean countsTowardThematic) {
        this.countsTowardThematic = countsTowardThematic;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}