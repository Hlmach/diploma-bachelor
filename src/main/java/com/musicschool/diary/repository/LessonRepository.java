package com.musicschool.diary.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.Lesson;

public interface LessonRepository extends JpaRepository<Lesson, Integer> {
    
    List<Lesson> findByEnrollmentIdOrderByLessonDateDesc(Integer enrollmentId);
    List<Lesson> findByEnrollment_StudentIdOrderByLessonDateDesc(Integer studentId);
    List<Lesson> findByEnrollmentId(Integer enrollmentId, Sort sort);

    @Query("SELECT l FROM Lesson l WHERE l.enrollment.id = :enrollmentId " +
           "AND (:type IS NULL OR :type = '' OR l.lessonType = :type) " +
           "AND (cast(:from as timestamp) IS NULL OR l.lessonDate >= :from) " +
           "AND (cast(:to as timestamp) IS NULL OR l.lessonDate <= :to)")
    List<Lesson> findWithFilters(
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );

    @Query("SELECT l FROM Lesson l WHERE l.enrollment.student.id = :studentId " +
           "AND (cast(:enrollmentId as integer) IS NULL OR l.enrollment.id = :enrollmentId) " +
           "AND (:type IS NULL OR :type = '' OR l.lessonType = :type) " +
           "AND (cast(:from as timestamp) IS NULL OR l.lessonDate >= :from) " +
           "AND (cast(:to as timestamp) IS NULL OR l.lessonDate <= :to)")
    List<Lesson> findStudentLessonsWithFilters(
            @Param("studentId") Integer studentId,
            @Param("enrollmentId") Integer enrollmentId,
            @Param("type") String type,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Sort sort
    );
}