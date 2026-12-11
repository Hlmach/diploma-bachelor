package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.StudyGroupStudent;
import com.musicschool.diary.entity.StudyMode;

public interface StudyGroupStudentRepository extends JpaRepository<StudyGroupStudent, Integer> {

    List<StudyGroupStudent> findByStudyGroupIdOrderByJournalIndexAscIdAsc(Integer groupId);

    List<StudyGroupStudent> findByStudyGroupIdAndStudyModeOrderByJournalIndexAscIdAsc(Integer groupId, StudyMode studyMode);

    Optional<StudyGroupStudent> findByStudyGroupIdAndStudentId(Integer groupId, Integer studentId);

    @Query("""
           SELECT sgs FROM StudyGroupStudent sgs
           JOIN FETCH sgs.studyGroup g
           WHERE sgs.student.id = :studentId
             AND g.isActive = true
             AND g.parentGroup IS NULL
           """)
    List<StudyGroupStudent> findActiveMainGroupsByStudentId(@Param("studentId") Integer studentId);
}