package com.musicschool.diary.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.LessonRecord;

public interface LessonRecordRepository extends JpaRepository<LessonRecord, Integer> {

    List<LessonRecord> findBySessionId(Integer sessionId);

    @Query("SELECT r FROM LessonRecord r JOIN FETCH r.session s WHERE s.enrollment.id = :enrollmentId ORDER BY s.lessonDate DESC")
    List<LessonRecord> findByEnrollmentIdOrderByLessonDateDesc(@Param("enrollmentId") Integer enrollmentId);

    @Query("SELECT r FROM LessonRecord r JOIN FETCH r.session s WHERE s.enrollment.id = :enrollmentId AND r.student.id = :studentId ORDER BY s.lessonDate ASC")
    List<LessonRecord> findByEnrollmentIdAndStudentIdOrderByLessonDateAsc(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("studentId") Integer studentId
    );

    @Query("SELECT r FROM LessonRecord r " +
           "JOIN FETCH r.session s " +
           "JOIN FETCH s.enrollment e " +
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
           "JOIN FETCH e.subject subj " +
           "JOIN FETCH e.teacher t " +
           "LEFT JOIN FETCH e.studyGroup g " +
           "WHERE r.student.id = :studentId AND " +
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

    @Modifying
    @Query("DELETE FROM LessonRecord r WHERE r.student.id = :studentId")
    void deleteByStudentId(@Param("studentId") Integer studentId);
}