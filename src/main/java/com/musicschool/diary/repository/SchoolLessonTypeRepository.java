package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.SchoolLessonType;

public interface SchoolLessonTypeRepository extends JpaRepository<SchoolLessonType, Integer> {
    List<SchoolLessonType> findBySchoolIdOrderBySortOrderAscIdAsc(Integer schoolId);
    List<SchoolLessonType> findBySchoolIdAndIsActiveTrueOrderBySortOrderAscIdAsc(Integer schoolId);
    List<SchoolLessonType> findBySchoolIdAndIsActiveTrueAndIsDefaultTrueOrderBySortOrderAscIdAsc(Integer schoolId);
    Optional<SchoolLessonType> findBySchoolIdAndCode(Integer schoolId, String code);
    void deleteBySchoolId(Integer schoolId);
}