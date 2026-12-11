package com.musicschool.diary.dto;

import java.util.ArrayList;
import java.util.List;

public class SubgroupSplitRequestDTO {

    private Integer parentGroupId;
    private Integer subjectId;
    private Integer journalOrder;
    private List<SubgroupItemDTO> subgroups = new ArrayList<>();

    public SubgroupSplitRequestDTO() {
    }

    public Integer getParentGroupId() {
        return parentGroupId;
    }

    public void setParentGroupId(Integer parentGroupId) {
        this.parentGroupId = parentGroupId;
    }

    public Integer getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Integer subjectId) {
        this.subjectId = subjectId;
    }

    public Integer getJournalOrder() {
        return journalOrder;
    }

    public void setJournalOrder(Integer journalOrder) {
        this.journalOrder = journalOrder;
    }

    public List<SubgroupItemDTO> getSubgroups() {
        return subgroups;
    }

    public void setSubgroups(List<SubgroupItemDTO> subgroups) {
        this.subgroups = subgroups != null ? subgroups : new ArrayList<>();
    }

    public static class SubgroupItemDTO {
        private Integer subgroupId;
        private String name;
        private Integer teacherId;
        private List<Integer> studentIds = new ArrayList<>();

        public SubgroupItemDTO() {
        }

        public Integer getSubgroupId() {
            return subgroupId;
        }

        public void setSubgroupId(Integer subgroupId) {
            this.subgroupId = subgroupId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getTeacherId() {
            return teacherId;
        }

        public void setTeacherId(Integer teacherId) {
            this.teacherId = teacherId;
        }

        public List<Integer> getStudentIds() {
            return studentIds;
        }

        public void setStudentIds(List<Integer> studentIds) {
            this.studentIds = studentIds != null ? studentIds : new ArrayList<>();
        }
    }
}