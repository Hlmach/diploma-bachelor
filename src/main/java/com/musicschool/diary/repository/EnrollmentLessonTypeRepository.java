package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.EnrollmentLessonType;

public interface EnrollmentLessonTypeRepository extends JpaRepository<EnrollmentLessonType, Integer> {

    boolean existsByEnrollmentId(Integer enrollmentId);

    long countBySchoolLessonTypeId(Integer schoolLessonTypeId);

    Optional<EnrollmentLessonType> findByEnrollmentIdAndSchoolLessonTypeId(
            Integer enrollmentId,
            Integer schoolLessonTypeId);

    @Query("""
            SELECT elt FROM EnrollmentLessonType elt
            JOIN FETCH elt.schoolLessonType slt
            WHERE elt.enrollment.id = :enrollmentId
            ORDER BY elt.sortOrder ASC, slt.sortOrder ASC, elt.id ASC
            """)
    List<EnrollmentLessonType> findByEnrollmentIdWithSchoolType(@Param("enrollmentId") Integer enrollmentId);

    @Query("""
            SELECT elt FROM EnrollmentLessonType elt
            JOIN FETCH elt.schoolLessonType slt
            WHERE elt.enrollment.id = :enrollmentId
              AND elt.isActive = true
              AND slt.isActive = true
            ORDER BY elt.sortOrder ASC, slt.sortOrder ASC, elt.id ASC
            """)
    List<EnrollmentLessonType> findActiveByEnrollmentIdWithSchoolType(@Param("enrollmentId") Integer enrollmentId);

    void deleteByEnrollmentId(Integer enrollmentId);
}