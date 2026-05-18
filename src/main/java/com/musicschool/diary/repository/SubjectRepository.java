package com.musicschool.diary.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.Subject;

public interface SubjectRepository extends JpaRepository<Subject, Integer> {
}