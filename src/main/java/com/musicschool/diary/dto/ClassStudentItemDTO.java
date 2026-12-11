package com.musicschool.diary.dto;

public class ClassStudentItemDTO {

    private Integer studentId;
    private String fullName;
    private String studyMode;
    private Integer journalIndex;

    public ClassStudentItemDTO() {
    }

    public Integer getStudentId() {
        return studentId;
    }

    public void setStudentId(Integer studentId) {
        this.studentId = studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getStudyMode() {
        return studyMode;
    }

    public void setStudyMode(String studyMode) {
        this.studyMode = studyMode;
    }

    public Integer getJournalIndex() {
        return journalIndex;
    }

    public void setJournalIndex(Integer journalIndex) {
        this.journalIndex = journalIndex;
    }
}