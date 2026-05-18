package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.Lesson;
import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRepository;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/parent")
public class ParentController {

    private final LessonRepository lessonRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final ParentStudentLinkRepository parentLinkRepo;
    private final NotificationRepository notificationRepo;

    public ParentController(LessonRepository lessonRepo, EnrollmentRepository enrollmentRepo, 
                            ParentStudentLinkRepository parentLinkRepo, NotificationRepository notificationRepo) {
        this.lessonRepo = lessonRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.parentLinkRepo = parentLinkRepo;
        this.notificationRepo = notificationRepo;
    }

    @GetMapping("/gradebook")
    public String gradebook(
            @RequestParam(required = false) Integer childId,
            @RequestParam(defaultValue = "subject") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            HttpSession session, 
            Model model) {
        
        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";
        
        model.addAttribute("parentName", parent.getFullName());

        List<ParentStudentLink> links = parentLinkRepo.findByParentId(parent.getId());
        if (links.isEmpty()) return "parent-no-children";
        
        List<User> children = links.stream().map(ParentStudentLink::getStudent).collect(Collectors.toList());
        model.addAttribute("children", children);

        User activeChild;
        if (childId != null) {
            activeChild = children.stream().filter(c -> c.getId().equals(childId)).findFirst().orElse(children.get(0));
        } else {
            activeChild = children.get(0);
        }
        model.addAttribute("selectedChildId", activeChild.getId());
        model.addAttribute("selectedChildName", activeChild.getFullName());

        List<Enrollment> enrollments = enrollmentRepo.findByStudentId(activeChild.getId());
        List<StudentPerformanceDTO> reportCard = new ArrayList<>();

        for (Enrollment en : enrollments) {
            List<Lesson> lessons = lessonRepo.findByEnrollmentId(en.getId(), Sort.by(Sort.Direction.ASC, "lessonDate"));

            double avg = lessons.stream().filter(l -> l.getGrade() != null).mapToInt(Lesson::getGrade).average().orElse(0.0);
            String color = "secondary";
            if (avg >= 10) color = "success"; else if (avg >= 7) color = "primary"; else if (avg >= 4) color = "warning"; else if (avg > 0) color = "danger";

            List<Integer> allGrades = lessons.stream().filter(l -> l.getGrade() != null).map(Lesson::getGrade).collect(Collectors.toList());
            long presentCount = lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count();
            int attendancePct = (lessons.size() > 0) ? (int)((presentCount * 100) / lessons.size()) : 0;

            reportCard.add(new StudentPerformanceDTO(
                en.getId(), 
                en.getTeacher().getFullName(),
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
            case "grade" -> java.util.Comparator.comparingDouble(dto -> Double.parseDouble(dto.getAverageGrade().replace(',', '.')));
            default -> java.util.Comparator.comparing(StudentPerformanceDTO::getSubject);
        };
        if ("desc".equalsIgnoreCase(dir)) comparator = comparator.reversed();
        reportCard.sort(comparator);

        model.addAttribute("reportCard", reportCard);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "parent-gradebook";
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) Integer childId,
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "lessonDate") String sort,
            @RequestParam(defaultValue = "desc") String dir,
            HttpSession session, 
            Model model) {
        
        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";
        
        model.addAttribute("parentName", parent.getFullName());

        List<ParentStudentLink> links = parentLinkRepo.findByParentId(parent.getId());
        if (links.isEmpty()) return "parent-no-children";
        
        List<User> children = links.stream().map(ParentStudentLink::getStudent).collect(Collectors.toList());
        model.addAttribute("children", children);

        User activeChild;
        if (childId != null) {
            activeChild = children.stream().filter(c -> c.getId().equals(childId)).findFirst().orElse(children.get(0));
        } else {
            activeChild = children.get(0);
        }
        model.addAttribute("selectedChildId", activeChild.getId());
        model.addAttribute("selectedChildName", activeChild.getFullName());

        List<Enrollment> enrollments = enrollmentRepo.findByStudentId(activeChild.getId());
        model.addAttribute("childEnrollments", enrollments);

        String sortProperty = switch (sort) {
            case "subject" -> "enrollment.subject.name";
            case "teacher" -> "enrollment.teacher.fullName"; 
            case "type" -> "lessonType";
            case "status" -> "isPresent";
            case "grade" -> "grade";
            default -> "lessonDate";
        };
        Sort sortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, sortProperty);

        LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
        LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

        List<Lesson> lessons = lessonRepo.findStudentLessonsWithFilters(activeChild.getId(), enrollmentId, type, from, to, sortObj);
        model.addAttribute("lessons", lessons);

        if (!lessons.isEmpty()) {
            double avg = lessons.stream().filter(l -> l.getGrade() != null).mapToInt(Lesson::getGrade).average().orElse(0.0);
            model.addAttribute("averageGrade", String.format("%.1f", avg));
            long total = lessons.size();
            long present = lessons.stream().filter(l -> Boolean.TRUE.equals(l.getIsPresent())).count();
            int attendancePct = (total > 0) ? (int)((present * 100) / total) : 0;
            model.addAttribute("attendancePct", attendancePct);
            model.addAttribute("totalLessons", total);
            String statusColor = "secondary";
            if (avg >= 10) statusColor = "success"; else if (avg >= 7) statusColor = "primary"; else if (avg >= 4) statusColor = "warning"; else if (avg > 0) statusColor = "danger";
            model.addAttribute("statusColor", statusColor);
        } else {
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("attendancePct", 0);
            model.addAttribute("totalLessons", 0);
            model.addAttribute("statusColor", "secondary");
        }

        // Відображення сповіщень дитини для інтерфейсу батьків
        List<Notification> childNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(activeChild.getId());
        model.addAttribute("unreadNotifications", childNotes);
        model.addAttribute("notificationsCount", childNotes.size());

        model.addAttribute("filterEnrollmentId", enrollmentId);
        model.addAttribute("filterDateFrom", dateFrom);
        model.addAttribute("filterDateTo", dateTo);
        model.addAttribute("filterType", type);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "parent-dashboard";
    }

    @GetMapping("/notification/read")
    public String markNotificationAsRead(@RequestParam Integer id, @RequestParam(required = false) Integer childId, HttpSession session) {
        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";

        notificationRepo.findById(id).ifPresent(notification -> {
            notification.setIsRead(true);
            notificationRepo.save(notification);
        });

        if (childId != null) {
            return "redirect:/parent/dashboard?childId=" + childId;
        }
        return "redirect:/parent/dashboard";
    }
}