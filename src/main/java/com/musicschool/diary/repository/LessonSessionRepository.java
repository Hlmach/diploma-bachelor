package com.musicschool.diary.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.LessonSession;

public interface LessonSessionRepository extends JpaRepository<LessonSession, Integer> {

    boolean existsByEnrollmentId(Integer enrollmentId);

    boolean existsByEnrollmentIdAndStatus(Integer enrollmentId, String status);

    boolean existsByEnrollmentSchoolIdAndLessonType(Integer schoolId, String lessonType);

    long countByEnrollmentIdAndStatus(Integer enrollmentId, String status);

    List<LessonSession> findByEnrollmentIdOrderByLessonDateDesc(Integer enrollmentId);

    List<LessonSession> findByEnrollmentIdAndStatusOrderByLessonDateAsc(Integer enrollmentId, String status);

    Optional<LessonSession> findFirstByEnrollmentIdAndStatusOrderByLessonDateAsc(Integer enrollmentId, String status);

    @Query("SELECT DISTINCT s.lessonType FROM LessonSession s " +
           "WHERE s.enrollment.id = :enrollmentId AND s.lessonType IS NOT NULL")
    List<String> findDistinctLessonTypesByEnrollmentId(@Param("enrollmentId") Integer enrollmentId);

    @Transactional
    void deleteByEnrollmentIdAndStatus(Integer enrollmentId, String status);

    @Query("SELECT DISTINCT s FROM LessonSession s " +
           "LEFT JOIN FETCH s.records r " +
           "LEFT JOIN FETCH r.student " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.id = :id")
    Optional<LessonSession> findByIdWithRecords(@Param("id") Integer id);

    @Query("SELECT DISTINCT s FROM LessonSession s " +
           "LEFT JOIN FETCH s.records " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId " +
           "ORDER BY s.lessonDate ASC")
    List<LessonSession> findByEnrollmentIdWithRecordsAsc(@Param("enrollmentId") Integer enrollmentId);

    @Query("SELECT DISTINCT s FROM LessonSession s " +
           "LEFT JOIN FETCH s.records " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND s.status = :status " +
           "ORDER BY s.lessonDate ASC")
    List<LessonSession> findByEnrollmentIdAndStatusWithRecordsAsc(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("status") String status
    );

    @Query("SELECT DISTINCT s FROM LessonSession s " +
           "LEFT JOIN FETCH s.records r " +
           "LEFT JOIN FETCH r.student " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonSession> findSessionsWithFilters(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Query("SELECT DISTINCT s FROM LessonSession s " +
           "LEFT JOIN FETCH s.records r " +
           "LEFT JOIN FETCH r.student " +
           "LEFT JOIN FETCH s.conductedByTeacher " +
           "WHERE s.enrollment.id = :enrollmentId AND " +
           "(:status IS NULL OR :status = '' OR s.status = :status) AND " +
           "(:type IS NULL OR :type = '' OR s.lessonType = :type) AND " +
           "(CAST(:from AS timestamp) IS NULL OR s.lessonDate >= :from) AND " +
           "(CAST(:to AS timestamp) IS NULL OR s.lessonDate <= :to)")
    List<LessonSession> findSessionsWithFiltersAndStatus(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("status") String status,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );
}