package com.musicschool.diary.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.LessonRecord;

public interface LessonRecordRepository extends JpaRepository<LessonRecord, Integer> {

    List<LessonRecord> findBySessionId(Integer sessionId);

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.student st " +
           "WHERE r.session.id = :sessionId " +
           "ORDER BY st.fullName ASC")
    List<LessonRecord> findBySessionIdWithStudentOrderByFullNameAsc(@Param("sessionId") Integer sessionId);

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId " +
           "ORDER BY s.lessonDate DESC")
    List<LessonRecord> findByEnrollmentIdOrderByLessonDateDesc(@Param("enrollmentId") Integer enrollmentId);

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND s.status = :status " +
           "ORDER BY s.lessonDate DESC")
    List<LessonRecord> findByEnrollmentIdAndStatusOrderByLessonDateDesc(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("status") String status
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND r.student.id = :studentId AND " +
           "(s.status IS NULL OR s.status <> 'PLANNED') " +
           "ORDER BY s.lessonDate ASC")
    List<LessonRecord> findByEnrollmentIdAndStudentIdOrderByLessonDateAsc(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("studentId") Integer studentId
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND r.student.id = :studentId AND s.status = :status " +
           "ORDER BY s.lessonDate ASC")
    List<LessonRecord> findByEnrollmentIdAndStudentIdAndStatusOrderByLessonDateAsc(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("studentId") Integer studentId,
            @Param("status") String status
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "JOIN FETCH s.enrollment e " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE e.id = :enrollmentId AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonRecord> findWithFilters(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "JOIN FETCH s.enrollment e " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE e.id = :enrollmentId AND " +
           "(:status IS NULL OR :status = '' OR s.status = :status) AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonRecord> findWithFiltersAndStatus(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("status") String status,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "JOIN FETCH s.enrollment e " +
           "JOIN FETCH e.subject subj " +
           "JOIN FETCH e.teacher t " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "LEFT JOIN FETCH e.studyGroup g " +
           "WHERE r.student.id = :studentId AND " +
           "(s.status IS NULL OR s.status <> 'PLANNED') AND " +
           "(:enrollmentId IS NULL OR e.id = :enrollmentId) AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonRecord> findStudentRecordsWithFilters(
            @Param("studentId") Integer studentId,
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "JOIN FETCH s.enrollment e " +
           "JOIN FETCH e.subject subj " +
           "JOIN FETCH e.teacher t " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "LEFT JOIN FETCH e.studyGroup g " +
           "WHERE r.student.id = :studentId AND " +
           "(:status IS NULL OR :status = '' OR s.status = :status) AND " +
           "(:enrollmentId IS NULL OR e.id = :enrollmentId) AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonRecord> findStudentRecordsWithFiltersAndStatus(
            @Param("studentId") Integer studentId,
            @Param("status") String status,
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Modifying
    @Transactional
    @Query("DELETE FROM LessonRecord r WHERE r.student.id = :studentId")
    void deleteByStudentId(@Param("studentId") Integer studentId);

    @Modifying
    @Transactional
    @Query("DELETE FROM LessonRecord r WHERE r.session.id = :sessionId")
    void deleteBySessionId(@Param("sessionId") Integer sessionId);
}