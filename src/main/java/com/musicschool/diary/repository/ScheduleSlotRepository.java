package com.musicschool.diary.repository;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.ScheduleSlot;

public interface ScheduleSlotRepository extends JpaRepository<ScheduleSlot, Integer> {

    List<ScheduleSlot> findBySchoolIdAndIsActiveTrueOrderByDayOfWeekAscStartTimeAsc(Integer schoolId);

    List<ScheduleSlot> findByEnrollmentIdAndIsActiveTrueOrderByDayOfWeekAscStartTimeAsc(Integer enrollmentId);

    List<ScheduleSlot> findByEnrollmentIdAndDayOfWeekAndIsActiveTrue(Integer enrollmentId, DayOfWeek dayOfWeek);

    Optional<ScheduleSlot> findByIdAndSchoolId(Integer id, Integer schoolId);

    @Query("""
            SELECT s FROM ScheduleSlot s
            JOIN FETCH s.school
            JOIN FETCH s.enrollment e
            JOIN FETCH e.subject
            LEFT JOIN FETCH e.teacher
            LEFT JOIN FETCH e.student
            LEFT JOIN FETCH e.studyGroup
            WHERE s.school.id = :schoolId
              AND s.isActive = true
            ORDER BY s.dayOfWeek ASC, s.startTime ASC, s.lessonNumber ASC
            """)
    List<ScheduleSlot> findAllActiveBySchoolIdWithDetails(@Param("schoolId") Integer schoolId);

    @Query("""
            SELECT s FROM ScheduleSlot s
            JOIN FETCH s.school
            JOIN FETCH s.enrollment e
            JOIN FETCH e.subject
            LEFT JOIN FETCH e.teacher
            LEFT JOIN FETCH e.student
            LEFT JOIN FETCH e.studyGroup
            WHERE s.school.id = :schoolId
              AND s.isActive = true
              AND s.dayOfWeek = :dayOfWeek
              AND (:excludeId IS NULL OR s.id <> :excludeId)
            """)
    List<ScheduleSlot> findActiveSlotsOnDay(
            @Param("schoolId") Integer schoolId,
            @Param("dayOfWeek") DayOfWeek dayOfWeek,
            @Param("excludeId") Integer excludeId
    );

    @Query("""
            SELECT s FROM ScheduleSlot s
            JOIN FETCH s.school
            JOIN FETCH s.enrollment e
            JOIN FETCH e.subject
            LEFT JOIN FETCH e.teacher
            LEFT JOIN FETCH e.student
            LEFT JOIN FETCH e.studyGroup
            WHERE e.id IN :enrollmentIds
              AND s.isActive = true
            ORDER BY s.dayOfWeek ASC, s.startTime ASC, s.lessonNumber ASC
            """)
    List<ScheduleSlot> findActiveByEnrollmentIdsWithDetails(@Param("enrollmentIds") List<Integer> enrollmentIds);

    @Modifying
    @Query("""
            UPDATE ScheduleSlot s
            SET s.validFrom = :validFrom,
                s.validTo = :validTo
            WHERE s.school.id = :schoolId
              AND s.isActive = true
            """)
    int updateValidDatesForActiveSlots(
            @Param("schoolId") Integer schoolId,
            @Param("validFrom") LocalDate validFrom,
            @Param("validTo") LocalDate validTo
    );
}