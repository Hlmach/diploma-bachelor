package com.musicschool.diary.dto;

import java.util.ArrayList;
import java.util.List;

public class ClassSaveRequestDTO {

    private Integer groupId;
    private String name;
    private String groupType;
    private String academicYear;
    private Integer curatorId;
    private List<ClassSubjectItemDTO> subjects = new ArrayList<>();
    private List<ClassStudentItemDTO> students = new ArrayList<>();

    public ClassSaveRequestDTO() {
    }

    public Integer getGroupId() {
        return groupId;
    }

    public void setGroupId(Integer groupId) {
        this.groupId = groupId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getGroupType() {
        return groupType;
    }

    public void setGroupType(String groupType) {
        this.groupType = groupType;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public Integer getCuratorId() {
        return curatorId;
    }

    public void setCuratorId(Integer curatorId) {
        this.curatorId = curatorId;
    }

    public List<ClassSubjectItemDTO> getSubjects() {
        return subjects;
    }

    public void setSubjects(List<ClassSubjectItemDTO> subjects) {
        this.subjects = subjects != null ? subjects : new ArrayList<>();
    }

    public List<ClassStudentItemDTO> getStudents() {
        return students;
    }

    public void setStudents(List<ClassStudentItemDTO> students) {
        this.students = students != null ? students : new ArrayList<>();
    }

    private Integer shiftId;

    public Integer getShiftId() {
        return shiftId;
    }

    public void setShiftId(Integer shiftId) {
        this.shiftId = shiftId;
    }
}