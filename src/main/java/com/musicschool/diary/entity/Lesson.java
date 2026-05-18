package com.musicschool.diary.entity;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity @Table(name = "Lessons")
public class Lesson {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    
    @ManyToOne @JoinColumn(name = "enrollment_id")
    private Enrollment enrollment;
    
    @Column(name = "lesson_date") private LocalDateTime lessonDate;
    @Column(name = "lesson_type") private String lessonType = "PRACTICAL";
    private String topic;
    private String homework;
    private Integer grade;
    @Column(name = "is_present") private Boolean isPresent = true;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Enrollment getEnrollment() { return enrollment; }
    public void setEnrollment(Enrollment enrollment) { this.enrollment = enrollment; }
    public LocalDateTime getLessonDate() { return lessonDate; }
    public void setLessonDate(LocalDateTime lessonDate) { this.lessonDate = lessonDate; }
    public String getLessonType() { return lessonType; }
    public void setLessonType(String lessonType) { this.lessonType = lessonType; }
    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public String getHomework() { return homework; }
    public void setHomework(String homework) { this.homework = homework; }
    public Integer getGrade() { return grade; }
    public void setGrade(Integer grade) { this.grade = grade; }
    public Boolean getIsPresent() { return isPresent; }
    public void setIsPresent(Boolean isPresent) { this.isPresent = isPresent; }
}