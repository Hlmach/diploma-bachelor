package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.Enrollment;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {

    List<Enrollment> findBySchoolId(Integer schoolId);

    Optional<Enrollment> findByIdAndSchoolId(Integer id, Integer schoolId);

    long countBySchoolId(Integer schoolId);

    List<Enrollment> findByTeacherId(Integer teacherId);

    List<Enrollment> findByStudentId(Integer studentId);

    List<Enrollment> findByStudyGroupId(Integer groupId);

    boolean existsByTeacherIdAndSubjectIdAndStudentId(Integer teacherId, Integer subjectId, Integer studentId);

    boolean existsByTeacherIdAndSubjectIdAndStudyGroupId(Integer teacherId, Integer subjectId, Integer groupId);

    List<Enrollment> findByStudyGroupIdOrderByJournalOrderAscIdAsc(Integer groupId);

    List<Enrollment> findByStudentIdOrderByJournalOrderAscIdAsc(Integer studentId);

    Optional<Enrollment> findByStudyGroupIdAndSubjectId(Integer groupId, Integer subjectId);

    Optional<Enrollment> findByStudentIdAndSubjectId(Integer studentId, Integer subjectId);

    @Query("SELECT DISTINCT e FROM Enrollment e " +
           "LEFT JOIN e.studyGroup g " +
           "LEFT JOIN g.groupStudents gs " +
           "WHERE e.student.id = :studentId OR (gs.id = :studentId AND g.isActive = true)")
    List<Enrollment> findAllForStudent(@Param("studentId") Integer studentId);

    @Query("""
            SELECT DISTINCT e FROM Enrollment e
            JOIN FETCH e.subject
            LEFT JOIN FETCH e.teacher
            JOIN FETCH e.studyGroup g
            WHERE g.id IN :groupIds
            ORDER BY e.journalOrder ASC, e.id ASC
            """)
    List<Enrollment> findByStudyGroupIdsWithDetails(@Param("groupIds") List<Integer> groupIds);

    @Query("""
            SELECT DISTINCT e FROM Enrollment e
            JOIN FETCH e.subject
            LEFT JOIN FETCH e.teacher
            JOIN FETCH e.student st
            WHERE st.id IN :studentIds
            ORDER BY st.fullName ASC, e.journalOrder ASC, e.id ASC
            """)
    List<Enrollment> findByStudentIdsWithDetails(@Param("studentIds") List<Integer> studentIds);

    @Query("SELECT e FROM Enrollment e " +
           "LEFT JOIN e.student st " +
           "LEFT JOIN e.studyGroup sg " +
           "WHERE (:studentId IS NULL OR st.id = :studentId) AND " +
           "(:groupId IS NULL OR sg.id = :groupId) AND " +
           "(:teacherId IS NULL OR e.teacher.id = :teacherId) AND " +
           "(:subjectId IS NULL OR e.subject.id = :subjectId)")
    List<Enrollment> findWithFilters(
            @Param("studentId") Integer studentId,
            @Param("groupId") Integer groupId,
            @Param("teacherId") Integer teacherId,
            @Param("subjectId") Integer subjectId,
            Sort sort
    );

    @Query("SELECT e FROM Enrollment e " +
           "LEFT JOIN e.student st " +
           "LEFT JOIN e.studyGroup sg " +
           "WHERE e.school.id = :schoolId AND " +
           "(:studentId IS NULL OR st.id = :studentId) AND " +
           "(:groupId IS NULL OR sg.id = :groupId) AND " +
           "(:teacherId IS NULL OR e.teacher.id = :teacherId) AND " +
           "(:subjectId IS NULL OR e.subject.id = :subjectId)")
    List<Enrollment> findWithFiltersBySchool(
            @Param("schoolId") Integer schoolId,
            @Param("studentId") Integer studentId,
            @Param("groupId") Integer groupId,
            @Param("teacherId") Integer teacherId,
            @Param("subjectId") Integer subjectId,
            Sort sort
    );
}