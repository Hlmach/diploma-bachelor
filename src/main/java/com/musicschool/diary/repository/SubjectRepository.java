package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.Subject;

public interface SubjectRepository extends JpaRepository<Subject, Integer> {

    List<Subject> findBySchoolId(Integer schoolId);

    List<Subject> findBySchoolIdOrderByNameAsc(Integer schoolId);

    Optional<Subject> findByIdAndSchoolId(Integer id, Integer schoolId);

    boolean existsBySchoolIdAndNameIgnoreCase(Integer schoolId, String name);
}