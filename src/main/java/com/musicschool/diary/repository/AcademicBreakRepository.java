package com.musicschool.diary.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.AcademicBreak;

public interface AcademicBreakRepository extends JpaRepository<AcademicBreak, Integer> {

    List<AcademicBreak> findByAcademicYearIdOrderByStartDateAsc(Integer academicYearId);

    Optional<AcademicBreak> findByIdAndAcademicYearSchoolId(Integer id, Integer schoolId);

    @Query("""
        SELECT b FROM AcademicBreak b
        WHERE b.academicYear.id = :yearId
          AND b.startDate <= :endDate
          AND b.endDate >= :startDate
        ORDER BY b.startDate ASC
    """)
    List<AcademicBreak> findOverlappingBreaks(
            @Param("yearId") Integer yearId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);
}