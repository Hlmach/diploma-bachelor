package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.UserRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private final EnrollmentRepository enrollmentRepo;
    private final LessonSessionRepository sessionRepo;
    private final LessonRecordRepository recordRepo;
    private final StudyGroupRepository groupRepo;
    private final UserRepository userRepo;
    private final RabbitTemplate rabbitTemplate;

    public TeacherController(EnrollmentRepository enrollmentRepo,
                             LessonSessionRepository sessionRepo,
                             LessonRecordRepository recordRepo,
                             StudyGroupRepository groupRepo,
                             UserRepository userRepo,
                             RabbitTemplate rabbitTemplate) {
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.recordRepo = recordRepo;
        this.groupRepo = groupRepo;
        this.userRepo = userRepo;
        this.rabbitTemplate = rabbitTemplate;
    }

    @PostMapping("/lesson/delete")
    @Transactional
    public String deleteLesson(@RequestParam Integer lessonId, @RequestParam Integer enrollmentId, HttpSession session) {
        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        LessonRecord record = recordRepo.findById(lessonId).orElse(null);
        if (record != null) {
            LessonSession lessonSession = record.getSession();
            Enrollment enrollment = lessonSession.getEnrollment();
            String dateStr = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                    : "без дати";

            String auditMsg = String.format("Вчитель %s видалив заняття (%s). Предмет: %s. Тема: %s (%s).",
                    teacher.getFullName(),
                    enrollment.getTargetDisplayName(),
                    enrollment.getSubject().getName(),
                    lessonSession.getTopic(),
                    dateStr);

            if (lessonSession.getRecords().size() <= 1) {
                sessionRepo.delete(lessonSession);
            } else {
                lessonSession.getRecords().remove(record);
                recordRepo.delete(record);
            }

            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }
        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }

    @PostMapping("/session/delete")
    @Transactional
    public String deleteGroupSession(@RequestParam Integer sessionId, @RequestParam Integer enrollmentId, HttpSession session) {
        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        LessonSession lessonSession = sessionRepo.findById(sessionId).orElse(null);
        if (lessonSession != null) {
            Enrollment enrollment = lessonSession.getEnrollment();
            String dateStr = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                    : "без дати";

            String auditMsg = String.format("Вчитель %s видалив групове заняття для %s. Предмет: %s. Тема: %s (%s).",
                    teacher.getFullName(),
                    enrollment.getTargetDisplayName(),
                    enrollment.getSubject().getName(),
                    lessonSession.getTopic(),
                    dateStr);

            sessionRepo.delete(lessonSession);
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
            List<LessonRecord> records = recordRepo.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            List<LessonSession> sessions = sessionRepo.findByEnrollmentIdOrderByLessonDateDesc(en.getId());

            double avg = records.stream()
                    .filter(r -> r.getGrade() != null)
                    .mapToInt(LessonRecord::getGrade)
                    .average()
                    .orElse(0.0);

            String color = "secondary";
            if (avg >= 10) color = "success";
            else if (avg >= 7) color = "primary";
            else if (avg >= 4) color = "warning";
            else if (avg > 0) color = "danger";

            List<Integer> allGrades = records.stream()
                    .filter(r -> r.getGrade() != null)
                    .map(LessonRecord::getGrade)
                    .collect(Collectors.toList());
            Collections.reverse(allGrades);

            long presentCount = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (!records.isEmpty()) ? (int) ((presentCount * 100) / records.size()) : 0;

            String targetLabel = en.isGroupEnrollment()
                    ? "[Група] " + en.getStudyGroup().getName()
                    : en.getTargetDisplayName();

            gradebook.add(new StudentPerformanceDTO(
                    en.getId(),
                    targetLabel,
                    en.getSubject().getName(),
                    String.format("%.1f", avg),
                    color,
                    sessions.size(),
                    allGrades,
                    attendancePct
            ));
        }

        Comparator<StudentPerformanceDTO> comparator = switch (sort) {
            case "attendance" -> Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            case "grade" -> Comparator.comparingDouble(dto ->
                    Double.parseDouble(dto.getAverageGrade().replace(',', '.'))
            );
            default -> Comparator.comparing(StudentPerformanceDTO::getStudentName);
        };

        if ("desc".equalsIgnoreCase(dir)) {
            comparator = comparator.reversed();
        }
        gradebook.sort(comparator);

        model.addAttribute("gradebook", gradebook);
        model.addAttribute("curatedGroups", groupRepo.findByCuratorIdAndIsActiveTrue(user.getId()));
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
        model.addAttribute("curatedGroups", groupRepo.findByCuratorIdAndIsActiveTrue(user.getId()));

        if (enrollmentId == null && !enrollments.isEmpty()) {
            enrollmentId = enrollments.get(0).getId();
        }

        if (enrollmentId != null) {
            Enrollment selectedEnrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
            model.addAttribute("selectedEnrollment", selectedEnrollment);
            model.addAttribute("selectedEnrollmentId", enrollmentId);

            boolean isGroup = selectedEnrollment != null && selectedEnrollment.isGroupEnrollment();
            model.addAttribute("isGroupEnrollment", isGroup);

            Sort.Direction direction = dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
            LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
            LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

            String sortProp = switch (sort) {
                case "grade" -> "grade";
                case "lessonType" -> "session.lessonType";
                case "isPresent" -> "isPresent";
                default -> "session.lessonDate";
            };
            Sort sortObj = Sort.by(direction, sortProp);

            List<LessonRecord> records = recordRepo.findWithFilters(enrollmentId, type, from, to, sortObj);
            model.addAttribute("lessons", records);

            Sort sessionSort = Sort.by(direction, "lessonType".equals(sort) ? "lessonType" : "lessonDate");
            List<LessonSession> sessions = sessionRepo.findSessionsWithFilters(enrollmentId, type, from, to, sessionSort);
            for (LessonSession s : sessions) {
                s.getRecords().sort(Comparator.comparing(r -> r.getStudent().getFullName()));
            }
            model.addAttribute("sessions", sessions);

            if (isGroup && selectedEnrollment.getStudyGroup() != null) {
                StudyGroup groupWithStudents = groupRepo.findByIdWithStudents(selectedEnrollment.getStudyGroup().getId())
                        .orElse(selectedEnrollment.getStudyGroup());
                List<User> groupStudents = new ArrayList<>(groupWithStudents.getStudents());
                groupStudents.sort(Comparator.comparing(User::getFullName));
                model.addAttribute("groupStudents", groupStudents);
            } else {
                model.addAttribute("groupStudents", Collections.emptyList());
            }

            double averageGrade = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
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

            long totalLessons = sessions.size();
            long gradedLessons = records.stream().filter(r -> r.getGrade() != null).count();
            model.addAttribute("totalLessons", totalLessons);
            model.addAttribute("gradedLessons", gradedLessons);

            long presentCount = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (!records.isEmpty()) ? (int) ((presentCount * 100) / records.size()) : 0;
            model.addAttribute("attendancePct", attendancePct);

            long cntPractical = sessions.stream().filter(s -> "PRACTICAL".equals(s.getLessonType())).count();
            long cntTheory = sessions.stream().filter(s -> "THEORY".equals(s.getLessonType())).count();
            long cntConcert = sessions.stream().filter(s -> "CONCERT".equals(s.getLessonType())).count();
            long cntExam = sessions.stream().filter(s -> "EXAM".equals(s.getLessonType())).count();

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
            model.addAttribute("sessions", Collections.emptyList());
            model.addAttribute("groupStudents", Collections.emptyList());
            model.addAttribute("isGroupEnrollment", false);
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("totalLessons", 0);
            model.addAttribute("attendancePct", 0);
        }

        return "teacher-dashboard";
    }

    @PostMapping("/lesson/save")
    @Transactional
    public String saveLesson(
            @RequestParam(required = false) Integer id,
            @RequestParam Integer enrollmentId,
            @RequestParam LocalDateTime lessonDate,
            @RequestParam(defaultValue = "PRACTICAL") String lessonType,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String homework,
            @RequestParam(required = false) Integer grade,
            @RequestParam(value = "isPresent", defaultValue = "false") Boolean isPresent,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElseThrow();
        Integer normalizedGrade = (grade != null && grade == 0) ? null : grade;

        boolean isNew = (id == null);
        LessonSession lessonSession;
        LessonRecord record;

        if (isNew) {
            lessonSession = new LessonSession();
            lessonSession.setEnrollment(enrollment);
            lessonSession.setLessonDate(lessonDate);
            lessonSession.setLessonType(lessonType);
            lessonSession.setTopic(topic);
            lessonSession.setHomework(homework);

            record = new LessonRecord();
            record.setStudent(enrollment.getStudent());
            record.setGrade(normalizedGrade);
            record.setIsPresent(isPresent);
            lessonSession.addRecord(record);
        } else {
            record = recordRepo.findById(id).orElseThrow();
            lessonSession = record.getSession();
            lessonSession.setLessonDate(lessonDate);
            lessonSession.setLessonType(lessonType);
            lessonSession.setTopic(topic);
            lessonSession.setHomework(homework);

            record.setGrade(normalizedGrade);
            record.setIsPresent(isPresent);
        }

        LessonSession savedSession = sessionRepo.save(lessonSession);

        String action = isNew ? "додав нове заняття" : "оновив дані заняття";
        String dateStr = savedSession.getLessonDate() != null
                ? savedSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                : "без дати";

        String auditMsg = String.format("Вчитель %s %s для учня %s. Предмет: %s. Тема: %s (%s).",
                teacher.getFullName(), action, record.getStudent().getFullName(),
                enrollment.getSubject().getName(), savedSession.getTopic(), dateStr);

        if (normalizedGrade != null) {
            auditMsg += " Виставлено оцінку: " + normalizedGrade + ".";
        } else if (Boolean.FALSE.equals(isPresent)) {
            auditMsg += " Відмічено пропуск (Н).";
        }

        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        if (normalizedGrade != null) {
            String studentId = String.valueOf(record.getStudent().getId());
            String subjectName = enrollment.getSubject().getName();
            String studentMsg = String.format("Вчитель %s виставив вам оцінку %d з предмету «%s» (Тема: %s).",
                    teacher.getFullName(), normalizedGrade, subjectName, savedSession.getTopic());

            rabbitTemplate.convertAndSend("student-notifications-queue", studentId + ":" + studentMsg);
        }

        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }

    @PostMapping("/group-lesson/save")
    @Transactional
    public String saveGroupLesson(
            @RequestParam(required = false) Integer sessionId,
            @RequestParam Integer enrollmentId,
            @RequestParam LocalDateTime lessonDate,
            @RequestParam(defaultValue = "THEORY") String lessonType,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String homework,
            @RequestParam List<Integer> studentIds,
            @RequestParam(required = false) List<Integer> grades,
            @RequestParam(required = false) List<Integer> presentStudentIds,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) return "redirect:/login";

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElseThrow();
        boolean isNew = (sessionId == null);

        LessonSession lessonSession;
        Map<Integer, LessonRecord> existingRecordsByStudent = new HashMap<>();

        if (isNew) {
            lessonSession = new LessonSession();
            lessonSession.setEnrollment(enrollment);
        } else {
            lessonSession = sessionRepo.findByIdWithRecords(sessionId).orElseThrow();
            for (LessonRecord existing : lessonSession.getRecords()) {
                existingRecordsByStudent.put(existing.getStudent().getId(), existing);
            }
        }

        lessonSession.setLessonDate(lessonDate);
        lessonSession.setLessonType(lessonType);
        lessonSession.setTopic(topic);
        lessonSession.setHomework(homework);

        List<String> gradeNotifications = new ArrayList<>();

        for (int i = 0; i < studentIds.size(); i++) {
            Integer studentId = studentIds.get(i);
            User student = userRepo.findById(studentId).orElse(null);
            if (student == null) continue;

            Integer gradeVal = (grades != null && i < grades.size()) ? grades.get(i) : null;
            if (gradeVal != null && gradeVal == 0) {
                gradeVal = null;
            }
            boolean present = presentStudentIds != null && presentStudentIds.contains(studentId);

            LessonRecord record = existingRecordsByStudent.get(studentId);
            Integer oldGrade = (record != null) ? record.getGrade() : null;

            if (record == null) {
                record = new LessonRecord();
                record.setStudent(student);
                lessonSession.addRecord(record);
            }

            record.setGrade(gradeVal);
            record.setIsPresent(present);

            if (gradeVal != null && !Objects.equals(oldGrade, gradeVal)) {
                String studentMsg = String.format("Вчитель %s виставив вам оцінку %d з предмету «%s» (Групове заняття: %s).",
                        teacher.getFullName(), gradeVal, enrollment.getSubject().getName(),
                        topic != null && !topic.isBlank() ? topic : "без теми");
                gradeNotifications.add(student.getId() + ":" + studentMsg);
            }
        }

        LessonSession savedSession = sessionRepo.save(lessonSession);

        String actionText = isNew ? "провів групове заняття" : "оновив відомість групового заняття";
        String dateStr = savedSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        String auditMsg = String.format("Вчитель %s %s для «%s». Предмет: %s. Тема: %s (%s).",
                teacher.getFullName(), actionText, enrollment.getTargetDisplayName(),
                enrollment.getSubject().getName(), savedSession.getTopic(), dateStr);
        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        for (String payload : gradeNotifications) {
            rabbitTemplate.convertAndSend("student-notifications-queue", payload);
        }

        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }
}