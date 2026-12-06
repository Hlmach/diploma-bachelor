package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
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
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.StudyGroupRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/parent")
public class ParentController {

    private final LessonRecordRepository recordRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final StudyGroupRepository groupRepo;
    private final ParentStudentLinkRepository parentLinkRepo;
    private final NotificationRepository notificationRepo;

    public ParentController(LessonRecordRepository recordRepo,
                            EnrollmentRepository enrollmentRepo,
                            StudyGroupRepository groupRepo,
                            ParentStudentLinkRepository parentLinkRepo,
                            NotificationRepository notificationRepo) {
        this.recordRepo = recordRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.groupRepo = groupRepo;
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
        model.addAttribute("childGroups", groupRepo.findActiveGroupsByStudentId(activeChild.getId()));

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(activeChild.getId());
        List<StudentPerformanceDTO> reportCard = new ArrayList<>();

        for (Enrollment en : enrollments) {
            List<LessonRecord> records = recordRepo.findByEnrollmentIdAndStudentIdOrderByLessonDateAsc(en.getId(), activeChild.getId());

            double avg = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
            String color = "secondary";
            if (avg >= 10) color = "success";
            else if (avg >= 7) color = "primary";
            else if (avg >= 4) color = "warning";
            else if (avg > 0) color = "danger";

            List<Integer> allGrades = records.stream().filter(r -> r.getGrade() != null).map(LessonRecord::getGrade).collect(Collectors.toList());
            long presentCount = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (!records.isEmpty()) ? (int) ((presentCount * 100) / records.size()) : 0;

            String subjectDisplay = en.isGroupEnrollment()
                    ? en.getSubject().getName() + " [" + en.getStudyGroup().getName() + "]"
                    : en.getSubject().getName();

            reportCard.add(new StudentPerformanceDTO(
                    en.getId(),
                    en.getTeacher().getFullName(),
                    subjectDisplay,
                    String.format("%.1f", avg),
                    color,
                    records.size(),
                    allGrades,
                    attendancePct
            ));
        }

        Comparator<StudentPerformanceDTO> comparator = switch (sort) {
            case "attendance" -> Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            case "grade" -> Comparator.comparingDouble(dto -> Double.parseDouble(dto.getAverageGrade().replace(',', '.')));
            default -> Comparator.comparing(StudentPerformanceDTO::getSubject);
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
        model.addAttribute("childGroups", groupRepo.findActiveGroupsByStudentId(activeChild.getId()));

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(activeChild.getId());
        model.addAttribute("childEnrollments", enrollments);

        String sortProperty = switch (sort) {
            case "subject" -> "session.enrollment.subject.name";
            case "teacher" -> "session.enrollment.teacher.fullName";
            case "type" -> "session.lessonType";
            case "status" -> "isPresent";
            case "grade" -> "grade";
            default -> "session.lessonDate";
        };
        Sort sortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, sortProperty);

        LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
        LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

        List<LessonRecord> lessons = recordRepo.findStudentRecordsWithFilters(activeChild.getId(), enrollmentId, type, from, to, sortObj);
        model.addAttribute("lessons", lessons);

        if (!lessons.isEmpty()) {
            double avg = lessons.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
            model.addAttribute("averageGrade", String.format("%.1f", avg));
            long total = lessons.size();
            long present = lessons.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (total > 0) ? (int) ((present * 100) / total) : 0;
            model.addAttribute("attendancePct", attendancePct);
            model.addAttribute("totalLessons", total);
            String statusColor = "secondary";
            if (avg >= 10) statusColor = "success";
            else if (avg >= 7) statusColor = "primary";
            else if (avg >= 4) statusColor = "warning";
            else if (avg > 0) statusColor = "danger";
            model.addAttribute("statusColor", statusColor);
        } else {
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("attendancePct", 0);
            model.addAttribute("totalLessons", 0);
            model.addAttribute("statusColor", "secondary");
        }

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