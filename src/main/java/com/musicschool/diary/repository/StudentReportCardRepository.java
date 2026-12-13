package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.StudentReportCard;

public interface StudentReportCardRepository extends JpaRepository<StudentReportCard, Integer> {

    @Query("""
        SELECT DISTINCT rc FROM StudentReportCard rc
        LEFT JOIN FETCH rc.items
        JOIN FETCH rc.student st
        WHERE rc.studyGroup.id = :groupId
          AND rc.academicYear.id = :yearId
          AND rc.periodType = :periodType
        ORDER BY st.fullName ASC
    """)
    List<StudentReportCard> findByGroupYearAndPeriodWithDetails(
            @Param("groupId") Integer groupId,
            @Param("yearId") Integer yearId,
            @Param("periodType") String periodType
    );

    @Query("""
        SELECT DISTINCT rc FROM StudentReportCard rc
        LEFT JOIN FETCH rc.items
        JOIN FETCH rc.student st
        JOIN FETCH rc.studyGroup sg
        JOIN FETCH rc.academicYear ay
        WHERE rc.studyGroup.id = :groupId
          AND rc.student.id = :studentId
          AND rc.academicYear.id = :yearId
          AND rc.periodType = :periodType
    """)
    Optional<StudentReportCard> findOneWithDetails(
            @Param("groupId") Integer groupId,
            @Param("studentId") Integer studentId,
            @Param("yearId") Integer yearId,
            @Param("periodType") String periodType
    );

    @Query("""
        SELECT DISTINCT rc FROM StudentReportCard rc
        LEFT JOIN FETCH rc.items
        JOIN FETCH rc.studyGroup sg
        LEFT JOIN FETCH sg.curator
        JOIN FETCH rc.academicYear ay
        LEFT JOIN FETCH rc.school
        WHERE rc.student.id = :studentId
          AND rc.status = 'PUBLISHED'
        ORDER BY ay.startDate DESC, rc.id DESC
    """)
    List<StudentReportCard> findPublishedByStudentIdWithDetails(@Param("studentId") Integer studentId);

    @Query("""
        SELECT DISTINCT rc FROM StudentReportCard rc
        LEFT JOIN FETCH rc.items
        JOIN FETCH rc.student st
        JOIN FETCH rc.studyGroup sg
        LEFT JOIN FETCH sg.curator
        JOIN FETCH rc.academicYear ay
        LEFT JOIN FETCH rc.school
        WHERE rc.id = :id
    """)
    Optional<StudentReportCard> findByIdWithFullDetails(@Param("id") Integer id);
}