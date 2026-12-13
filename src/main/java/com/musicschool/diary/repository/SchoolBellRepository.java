package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.SchoolBell;

public interface SchoolBellRepository extends JpaRepository<SchoolBell, Integer> {

    @Query("""
            SELECT b FROM SchoolBell b
            JOIN FETCH b.shift s
            WHERE b.school.id = :schoolId
            ORDER BY s.sortOrder ASC, s.id ASC, b.lessonNumber ASC
            """)
    List<SchoolBell> findBySchoolIdOrderByLessonNumberAsc(@Param("schoolId") Integer schoolId);

    List<SchoolBell> findByShiftIdOrderByLessonNumberAsc(Integer shiftId);

    Optional<SchoolBell> findByIdAndSchoolId(Integer id, Integer schoolId);

    Optional<SchoolBell> findByShiftIdAndLessonNumber(Integer shiftId, Integer lessonNumber);

    void deleteBySchoolId(Integer schoolId);

    void deleteByShiftId(Integer shiftId);
}