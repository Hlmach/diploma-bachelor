package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.SchoolBell;

public interface SchoolBellRepository extends JpaRepository<SchoolBell, Integer> {

    List<SchoolBell> findBySchoolIdOrderByLessonNumberAsc(Integer schoolId);

    Optional<SchoolBell> findByIdAndSchoolId(Integer id, Integer schoolId);

    Optional<SchoolBell> findBySchoolIdAndLessonNumber(Integer schoolId, Integer lessonNumber);

    void deleteBySchoolId(Integer schoolId);
}