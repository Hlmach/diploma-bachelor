package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.StudyGroup;

public interface StudyGroupRepository extends JpaRepository<StudyGroup, Integer> {

    List<StudyGroup> findAllByOrderByAcademicYearDescNameAsc();

    List<StudyGroup> findByIsActiveTrueOrderByNameAsc();

    List<StudyGroup> findBySchoolIdOrderByAcademicYearDescNameAsc(Integer schoolId);

    List<StudyGroup> findBySchoolIdAndIsActiveTrueOrderByNameAsc(Integer schoolId);

    Optional<StudyGroup> findByIdAndSchoolId(Integer id, Integer schoolId);
    
    List<StudyGroup> findByParentGroupIdOrderByNameAsc(Integer parentGroupId);

    List<StudyGroup> findBySchoolIdAndParentGroupIsNullOrderByNameAsc(Integer schoolId);

    long countBySchoolId(Integer schoolId);

    long countByShiftId(Integer shiftId);

    List<StudyGroup> findByCuratorIdAndIsActiveTrue(Integer curatorId);

    @Query("SELECT DISTINCT g FROM StudyGroup g LEFT JOIN FETCH g.groupStudents gs LEFT JOIN FETCH gs.student WHERE g.id = :id")
    Optional<StudyGroup> findByIdWithStudents(@Param("id") Integer id);

    @Query("SELECT DISTINCT g FROM StudyGroup g LEFT JOIN FETCH g.groupStudents gs LEFT JOIN FETCH gs.student WHERE g.id = :id AND g.school.id = :schoolId")
    Optional<StudyGroup> findByIdAndSchoolIdWithStudents(@Param("id") Integer id, @Param("schoolId") Integer schoolId);

    @Query("SELECT DISTINCT g FROM StudyGroup g JOIN g.groupStudents gs WHERE gs.student.id = :studentId AND g.isActive = true")
    List<StudyGroup> findActiveGroupsByStudentId(@Param("studentId") Integer studentId);
}