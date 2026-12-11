package com.musicschool.diary.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.LessonSession;

public interface LessonSessionRepository extends JpaRepository<LessonSession, Integer> {

    boolean existsByEnrollmentId(Integer enrollmentId);

    List<LessonSession> findByEnrollmentIdOrderByLessonDateDesc(Integer enrollmentId);

    @Query("SELECT DISTINCT s FROM LessonSession s LEFT JOIN FETCH s.records r LEFT JOIN FETCH r.student WHERE s.id = :id")
    Optional<LessonSession> findByIdWithRecords(@Param("id") Integer id);

    @Query("SELECT DISTINCT s FROM LessonSession s LEFT JOIN FETCH s.records WHERE s.enrollment.id = :enrollmentId ORDER BY s.lessonDate ASC")
    List<LessonSession> findByEnrollmentIdWithRecordsAsc(@Param("enrollmentId") Integer enrollmentId);

    @Query("SELECT DISTINCT s FROM LessonSession s LEFT JOIN FETCH s.records r LEFT JOIN FETCH r.student WHERE " +
           "s.enrollment.id = :enrollmentId AND " +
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
}