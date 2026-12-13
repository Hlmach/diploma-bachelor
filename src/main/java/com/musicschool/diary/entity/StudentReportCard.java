package com.musicschool.diary.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "student_report_cards",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_report_card_student_year_period",
            columnNames = {"study_group_id", "student_id", "academic_year_id", "period_type"}
        )
    }
)
public class StudentReportCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "study_group_id", nullable = false)
    private StudyGroup studyGroup;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "academic_year_id", nullable = false)
    private AcademicYear academicYear;

    @Column(name = "period_type", nullable = false, length = 20)
    private String periodType;

    @Column(name = "missed_total", nullable = false)
    private Integer missedTotal = 0;

    @Column(name = "missed_illness", nullable = false)
    private Integer missedIllness = 0;

    @Column(name = "council_decision", length = 255)
    private String councilDecision;

    @Column(name = "protocol_number", length = 50)
    private String protocolNumber;

    @Column(name = "protocol_date")
    private LocalDate protocolDate;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "reportCard", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("journalOrder ASC, id ASC")
    private List<StudentReportCardItem> items = new ArrayList<>();

    public StudentReportCard() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
        if (this.missedTotal == null) {
            this.missedTotal = 0;
        }
        if (this.missedIllness == null) {
            this.missedIllness = 0;
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "DRAFT";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
        if (this.missedTotal == null) {
            this.missedTotal = 0;
        }
        if (this.missedIllness == null) {
            this.missedIllness = 0;
        }
    }

    public boolean isPublished() {
        return "PUBLISHED".equalsIgnoreCase(this.status);
    }

    public String getPeriodDisplayName() {
        if ("TERM_1".equalsIgnoreCase(this.periodType)) {
            return "І семестр";
        }
        if ("TERM_2".equalsIgnoreCase(this.periodType)) {
            return "ІІ семестр";
        }
        if ("ANNUAL".equalsIgnoreCase(this.periodType)) {
            return "Річний табель";
        }
        return this.periodType != null ? this.periodType : "";
    }

    public String getNumericAverageDisplay() {
        if (this.items == null || this.items.isEmpty()) {
            return "—";
        }
        double sum = 0.0;
        int count = 0;
        for (StudentReportCardItem item : this.items) {
            String val = item.getEffectiveDisplayGrade(this.periodType);
            if (val == null || val.isBlank()) {
                continue;
            }
            try {
                int grade = Integer.parseInt(val.trim());
                if (grade > 0) {
                    sum += grade;
                    count++;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return count > 0 ? String.format(Locale.US, "%.1f", sum / count) : "—";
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

    public StudyGroup getStudyGroup() {
        return studyGroup;
    }

    public void setStudyGroup(StudyGroup studyGroup) {
        this.studyGroup = studyGroup;
    }

    public User getStudent() {
        return student;
    }

    public void setStudent(User student) {
        this.student = student;
    }

    public AcademicYear getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(AcademicYear academicYear) {
        this.academicYear = academicYear;
    }

    public String getPeriodType() {
        return periodType;
    }

    public void setPeriodType(String periodType) {
        this.periodType = periodType;
    }

    public Integer getMissedTotal() {
        return missedTotal != null ? missedTotal : 0;
    }

    public void setMissedTotal(Integer missedTotal) {
        this.missedTotal = (missedTotal != null && missedTotal >= 0) ? missedTotal : 0;
    }

    public Integer getMissedIllness() {
        return missedIllness != null ? missedIllness : 0;
    }

    public void setMissedIllness(Integer missedIllness) {
        this.missedIllness = (missedIllness != null && missedIllness >= 0) ? missedIllness : 0;
    }

    public String getCouncilDecision() {
        return councilDecision;
    }

    public void setCouncilDecision(String councilDecision) {
        this.councilDecision = councilDecision;
    }

    public String getProtocolNumber() {
        return protocolNumber;
    }

    public void setProtocolNumber(String protocolNumber) {
        this.protocolNumber = protocolNumber;
    }

    public LocalDate getProtocolDate() {
        return protocolDate;
    }

    public void setProtocolDate(LocalDate protocolDate) {
        this.protocolDate = protocolDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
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

    public List<StudentReportCardItem> getItems() {
        return items;
    }

    public void setItems(List<StudentReportCardItem> items) {
        this.items = items;
    }
}