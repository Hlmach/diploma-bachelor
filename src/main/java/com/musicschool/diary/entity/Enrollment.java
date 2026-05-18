package com.musicschool.diary.entity;
import jakarta.persistence.*;

@Entity @Table(name = "Enrollments")
public class Enrollment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @ManyToOne @JoinColumn(name = "student_id") private User student;
    @ManyToOne @JoinColumn(name = "teacher_id") private User teacher;
    @ManyToOne @JoinColumn(name = "subject_id") private Subject subject;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public User getStudent() { return student; }
    public void setStudent(User student) { this.student = student; }
    public User getTeacher() { return teacher; }
    public void setTeacher(User teacher) { this.teacher = teacher; }
    public Subject getSubject() { return subject; }
    public void setSubject(Subject subject) { this.subject = subject; }
}