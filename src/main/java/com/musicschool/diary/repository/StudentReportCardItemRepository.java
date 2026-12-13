package com.musicschool.diary.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.musicschool.diary.entity.StudentReportCardItem;

public interface StudentReportCardItemRepository extends JpaRepository<StudentReportCardItem, Integer> {
    List<StudentReportCardItem> findByReportCardIdOrderByJournalOrderAscIdAsc(Integer reportCardId);
}