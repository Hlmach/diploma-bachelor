package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.ParentStudentLink;

public interface ParentStudentLinkRepository extends JpaRepository<ParentStudentLink, Integer> {
    List<ParentStudentLink> findByParentId(Integer parentId);
    Optional<ParentStudentLink> findByStudentId(Integer studentId);
}