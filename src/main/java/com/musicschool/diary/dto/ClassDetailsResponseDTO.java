package com.musicschool.diary.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ClassDetailsResponseDTO {

    private Integer id;
    private String name;
    private String groupType;
    private String academicYear;
    private Integer curatorId;
    private List<ClassSubjectItemDTO> subjects = new ArrayList<>();
    private List<ClassStudentItemDTO> students = new ArrayList<>();
    private Map<Integer, List<SubgroupSplitRequestDTO.SubgroupItemDTO>> subgroupsBySubject = new LinkedHashMap<>();

    public ClassDetailsResponseDTO() {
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
        this.subjects = subjects;
    }

    public List<ClassStudentItemDTO> getStudents() {
        return students;
    }

    public void setStudents(List<ClassStudentItemDTO> students) {
        this.students = students;
    }

    public Map<Integer, List<SubgroupSplitRequestDTO.SubgroupItemDTO>> getSubgroupsBySubject() {
        return subgroupsBySubject;
    }

    public void setSubgroupsBySubject(Map<Integer, List<SubgroupSplitRequestDTO.SubgroupItemDTO>> subgroupsBySubject) {
        this.subgroupsBySubject = subgroupsBySubject;
    }

    private Integer shiftId;
    private String shiftName;

    public Integer getShiftId() {
        return shiftId;
    }

    public void setShiftId(Integer shiftId) {
        this.shiftId = shiftId;
    }

    public String getShiftName() {
        return shiftName;
    }

    public void setShiftName(String shiftName) {
        this.shiftName = shiftName;
    }
}