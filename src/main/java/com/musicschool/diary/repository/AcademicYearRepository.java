package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.AcademicYear;

public interface AcademicYearRepository extends JpaRepository<AcademicYear, Integer> {

    List<AcademicYear> findBySchoolIdOrderByStartDateDesc(Integer schoolId);

    Optional<AcademicYear> findByIdAndSchoolId(Integer id, Integer schoolId);

    Optional<AcademicYear> findFirstBySchoolIdAndIsActiveTrue(Integer schoolId);

    @Query("""
        SELECT DISTINCT y FROM AcademicYear y
        LEFT JOIN FETCH y.terms
        WHERE y.school.id = :schoolId AND y.isActive = true
    """)
    Optional<AcademicYear> findActiveWithTerms(@Param("schoolId") Integer schoolId);
}