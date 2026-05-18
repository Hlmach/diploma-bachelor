package com.musicschool.diary.dto;

import java.util.List;

public class StudentPerformanceDTO {
    private Integer enrollmentId;
    private String studentName;
    private String subject;
    private String averageGrade;
    private String performanceColor;
    private long totalLessons;
    private List<Integer> recentGrades;
    private int attendancePct;

    public StudentPerformanceDTO(Integer enrollmentId, String studentName, String subject, 
                                 String averageGrade, String performanceColor, 
                                 long totalLessons, List<Integer> recentGrades,
                                 int attendancePct) {
        this.enrollmentId = enrollmentId;
        this.studentName = studentName;
        this.subject = subject;
        this.averageGrade = averageGrade;
        this.performanceColor = performanceColor;
        this.totalLessons = totalLessons;
        this.recentGrades = recentGrades;
        this.attendancePct = attendancePct;
    }

    public Integer getEnrollmentId() { return enrollmentId; }
    public String getStudentName() { return studentName; }
    public String getSubject() { return subject; }
    public String getAverageGrade() { return averageGrade; }
    public String getPerformanceColor() { return performanceColor; }
    public long getTotalLessons() { return totalLessons; }
    public List<Integer> getRecentGrades() { return recentGrades; }
    public int getAttendancePct() { return attendancePct; }
}