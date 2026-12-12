package com.musicschool.diary.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.musicschool.diary.entity.CurriculumPlanItem;

@Repository
public interface CurriculumPlanItemRepository extends JpaRepository < CurriculumPlanItem, Integer > {

    List < CurriculumPlanItem > findByEnrollmentIdAndAcademicTermIdOrderByLessonOrderAscIdAsc(
            Integer enrollmentId,
            Integer academicTermId);

    List < CurriculumPlanItem > findByEnrollmentIdOrderByLessonOrderAscIdAsc(Integer enrollmentId);

    void deleteByEnrollmentIdAndAcademicTermId(Integer enrollmentId, Integer academicTermId);

    void deleteByEnrollmentId(Integer enrollmentId);
}