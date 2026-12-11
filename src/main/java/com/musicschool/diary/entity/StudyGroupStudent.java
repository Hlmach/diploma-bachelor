package com.musicschool.diary.entity;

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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "study_group_students",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_study_group_students_group_student",
            columnNames = {"group_id", "student_id"}
        )
    }
)
public class StudyGroupStudent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudyGroup studyGroup;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Enumerated(EnumType.STRING)
    @Column(name = "study_mode", nullable = false, length = 20)
    private StudyMode studyMode = StudyMode.ONSITE;

    @Column(name = "journal_index")
    private Integer journalIndex;

    public StudyGroupStudent() {
    }

    public StudyGroupStudent(StudyGroup studyGroup, User student, StudyMode studyMode, Integer journalIndex) {
        this.studyGroup = studyGroup;
        this.student = student;
        this.studyMode = (studyMode != null) ? studyMode : StudyMode.ONSITE;
        this.journalIndex = journalIndex;
    }

    public boolean isOnsite() {
        return studyMode == null || studyMode == StudyMode.ONSITE;
    }

    public boolean isIndividual() {
        return studyMode == StudyMode.INDIVIDUAL;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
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

    public StudyMode getStudyMode() {
        return studyMode != null ? studyMode : StudyMode.ONSITE;
    }

    public void setStudyMode(StudyMode studyMode) {
        this.studyMode = (studyMode != null) ? studyMode : StudyMode.ONSITE;
    }

    public Integer getJournalIndex() {
        return journalIndex;
    }

    public void setJournalIndex(Integer journalIndex) {
        this.journalIndex = journalIndex;
    }
}