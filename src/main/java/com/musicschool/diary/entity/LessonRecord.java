package com.musicschool.diary.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "lesson_records")
public class LessonRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private LessonSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column
    private Integer grade;

    @Column(name = "is_present", nullable = false)
    private Boolean isPresent = true;

    @Column(name = "teacher_comment", length = 255)
    private String teacherComment;

    public LessonRecord() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public LessonSession getSession() {
        return session;
    }

    public void setSession(LessonSession session) {
        this.session = session;
    }

    public User getStudent() {
        return student;
    }

    public void setStudent(User student) {
        this.student = student;
    }

    public Integer getGrade() {
        return grade;
    }

    public void setGrade(Integer grade) {
        this.grade = grade;
    }

    public Boolean getIsPresent() {
        return isPresent;
    }

    public void setIsPresent(Boolean isPresent) {
        this.isPresent = isPresent;
    }

    public String getTeacherComment() {
        return teacherComment;
    }

    public void setTeacherComment(String teacherComment) {
        this.teacherComment = teacherComment;
    }

    public Enrollment getEnrollment() {
        return session != null ? session.getEnrollment() : null;
    }

    public LocalDateTime getLessonDate() {
        return session != null ? session.getLessonDate() : null;
    }

    public String getLessonType() {
        return session != null ? session.getLessonType() : null;
    }

    public String getTopic() {
        return session != null ? session.getTopic() : null;
    }

    public String getHomework() {
        return session != null ? session.getHomework() : null;
    }
}