package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.SchoolShift;

public interface SchoolShiftRepository extends JpaRepository<SchoolShift, Integer> {

    List<SchoolShift> findBySchoolIdOrderBySortOrderAscIdAsc(Integer schoolId);

    Optional<SchoolShift> findByIdAndSchoolId(Integer id, Integer schoolId);

    Optional<SchoolShift> findFirstBySchoolIdAndIsDefaultTrueOrderByIdAsc(Integer schoolId);

    Optional<SchoolShift> findFirstBySchoolIdOrderBySortOrderAscIdAsc(Integer schoolId);

    Optional<SchoolShift> findBySchoolIdAndNameIgnoreCase(Integer schoolId, String name);

    long countBySchoolId(Integer schoolId);
}