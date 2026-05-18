package com.musicschool.diary.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "Parent_Student_Links")
public class ParentStudentLink {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "parent_id", nullable = false)
    private User parent;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public User getParent() { return parent; }
    public void setParent(User parent) { this.parent = parent; }
    public User getStudent() { return student; }
    public void setStudent(User student) { this.student = student; }
}