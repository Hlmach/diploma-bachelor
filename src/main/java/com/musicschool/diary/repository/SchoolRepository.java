package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.School;

public interface SchoolRepository extends JpaRepository<School, Integer> {
    List<School> findAllByOrderByNameAsc();
    List<School> findByIsActiveTrueOrderByNameAsc();
    Optional<School> findFirstByOrderByIdAsc();
}