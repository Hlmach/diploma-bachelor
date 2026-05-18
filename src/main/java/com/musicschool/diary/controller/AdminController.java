package com.musicschool.diary.controller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.mindrot.jbcrypt.BCrypt;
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
import com.musicschool.diary.dto.SubjectStatsDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.Lesson;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AuditLogRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonRepository lessonRepository;
    private final ParentStudentLinkRepository parentLinkRepository;
    private final RabbitTemplate rabbitTemplate;
    private final AuditLogRepository auditLogRepository;

    public AdminController(UserRepository userRepository, SubjectRepository subjectRepository, 
                           EnrollmentRepository enrollmentRepository, LessonRepository lessonRepository,
                           ParentStudentLinkRepository parentLinkRepository, RabbitTemplate rabbitTemplate,
                           AuditLogRepository auditLogRepository) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonRepository = lessonRepository;
        this.parentLinkRepository = parentLinkRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) String roleFilter,
            @RequestParam(required = false) String userSearch,
            @RequestParam(defaultValue = "id") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            
            @RequestParam(required = false) Integer enStudentId,
            @RequestParam(required = false) Integer enTeacherId,
            @RequestParam(required = false) Integer enSubjectId,
            @RequestParam(defaultValue = "id") String enSort,
            @RequestParam(defaultValue = "desc") String enDir,
            
            @RequestParam(required = false) String perfSearch,
            @RequestParam(defaultValue = "student") String perfSort,
            @RequestParam(defaultValue = "asc") String perfDir,
            
            @RequestParam(defaultValue = "users") String activeTab,
            HttpSession session, 
            Model model) {
        
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        model.addAttribute("adminName", admin.getFullName());

        String userSortProp = switch (sort) {
            case "user" -> "fullName";
            case "role" -> "role";
            case "spec" -> "specialization";
            default -> "id";
        };
        Sort userSortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, userSortProp);
        
        List<User> users;
        if (userSearch != null && !userSearch.isEmpty()) {
             users = userRepository.searchUsers(roleFilter, userSearch, userSortObj);
        } else if (roleFilter != null && !roleFilter.isEmpty()) {
             users = userRepository.findByRole(roleFilter, userSortObj);
        } else {
             users = userRepository.findAll(userSortObj);
        }
        model.addAttribute("users", users);
        model.addAttribute("userSearch", userSearch);

        List<ParentStudentLink> allLinks = parentLinkRepository.findAll();
        Map<Integer, Integer> studentParentMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) studentParentMap.put(link.getStudent().getId(), link.getParent().getId());
        model.addAttribute("studentParentMap", studentParentMap);

        Map<Integer, List<Integer>> parentChildrenMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) parentChildrenMap.computeIfAbsent(link.getParent().getId(), k -> new ArrayList<>()).add(link.getStudent().getId());
        model.addAttribute("parentChildrenMap", parentChildrenMap);

        model.addAttribute("allParents", userRepository.findByRole("PARENT"));

        model.addAttribute("subjects", subjectRepository.findAll(Sort.by(Sort.Direction.ASC, "name")));

        String enSortProp = switch (enSort) {
            case "student" -> "student.fullName";
            case "teacher" -> "teacher.fullName";
            case "subject" -> "subject.name";
            default -> "id";
        };
        Sort enSortObj = Sort.by(enDir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, enSortProp);
        model.addAttribute("enrollments", enrollmentRepository.findWithFilters(enStudentId, enTeacherId, enSubjectId, enSortObj));

        List<Enrollment> allEnrollments = enrollmentRepository.findAll();
        List<StudentPerformanceDTO> globalGradebook = new ArrayList<>();
        double totalGradeSum = 0; int totalGradeCount = 0; long totalLessonsAll = 0; long totalPresentAll = 0;
        int countHigh = 0, countGood = 0, countMid = 0, countLow = 0;

        for (Enrollment en : allEnrollments) {
            List<Lesson> lessons = lessonRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            double sum = lessons.stream().filter(l -> l.getGrade() != null).mapToInt(Lesson::getGrade).sum();
            long count = lessons.stream().filter(l -> l.getGrade() != null).count();
            double avg = count > 0 ? sum / count : 0.0;
            totalGradeSum += sum; totalGradeCount += count; totalLessonsAll += lessons.size();
            totalPresentAll += lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count();
            for (Lesson l : lessons) { if (l.getGrade() != null) { if (l.getGrade() >= 10) countHigh++; else if (l.getGrade() >= 7) countGood++; else if (l.getGrade() >= 4) countMid++; else countLow++; } }
            String color = "secondary"; if (avg >= 10) color = "success"; else if (avg >= 7) color = "primary"; else if (avg >= 4) color = "warning"; else if (avg > 0) color = "danger";
            List<Integer> recentGrades = lessons.stream().filter(l -> l.getGrade() != null).map(Lesson::getGrade).limit(5).collect(Collectors.toList());
            int attendancePct = (lessons.size() > 0) ? (int)((lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count() * 100) / lessons.size()) : 0;
            globalGradebook.add(new StudentPerformanceDTO(en.getId(), en.getStudent().getFullName(), en.getSubject().getName() + " (" + en.getTeacher().getFullName() + ")", String.format("%.1f", avg), color, lessons.size(), recentGrades, attendancePct));
        }

        if (perfSearch != null && !perfSearch.isEmpty()) {
            String lower = perfSearch.toLowerCase();
            globalGradebook = globalGradebook.stream().filter(d -> d.getStudentName().toLowerCase().contains(lower) || d.getSubject().toLowerCase().contains(lower)).collect(Collectors.toList());
        }
        Comparator<StudentPerformanceDTO> perfComp = switch (perfSort) {
            case "grade" -> Comparator.comparingDouble(d -> Double.parseDouble(d.getAverageGrade().replace(',', '.')));
            case "attendance" -> Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            default -> Comparator.comparing(StudentPerformanceDTO::getStudentName);
        };
        if ("desc".equalsIgnoreCase(perfDir)) perfComp = perfComp.reversed();
        globalGradebook.sort(perfComp);
        model.addAttribute("globalGradebook", globalGradebook);
        
        List<StudentPerformanceDTO> topStudents = globalGradebook.stream().sorted((s1, s2) -> Double.compare(Double.parseDouble(s2.getAverageGrade().replace(',', '.')), Double.parseDouble(s1.getAverageGrade().replace(',', '.')))).limit(5).collect(Collectors.toList());
        model.addAttribute("topStudents", topStudents);

        long totalEn = allEnrollments.size();
        List<SubjectStatsDTO> subjectStats = new ArrayList<>();
        Map<String, Long> subjMap = allEnrollments.stream().collect(Collectors.groupingBy(e -> e.getSubject().getName(), Collectors.counting()));
        subjMap.forEach((name, count) -> subjectStats.add(new SubjectStatsDTO(name, count, totalEn > 0 ? (int)((count * 100) / totalEn) : 0)));
        subjectStats.sort((a, b) -> Long.compare(b.getCount(), a.getCount()));
        model.addAttribute("subjectStats", subjectStats);

        double schoolAverage = totalGradeCount > 0 ? totalGradeSum / totalGradeCount : 0.0;
        int schoolAttendance = totalLessonsAll > 0 ? (int)((totalPresentAll * 100) / totalLessonsAll) : 0;
        
        model.addAttribute("schoolAverage", String.format("%.1f", schoolAverage));
        model.addAttribute("schoolAttendance", schoolAttendance);
        model.addAttribute("pctHigh", countHigh + countGood + countMid + countLow > 0 ? (countHigh * 100 / (countHigh + countGood + countMid + countLow)) : 0);
        model.addAttribute("pctGood", countHigh + countGood + countMid + countLow > 0 ? (countGood * 100 / (countHigh + countGood + countMid + countLow)) : 0);
        model.addAttribute("pctMid", countHigh + countGood + countMid + countLow > 0 ? (countMid * 100 / (countHigh + countGood + countMid + countLow)) : 0);
        model.addAttribute("pctLow", countHigh + countGood + countMid + countLow > 0 ? (countLow * 100 / (countHigh + countGood + countMid + countLow)) : 0);

        model.addAttribute("allStudents", userRepository.findByRole("STUDENT"));
        model.addAttribute("allTeachers", userRepository.findByRole("TEACHER"));
        model.addAttribute("allSubjects", subjectRepository.findAll());
        model.addAttribute("totalUsers", userRepository.count());
        model.addAttribute("totalStudents", userRepository.findByRole("STUDENT").size());
        model.addAttribute("totalTeachers", userRepository.findByRole("TEACHER").size());
        model.addAttribute("totalSubjects", subjectRepository.count());
        model.addAttribute("totalEnrollments", enrollmentRepository.count());

        model.addAttribute("auditLogs", auditLogRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")));

        model.addAttribute("selectedRole", roleFilter);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");
        model.addAttribute("filterEnStudent", enStudentId);
        model.addAttribute("filterEnTeacher", enTeacherId);
        model.addAttribute("filterEnSubject", enSubjectId);
        model.addAttribute("enSortField", enSort);
        model.addAttribute("enSortDir", enDir);
        model.addAttribute("enReverseSortDir", enDir.equals("asc") ? "desc" : "asc");
        model.addAttribute("perfSearch", perfSearch);
        model.addAttribute("perfSort", perfSort);
        model.addAttribute("perfDir", perfDir);
        model.addAttribute("perfReverseDir", "asc".equals(perfDir) ? "desc" : "asc");
        model.addAttribute("activeTab", activeTab);

        return "admin-dashboard";
    }

    @PostMapping("/user/save")
    public String saveUser(@ModelAttribute User user, 
                           @RequestParam(required = false) Integer parentId,
                           @RequestParam(required = false) List<Integer> childrenIds,
                           @RequestParam(value = "isActive", defaultValue = "false") Boolean isActive) {

        boolean isNewUser = (user.getId() == null);
        user.setIsActive(isActive);

        if (!isNewUser) {
            User existingUser = userRepository.findById(user.getId()).orElse(null);
            if (existingUser != null && "ADMIN".equals(existingUser.getRole())) {
                if (!"ADMIN".equals(user.getRole()) || !user.getIsActive()) {
                    List<User> admins = userRepository.findByRole("ADMIN").stream()
                            .filter(User::getIsActive).collect(Collectors.toList());
                    if (admins.size() <= 1 && admins.contains(existingUser)) {
                        return "redirect:/admin/dashboard?activeTab=users&error=last_admin";
                    }
                }
            }
        } else {
             if (user.getIsActive() == null) user.setIsActive(true);
        }

        if (!"TEACHER".equals(user.getRole())) user.setSpecialization(null);

        if (user.getPassword() != null && !user.getPassword().trim().isEmpty()) {
            String hashedPassword = BCrypt.hashpw(user.getPassword(), BCrypt.gensalt());
            user.setPassword(hashedPassword);
        } else if (!isNewUser) {
            User existingUser = userRepository.findById(user.getId()).orElseThrow();
            user.setPassword(existingUser.getPassword());
        }
        
        User savedUser = userRepository.save(user);

        String actionUkr = isNewUser ? "Створено новий обліковий запис" : "Оновлено профіль";
        String roleUkr = switch (savedUser.getRole()) {
            case "ADMIN" -> "Адміністратора";
            case "TEACHER" -> "Вчителя";
            case "STUDENT" -> "Учня";
            case "PARENT" -> "Батьків";
            default -> "Користувача";
        };
        rabbitTemplate.convertAndSend("admin-audit-queue", 
            String.format("%s %s. Користувач: %s", actionUkr, roleUkr, savedUser.getFullName()));

        if ("STUDENT".equals(savedUser.getRole())) {
            String notificationMsg = isNewUser 
                ? "Вітаємо! Ваш обліковий запис успішно створено. Бажаємо натхнення та успіхів у навчанні!" 
                : "Адміністратор оновив ваші персональні дані або навчальний план.";
            
            rabbitTemplate.convertAndSend("student-notifications-queue", 
                savedUser.getId() + ":" + notificationMsg);
        }

        if ("STUDENT".equals(user.getRole())) {
            parentLinkRepository.findByStudentId(savedUser.getId()).ifPresent(parentLinkRepository::delete);
            if (parentId != null) {
                User parent = userRepository.findById(parentId).orElse(null);
                if (parent != null) {
                    ParentStudentLink link = new ParentStudentLink();
                    link.setStudent(savedUser);
                    link.setParent(parent);
                    parentLinkRepository.save(link);
                }
            }
        }
        
        if ("PARENT".equals(user.getRole())) {
            List<ParentStudentLink> existingLinks = parentLinkRepository.findByParentId(savedUser.getId());
            parentLinkRepository.deleteAll(existingLinks);
            if (childrenIds != null && !childrenIds.isEmpty()) {
                for (Integer childId : childrenIds) {
                    User child = userRepository.findById(childId).orElse(null);
                    if (child != null) {
                        ParentStudentLink link = new ParentStudentLink();
                        link.setParent(savedUser);
                        link.setStudent(child);
                        parentLinkRepository.save(link);
                    }
                }
            }
        }
        
        return "redirect:/admin/dashboard?activeTab=users";
    }

    @PostMapping("/user/delete")
    public String deleteUser(@RequestParam Integer id, @RequestParam(required = false) Integer reassignTeacherId) {
        User user = userRepository.findById(id).orElse(null);
        if (user == null) return "redirect:/admin/dashboard?activeTab=users";

        if ("ADMIN".equals(user.getRole())) {
            List<User> admins = userRepository.findByRole("ADMIN");
            long activeAdmins = admins.stream().filter(User::getIsActive).count();
            
            if (activeAdmins <= 1 && user.getIsActive()) {
                return "redirect:/admin/dashboard?activeTab=users&error=last_admin";
            }
        }

        if ("TEACHER".equals(user.getRole())) {
            List<Enrollment> enrollments = enrollmentRepository.findByTeacherId(id);
            if (!enrollments.isEmpty()) {
                if (reassignTeacherId != null) {
                    User newTeacher = userRepository.findById(reassignTeacherId).orElseThrow();
                    for (Enrollment en : enrollments) {
                        en.setTeacher(newTeacher);
                        enrollmentRepository.save(en);
                    }
                } else {
                    for (Enrollment en : enrollments) {
                         List<Lesson> lessons = lessonRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                         lessonRepository.deleteAll(lessons);
                    }
                    enrollmentRepository.deleteAll(enrollments);
                }
            }
        } else if ("STUDENT".equals(user.getRole())) {
            List<Enrollment> enrollments = enrollmentRepository.findByStudentId(id);
            for (Enrollment en : enrollments) {
                List<Lesson> lessons = lessonRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                lessonRepository.deleteAll(lessons);
            }
            enrollmentRepository.deleteAll(enrollments);
            parentLinkRepository.findByStudentId(id).ifPresent(parentLinkRepository::delete);
        } else if ("PARENT".equals(user.getRole())) {
            List<ParentStudentLink> links = parentLinkRepository.findByParentId(id);
            parentLinkRepository.deleteAll(links);
        }

        userRepository.deleteById(id);
        
        rabbitTemplate.convertAndSend("admin-audit-queue", 
            "Видалено обліковий запис. Користувач: " + user.getFullName() + " (" + user.getRole() + ")");
            
        return "redirect:/admin/dashboard?activeTab=users";
    }

    @PostMapping("/subject/save")
    public String saveSubject(@ModelAttribute Subject subject) {
        boolean isNew = (subject.getId() == null);
        subjectRepository.save(subject);
        
        String action = isNew ? "Створено новий предмет" : "Оновлено назву предмета";
        rabbitTemplate.convertAndSend("admin-audit-queue", action + ": " + subject.getName());
        
        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    @PostMapping("/subject/delete")
    public String deleteSubject(@RequestParam Integer id) {
        try { 
            Subject subject = subjectRepository.findById(id).orElse(null);
            if (subject != null) {
                subjectRepository.deleteById(id); 
                rabbitTemplate.convertAndSend("admin-audit-queue", "Видалено предмет: " + subject.getName());
            }
        } catch (Exception e) {
        }
        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    @PostMapping("/enrollment/save")
    public String saveEnrollment(@RequestParam(required = false) Integer id, @RequestParam Integer studentId, @RequestParam Integer teacherId, @RequestParam Integer subjectId) {
        boolean isNew = (id == null);
        Enrollment enrollment = isNew ? new Enrollment() : enrollmentRepository.findById(id).orElse(new Enrollment());
        
        User student = userRepository.findById(studentId).orElseThrow();
        User teacher = userRepository.findById(teacherId).orElseThrow();
        Subject subject = subjectRepository.findById(subjectId).orElseThrow();
        
        enrollment.setStudent(student);
        enrollment.setTeacher(teacher);
        enrollment.setSubject(subject);
        
        try { 
            enrollmentRepository.save(enrollment); 
            String action = isNew ? "Створено нове призначення" : "Оновлено призначення";
            rabbitTemplate.convertAndSend("admin-audit-queue", 
                String.format("%s. Учень: %s, Вчитель: %s, Предмет: %s", 
                action, student.getFullName(), teacher.getFullName(), subject.getName()));
        } catch (Exception e) {}
        
        return "redirect:/admin/dashboard?activeTab=enrollments";
    }

    @PostMapping("/enrollment/delete")
    public String deleteEnrollment(@RequestParam Integer id) {
        Enrollment enrollment = enrollmentRepository.findById(id).orElse(null);
        if (enrollment != null) {
            enrollmentRepository.deleteById(id);
            rabbitTemplate.convertAndSend("admin-audit-queue", 
                String.format("Скасовано призначення. Учень: %s, Вчитель: %s, Предмет: %s", 
                enrollment.getStudent().getFullName(), enrollment.getTeacher().getFullName(), enrollment.getSubject().getName()));
        }
        return "redirect:/admin/dashboard?activeTab=enrollments";
    }
}