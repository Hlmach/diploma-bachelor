package com.musicschool.diary.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.TeacherSubstitution;

public interface TeacherSubstitutionRepository extends JpaRepository<TeacherSubstitution, Integer> {

    List<TeacherSubstitution> findBySchoolIdOrderByStartDateDescIdDesc(Integer schoolId);

    Optional<TeacherSubstitution> findByIdAndSchoolId(Integer id, Integer schoolId);

    @Query("SELECT ts FROM TeacherSubstitution ts " +
           "WHERE ts.substituteTeacher.id = :teacherId " +
           "AND ts.isActive = true " +
           "AND :targetDate BETWEEN ts.startDate AND ts.endDate " +
           "ORDER BY ts.startDate ASC")
    List<TeacherSubstitution> findActiveForSubstituteTeacher(@Param("teacherId") Integer teacherId,
                                                             @Param("targetDate") LocalDate targetDate);

    @Query("SELECT ts FROM TeacherSubstitution ts " +
           "WHERE ts.enrollment.id = :enrollmentId " +
           "AND ts.substituteTeacher.id = :teacherId " +
           "AND ts.isActive = true " +
           "AND :targetDate BETWEEN ts.startDate AND ts.endDate")
    List<TeacherSubstitution> findActiveForEnrollmentAndSubstitute(@Param("enrollmentId") Integer enrollmentId,
                                                                   @Param("teacherId") Integer teacherId,
                                                                   @Param("targetDate") LocalDate targetDate);

    @Query("SELECT ts FROM TeacherSubstitution ts " +
           "WHERE ts.enrollment.id = :enrollmentId " +
           "AND ts.isActive = true " +
           "AND ts.startDate <= :endDate " +
           "AND ts.endDate >= :startDate")
    List<TeacherSubstitution> findOverlappingForEnrollment(@Param("enrollmentId") Integer enrollmentId,
                                                           @Param("startDate") LocalDate startDate,
                                                           @Param("endDate") LocalDate endDate);

    @Query("SELECT ts FROM TeacherSubstitution ts " +
           "JOIN FETCH ts.enrollment e " +
           "JOIN FETCH ts.originalTeacher " +
           "JOIN FETCH ts.substituteTeacher " +
           "WHERE ts.substituteTeacher.id = :teacherId " +
           "AND ts.isActive = true " +
           "AND ts.startDate <= :endDate " +
           "AND ts.endDate >= :startDate " +
           "ORDER BY ts.startDate ASC")
    List<TeacherSubstitution> findActiveForSubstitutesInRange(@Param("teacherId") Integer teacherId,
                                                              @Param("startDate") LocalDate startDate,
                                                              @Param("endDate") LocalDate endDate);

    @Query("SELECT ts FROM TeacherSubstitution ts " +
           "JOIN FETCH ts.enrollment e " +
           "JOIN FETCH ts.originalTeacher " +
           "JOIN FETCH ts.substituteTeacher " +
           "WHERE e.id IN :enrollmentIds " +
           "AND ts.isActive = true " +
           "AND ts.startDate <= :endDate " +
           "AND ts.endDate >= :startDate " +
           "ORDER BY ts.startDate ASC")
    List<TeacherSubstitution> findActiveForEnrollmentsInRange(@Param("enrollmentIds") List<Integer> enrollmentIds,
                                                              @Param("startDate") LocalDate startDate,
                                                              @Param("endDate") LocalDate endDate);
}