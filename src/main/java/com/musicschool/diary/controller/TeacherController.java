package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.Lesson;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private final EnrollmentRepository enrollmentRepo;
    private final LessonRepository lessonRepo;
    private final RabbitTemplate rabbitTemplate;

    public TeacherController(EnrollmentRepository er, LessonRepository lr, RabbitTemplate rabbitTemplate) { 
        this.enrollmentRepo = er; 
        this.lessonRepo = lr; 
        this.rabbitTemplate = rabbitTemplate;
    }

    @PostMapping("/lesson/delete")
    public String deleteLesson(@RequestParam Integer lessonId, @RequestParam Integer enrollmentId, HttpSession session) {
        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        Lesson lesson = lessonRepo.findById(lessonId).orElse(null);
        if (lesson != null) {
            Enrollment enrollment = lesson.getEnrollment();
            lessonRepo.deleteById(lessonId);

            // Логування видалення для Адміністратора
            String dateStr = lesson.getLessonDate() != null ? lesson.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) : "без дати";
            String auditMsg = String.format("Вчитель %s видалив заняття учня %s. Предмет: %s. Тема: %s (%s).", 
                    teacher.getFullName(), enrollment.getStudent().getFullName(), 
                    enrollment.getSubject().getName(), lesson.getTopic(), dateStr);
            
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }
        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }

    @GetMapping("/gradebook")
    public String gradebook(
            @RequestParam(defaultValue = "name") String sort, 
            @RequestParam(defaultValue = "asc") String dir,   
            HttpSession session, 
            Model model) {
        
        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        model.addAttribute("teacherName", user.getFullName());

        List<Enrollment> enrollments = enrollmentRepo.findByTeacherId(user.getId());
        List<StudentPerformanceDTO> gradebook = new ArrayList<>();

        for (Enrollment en : enrollments) {
            List<Lesson> lessons = lessonRepo.findByEnrollmentId(en.getId(), Sort.by(Sort.Direction.ASC, "lessonDate"));

            double avg = lessons.stream()
                    .filter(l -> l.getGrade() != null)
                    .mapToInt(Lesson::getGrade)
                    .average()
                    .orElse(0.0);

            String color = "secondary";
            if (avg >= 10) color = "success"; 
            else if (avg >= 7) color = "primary"; 
            else if (avg >= 4) color = "warning"; 
            else if (avg > 0) color = "danger";

            List<Integer> allGrades = lessons.stream()
                    .filter(l -> l.getGrade() != null)
                    .map(Lesson::getGrade)
                    .collect(Collectors.toList());
            
            long presentCount = lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count();
            int attendancePct = (lessons.size() > 0) ? (int)((presentCount * 100) / lessons.size()) : 0;

            gradebook.add(new StudentPerformanceDTO(
                en.getId(), 
                en.getStudent().getFullName(), 
                en.getSubject().getName(), 
                String.format("%.1f", avg), 
                color, 
                lessons.size(), 
                allGrades,
                attendancePct
            ));
        }

        java.util.Comparator<StudentPerformanceDTO> comparator = switch (sort) {
            case "attendance" -> java.util.Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            case "grade" -> java.util.Comparator.comparingDouble(dto -> 
                Double.parseDouble(dto.getAverageGrade().replace(',', '.'))
            );
            default -> java.util.Comparator.comparing(StudentPerformanceDTO::getStudentName);
        };

        if ("desc".equalsIgnoreCase(dir)) {
            comparator = comparator.reversed();
        }
        gradebook.sort(comparator);

        model.addAttribute("gradebook", gradebook);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "teacher-gradebook";
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "lessonDate") String sort,
            @RequestParam(defaultValue = "desc") String dir,
            HttpSession session, 
            Model model) {
        
        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        model.addAttribute("teacherName", user.getFullName());

        List<Enrollment> enrollments = enrollmentRepo.findByTeacherId(user.getId());
        model.addAttribute("enrollments", enrollments);

        if (enrollmentId == null && !enrollments.isEmpty()) {
            enrollmentId = enrollments.get(0).getId();
        }
        
        if (enrollmentId != null) {
            Sort.Direction direction = dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;

            String sortProp = switch(sort) {
                case "grade" -> "grade";
                case "lessonType" -> "lessonType";
                case "isPresent" -> "isPresent";
                default -> "lessonDate";
            };
            
            Sort sortObj = Sort.by(direction, sortProp);

            LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
            LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

            List<Lesson> lessons = lessonRepo.findWithFilters(enrollmentId, type, from, to, sortObj);
            model.addAttribute("lessons", lessons);
            model.addAttribute("selectedEnrollmentId", enrollmentId);

            double averageGrade = lessons.stream().filter(l -> l.getGrade() != null).mapToInt(Lesson::getGrade).average().orElse(0.0);
            model.addAttribute("averageGrade", String.format("%.1f", averageGrade));

            String performanceStatus;
            String performanceColor;
            if (averageGrade >= 10) { performanceStatus = "Відмінно"; performanceColor = "success"; }
            else if (averageGrade >= 7) { performanceStatus = "Добре"; performanceColor = "primary"; }
            else if (averageGrade >= 4) { performanceStatus = "Задовільно"; performanceColor = "warning"; }
            else if (averageGrade > 0) { performanceStatus = "Потребує уваги"; performanceColor = "danger"; }
            else { performanceStatus = "Немає оцінок"; performanceColor = "secondary"; }
            
            model.addAttribute("performanceStatus", performanceStatus);
            model.addAttribute("performanceColor", performanceColor);

            long totalLessons = lessons.size();
            long gradedLessons = lessons.stream().filter(l -> l.getGrade() != null).count();
            model.addAttribute("totalLessons", totalLessons);
            model.addAttribute("gradedLessons", gradedLessons);

            long presentCount = lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count();
            int attendancePct = (totalLessons > 0) ? (int) ((presentCount * 100) / totalLessons) : 0;
            model.addAttribute("attendancePct", attendancePct);

            long cntPractical = lessons.stream().filter(l -> "PRACTICAL".equals(l.getLessonType())).count();
            long cntTheory = lessons.stream().filter(l -> "THEORY".equals(l.getLessonType())).count();
            long cntConcert = lessons.stream().filter(l -> "CONCERT".equals(l.getLessonType())).count();
            long cntExam = lessons.stream().filter(l -> "EXAM".equals(l.getLessonType())).count();
            
            model.addAttribute("cntPractical", cntPractical);
            model.addAttribute("cntTheory", cntTheory);
            model.addAttribute("cntConcert", cntConcert);
            model.addAttribute("cntExam", cntExam);

            model.addAttribute("sortField", sort);
            model.addAttribute("sortDir", dir);
            model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");
            model.addAttribute("filterDateFrom", dateFrom);
            model.addAttribute("filterDateTo", dateTo);
            model.addAttribute("filterType", type);
            
        } else {
            model.addAttribute("lessons", Collections.emptyList());
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("totalLessons", 0);
            model.addAttribute("attendancePct", 0);
        }

        return "teacher-dashboard";
    }

    @PostMapping("/lesson/save")
    public String saveLesson(
            @ModelAttribute Lesson lesson, 
            @RequestParam Integer enrollmentId,
            @RequestParam(value = "isPresent", defaultValue = "false") Boolean isPresent,
            HttpSession session) {
        
        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        boolean isNew = (lesson.getId() == null);
        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElseThrow();
        lesson.setEnrollment(enrollment);
        lesson.setIsPresent(isPresent);

        if (lesson.getGrade() != null && lesson.getGrade() == 0) {
             lesson.setGrade(null);
        }
        
        Lesson savedLesson = lessonRepo.save(lesson);

        String action = isNew ? "додав нове заняття" : "оновив дані заняття";
        String dateStr = savedLesson.getLessonDate() != null ? savedLesson.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) : "без дати";
        
        String auditMsg = String.format("Вчитель %s %s для учня %s. Предмет: %s. Тема: %s (%s).", 
                teacher.getFullName(), action, enrollment.getStudent().getFullName(), 
                enrollment.getSubject().getName(), savedLesson.getTopic(), dateStr);
        
        if (savedLesson.getGrade() != null) {
            auditMsg += " Виставлено оцінку: " + savedLesson.getGrade() + ".";
        } else if (Boolean.FALSE.equals(savedLesson.getIsPresent())) {
            auditMsg += " Відмічено пропуск (Н).";
        }
        
        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        // Сповіщення Учню
        if (savedLesson.getGrade() != null) {
            String studentId = String.valueOf(enrollment.getStudent().getId());
            String subjectName = enrollment.getSubject().getName();
            
            String studentMsg = String.format("Вчитель %s виставив вам оцінку %d з предмету «%s» (Тема: %s).",
                    teacher.getFullName(), savedLesson.getGrade(), subjectName, savedLesson.getTopic());
            
            rabbitTemplate.convertAndSend("student-notifications-queue", studentId + ":" + studentMsg);
        }

        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }
}