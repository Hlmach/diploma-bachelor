package com.musicschool.diary.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.musicschool.diary.entity.AuditLog;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Integer> {

    List<AuditLog> findBySchoolIdOrderByCreatedAtDesc(Integer schoolId);

    List<AuditLog> findTop100BySchoolIdOrderByCreatedAtDesc(Integer schoolId);

    List<AuditLog> findAllByOrderByCreatedAtDesc();

    void deleteBySchoolId(Integer schoolId);
}