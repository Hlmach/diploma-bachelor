package com.musicschool.diary.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "study_groups")
public class StudyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id")
    private School school;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_group_id")
    private StudyGroup parentGroup;

    @OneToMany(mappedBy = "parentGroup", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StudyGroup> subgroups = new ArrayList<>();

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "group_type", nullable = false, length = 50)
    private String groupType = "CLASS";

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear = "2026-2027";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "curator_id")
    private User curator;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "studyGroup", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StudyGroupStudent> groupStudents = new ArrayList<>();

    public StudyGroup() {
    }

    @Column(name = "grade_level")
    private Integer gradeLevel;

    public boolean isFirstGrade() {
        if (this.gradeLevel != null) {
            return this.gradeLevel == 1;
        }
        StudyGroup target = (this.parentGroup != null) ? this.parentGroup : this;
        if (target.getName() == null) {
            return false;
        }
        return target.getName().trim().matches("^1(\\s|-|клас).*");
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.isActive == null) {
            this.isActive = true;
        }
        if (this.groupType == null || this.groupType.isBlank()) {
            this.groupType = "CLASS";
        }
    }

    public boolean isSubgroup() {
        return this.parentGroup != null || "SUBGROUP".equalsIgnoreCase(this.groupType);
    }

    public boolean isMainClass() {
        return this.parentGroup == null && "CLASS".equalsIgnoreCase(this.groupType);
    }

    public Set<User> getStudents() {
        if (groupStudents == null) {
            return new LinkedHashSet<>();
        }
        return groupStudents.stream()
                .map(StudyGroupStudent::getStudent)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public void setStudents(Set<User> students) {
        Map<Integer, StudyMode> existingModes = new HashMap<>();
        if (this.groupStudents != null) {
            for (StudyGroupStudent sgs : this.groupStudents) {
                if (sgs.getStudent() != null && sgs.getStudent().getId() != null) {
                    existingModes.put(sgs.getStudent().getId(), sgs.getStudyMode());
                }
            }
            this.groupStudents.clear();
        } else {
            this.groupStudents = new ArrayList<>();
        }

        if (students == null) {
            return;
        }

        List<User> sorted = new ArrayList<>(students);
        sorted.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));

        int idx = 1;
        for (User student : sorted) {
            if (student == null) {
                continue;
            }
            StudyMode mode = (student.getId() != null)
                    ? existingModes.getOrDefault(student.getId(), StudyMode.ONSITE)
                    : StudyMode.ONSITE;
            this.groupStudents.add(new StudyGroupStudent(this, student, mode, idx++));
        }
    }

    public List<User> getOnsiteStudents() {
        if (groupStudents == null) {
            return List.of();
        }
        return groupStudents.stream()
                .filter(StudyGroupStudent::isOnsite)
                .map(StudyGroupStudent::getStudent)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public List<User> getIndividualStudents() {
        if (groupStudents == null) {
            return List.of();
        }
        return groupStudents.stream()
                .filter(StudyGroupStudent::isIndividual)
                .map(StudyGroupStudent::getStudent)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public StudyMode getStudentStudyMode(Integer studentId) {
        if (studentId == null || groupStudents == null) {
            return StudyMode.ONSITE;
        }
        return groupStudents.stream()
                .filter(sgs -> sgs.getStudent() != null && studentId.equals(sgs.getStudent().getId()))
                .map(StudyGroupStudent::getStudyMode)
                .findFirst()
                .orElse(StudyMode.ONSITE);
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id")
    private SchoolShift shift;

    public SchoolShift getEffectiveShift() {
        if (this.shift != null) {
            return this.shift;
        }
        if (this.parentGroup != null) {
            return this.parentGroup.getEffectiveShift();
        }
        return null;
    }

    public SchoolShift getShift() {
        return shift;
    }

    public void setShift(SchoolShift shift) {
        this.shift = shift;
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

    public StudyGroup getParentGroup() {
        return parentGroup;
    }

    public void setParentGroup(StudyGroup parentGroup) {
        this.parentGroup = parentGroup;
    }

    public List<StudyGroup> getSubgroups() {
        return subgroups;
    }

    public void setSubgroups(List<StudyGroup> subgroups) {
        this.subgroups = subgroups;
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

    public User getCurator() {
        return curator;
    }

    public void setCurator(User curator) {
        this.curator = curator;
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

    public List<StudyGroupStudent> getGroupStudents() {
        return groupStudents;
    }

    public void setGroupStudents(List<StudyGroupStudent> groupStudents) {
        this.groupStudents = groupStudents;
    }

    public Integer getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(Integer gradeLevel) {
        this.gradeLevel = gradeLevel;
    }
}