package com.musicschool.diary.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.Enrollment;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {
    
    List<Enrollment> findByTeacherId(Integer teacherId);
    
    List<Enrollment> findByStudentId(Integer studentId);

    @Query("SELECT e FROM Enrollment e WHERE " +
           "(:studentId IS NULL OR e.student.id = :studentId) AND " +
           "(:teacherId IS NULL OR e.teacher.id = :teacherId) AND " +
           "(:subjectId IS NULL OR e.subject.id = :subjectId)")
    List<Enrollment> findWithFilters(
            @Param("studentId") Integer studentId,
            @Param("teacherId") Integer teacherId,
            @Param("subjectId") Integer subjectId,
            Sort sort
    );
}