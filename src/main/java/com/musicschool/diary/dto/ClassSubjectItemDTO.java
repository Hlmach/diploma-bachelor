package com.musicschool.diary.dto;

public class ClassSubjectItemDTO {

    private Integer subjectId;
    private String subjectName;
    private Integer journalOrder;
    private Integer teacherId;
    private String teacherName;
    private boolean hasSubgroups;

    public ClassSubjectItemDTO() {
    }

    public Integer getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Integer subjectId) {
        this.subjectId = subjectId;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public Integer getJournalOrder() {
        return journalOrder;
    }

    public void setJournalOrder(Integer journalOrder) {
        this.journalOrder = journalOrder;
    }

    public Integer getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Integer teacherId) {
        this.teacherId = teacherId;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    public boolean isHasSubgroups() {
        return hasSubgroups;
    }

    public void setHasSubgroups(boolean hasSubgroups) {
        this.hasSubgroups = hasSubgroups;
    }
}