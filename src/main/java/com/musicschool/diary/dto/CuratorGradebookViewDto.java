package com.musicschool.diary.dto;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.User;

public class CuratorGradebookViewDto {

    private final List<Enrollment> wholeClassEnrollments;
    private final List<Enrollment> subgroupEnrollments;
    private final List<Enrollment> individualEnrollments;
    private final List<Enrollment> allEnrollments;
    private final Map<Integer, String> subgroupShortLabelMap;

    private final Enrollment selectedEnrollment;
    private final Enrollment previousEnrollment;
    private final Enrollment nextEnrollment;
    private final boolean ownSubject;

    private final AcademicYear activeYear;
    private final List<AcademicTerm> terms;
    private final AcademicTerm selectedTerm;

    private final Map<String, EffectiveLessonTypeDto> lessonTypeByCode;
    private final List<User> rosterStudents;
    private final List<LessonSession> journalSessions;
    private final Map<String, String> cellDisplayMap;
    private final Map<Integer, String> studentWeightedAvgMap;
    private final Map<Integer, Integer> studentAttendancePctMap;

    private final long conductedSessionsCount;
    private final long plannedSessionsCount;
    private final boolean elementaryNus;
    private final int individualStudentsCount;

    public CuratorGradebookViewDto(
            List<Enrollment> wholeClassEnrollments,
            List<Enrollment> subgroupEnrollments,
            List<Enrollment> individualEnrollments,
            List<Enrollment> allEnrollments,
            Map<Integer, String> subgroupShortLabelMap,
            Enrollment selectedEnrollment,
            Enrollment previousEnrollment,
            Enrollment nextEnrollment,
            boolean ownSubject,
            AcademicYear activeYear,
            List<AcademicTerm> terms,
            AcademicTerm selectedTerm,
            Map<String, EffectiveLessonTypeDto> lessonTypeByCode,
            List<User> rosterStudents,
            List<LessonSession> journalSessions,
            Map<String, String> cellDisplayMap,
            Map<Integer, String> studentWeightedAvgMap,
            Map<Integer, Integer> studentAttendancePctMap,
            long conductedSessionsCount,
            long plannedSessionsCount,
            boolean elementaryNus,
            int individualStudentsCount) {
        this.wholeClassEnrollments = wholeClassEnrollments != null ? wholeClassEnrollments : Collections.emptyList();
        this.subgroupEnrollments = subgroupEnrollments != null ? subgroupEnrollments : Collections.emptyList();
        this.individualEnrollments = individualEnrollments != null ? individualEnrollments : Collections.emptyList();
        this.allEnrollments = allEnrollments != null ? allEnrollments : Collections.emptyList();
        this.subgroupShortLabelMap = subgroupShortLabelMap != null ? subgroupShortLabelMap : Collections.emptyMap();
        this.selectedEnrollment = selectedEnrollment;
        this.previousEnrollment = previousEnrollment;
        this.nextEnrollment = nextEnrollment;
        this.ownSubject = ownSubject;
        this.activeYear = activeYear;
        this.terms = terms != null ? terms : Collections.emptyList();
        this.selectedTerm = selectedTerm;
        this.lessonTypeByCode = lessonTypeByCode != null ? lessonTypeByCode : Collections.emptyMap();
        this.rosterStudents = rosterStudents != null ? rosterStudents : Collections.emptyList();
        this.journalSessions = journalSessions != null ? journalSessions : Collections.emptyList();
        this.cellDisplayMap = cellDisplayMap != null ? cellDisplayMap : Collections.emptyMap();
        this.studentWeightedAvgMap = studentWeightedAvgMap != null ? studentWeightedAvgMap : Collections.emptyMap();
        this.studentAttendancePctMap = studentAttendancePctMap != null ? studentAttendancePctMap : Collections.emptyMap();
        this.conductedSessionsCount = conductedSessionsCount;
        this.plannedSessionsCount = plannedSessionsCount;
        this.elementaryNus = elementaryNus;
        this.individualStudentsCount = individualStudentsCount;
    }

    public List<Enrollment> getWholeClassEnrollments() {
        return wholeClassEnrollments;
    }

    public List<Enrollment> getSubgroupEnrollments() {
        return subgroupEnrollments;
    }

    public List<Enrollment> getIndividualEnrollments() {
        return individualEnrollments;
    }

    public List<Enrollment> getAllEnrollments() {
        return allEnrollments;
    }

    public Map<Integer, String> getSubgroupShortLabelMap() {
        return subgroupShortLabelMap;
    }

    public String getSubgroupShortLabel(Integer enrollmentId) {
        if (enrollmentId == null) {
            return "";
        }
        return subgroupShortLabelMap.getOrDefault(enrollmentId, "");
    }

    public boolean hasAnyEnrollments() {
        return !allEnrollments.isEmpty();
    }

    public Enrollment getSelectedEnrollment() {
        return selectedEnrollment;
    }

    public Integer getSelectedEnrollmentId() {
        return selectedEnrollment != null ? selectedEnrollment.getId() : null;
    }

    public Enrollment getPreviousEnrollment() {
        return previousEnrollment;
    }

    public Enrollment getNextEnrollment() {
        return nextEnrollment;
    }

    public boolean isOwnSubject() {
        return ownSubject;
    }

    public AcademicYear getActiveYear() {
        return activeYear;
    }

    public List<AcademicTerm> getTerms() {
        return terms;
    }

    public AcademicTerm getSelectedTerm() {
        return selectedTerm;
    }

    public Integer getSelectedTermId() {
        return selectedTerm != null ? selectedTerm.getId() : null;
    }

    public Map<String, EffectiveLessonTypeDto> getLessonTypeByCode() {
        return lessonTypeByCode;
    }

    public List<User> getRosterStudents() {
        return rosterStudents;
    }

    public List<LessonSession> getJournalSessions() {
        return journalSessions;
    }

    public Map<String, String> getCellDisplayMap() {
        return cellDisplayMap;
    }

    public Map<Integer, String> getStudentWeightedAvgMap() {
        return studentWeightedAvgMap;
    }

    public Map<Integer, Integer> getStudentAttendancePctMap() {
        return studentAttendancePctMap;
    }

    public long getConductedSessionsCount() {
        return conductedSessionsCount;
    }

    public long getPlannedSessionsCount() {
        return plannedSessionsCount;
    }

    public boolean isElementaryNus() {
        return elementaryNus;
    }

    public int getIndividualStudentsCount() {
        return individualStudentsCount;
    }
}