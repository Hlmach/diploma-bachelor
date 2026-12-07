package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.SchoolGroupType;

public interface SchoolGroupTypeRepository extends JpaRepository<SchoolGroupType, Integer> {
    List<SchoolGroupType> findBySchoolIdOrderBySortOrderAscIdAsc(Integer schoolId);
    List<SchoolGroupType> findBySchoolIdAndIsActiveTrueOrderBySortOrderAscIdAsc(Integer schoolId);
    Optional<SchoolGroupType> findBySchoolIdAndCode(Integer schoolId, String code);
    void deleteBySchoolId(Integer schoolId);
}