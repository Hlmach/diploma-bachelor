package com.musicschool.diary.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "student_report_card_items",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_report_card_item_subject",
            columnNames = {"report_card_id", "subject_id"}
        )
    }
)
public class StudentReportCardItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_card_id", nullable = false)
    private StudentReportCard reportCard;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @Column(name = "subject_name", nullable = false, length = 150)
    private String subjectName;

    @Column(name = "teacher_name", length = 150)
    private String teacherName;

    @Column(name = "journal_order", nullable = false)
    private Integer journalOrder = 100;

    @Column(name = "term1_grade", length = 20)
    private String term1Grade;

    @Column(name = "term2_grade", length = 20)
    private String term2Grade;

    @Column(name = "annual_grade", length = 20)
    private String annualGrade;

    @Column(name = "adjusted_grade", length = 20)
    private String adjustedGrade;

    @Column(name = "final_grade", length = 20)
    private String finalGrade;

    public StudentReportCardItem() {
    }

    @PrePersist
    protected void onCreate() {
        if (this.journalOrder == null) {
            this.journalOrder = 100;
        }
    }

    public String getEffectiveDisplayGrade(String periodType) {
        if (this.finalGrade != null && !this.finalGrade.isBlank()) {
            return this.finalGrade;
        }
        if (this.adjustedGrade != null && !this.adjustedGrade.isBlank()) {
            return this.adjustedGrade;
        }
        if ("TERM_1".equalsIgnoreCase(periodType)) {
            return this.term1Grade;
        }
        if ("TERM_2".equalsIgnoreCase(periodType)) {
            return this.term2Grade;
        }
        return this.annualGrade;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public StudentReportCard getReportCard() {
        return reportCard;
    }

    public void setReportCard(StudentReportCard reportCard) {
        this.reportCard = reportCard;
    }

    public Subject getSubject() {
        return subject;
    }

    public void setSubject(Subject subject) {
        this.subject = subject;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    public Integer getJournalOrder() {
        return journalOrder != null ? journalOrder : 100;
    }

    public void setJournalOrder(Integer journalOrder) {
        this.journalOrder = (journalOrder != null) ? journalOrder : 100;
    }

    public String getTerm1Grade() {
        return term1Grade;
    }

    public void setTerm1Grade(String term1Grade) {
        this.term1Grade = term1Grade;
    }

    public String getTerm2Grade() {
        return term2Grade;
    }

    public void setTerm2Grade(String term2Grade) {
        this.term2Grade = term2Grade;
    }

    public String getAnnualGrade() {
        return annualGrade;
    }

    public void setAnnualGrade(String annualGrade) {
        this.annualGrade = annualGrade;
    }

    public String getAdjustedGrade() {
        return adjustedGrade;
    }

    public void setAdjustedGrade(String adjustedGrade) {
        this.adjustedGrade = adjustedGrade;
    }

    public String getFinalGrade() {
        return finalGrade;
    }

    public void setFinalGrade(String finalGrade) {
        this.finalGrade = finalGrade;
    }
}