package com.musicschool.diary.controller;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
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
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;
import com.musicschool.diary.repository.UserRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private static final Comparator<Enrollment> ENROLLMENT_JOURNAL_COMPARATOR = Comparator
            .comparingInt(Enrollment::getJournalOrder)
            .thenComparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null
                    ? en.getSubject().getName()
                    : "", String.CASE_INSENSITIVE_ORDER);

    private final EnrollmentRepository enrollmentRepo;
    private final LessonSessionRepository sessionRepo;
    private final LessonRecordRepository recordRepo;
    private final StudyGroupRepository groupRepo;
    private final UserRepository userRepo;
    private final TeacherSubstitutionRepository substitutionRepo;
    private final ScheduleSlotRepository scheduleSlotRepo;
    private final RabbitTemplate rabbitTemplate;

    public TeacherController(EnrollmentRepository enrollmentRepo,
                             LessonSessionRepository sessionRepo,
                             LessonRecordRepository recordRepo,
                             StudyGroupRepository groupRepo,
                             UserRepository userRepo,
                             TeacherSubstitutionRepository substitutionRepo,
                             ScheduleSlotRepository scheduleSlotRepo,
                             RabbitTemplate rabbitTemplate) {
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.recordRepo = recordRepo;
        this.groupRepo = groupRepo;
        this.userRepo = userRepo;
        this.substitutionRepo = substitutionRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.rabbitTemplate = rabbitTemplate;
    }

    private boolean isOriginalTeacher(Enrollment enrollment, User teacher) {
        return enrollment != null
                && enrollment.getTeacher() != null
                && teacher != null
                && Objects.equals(enrollment.getTeacher().getId(), teacher.getId());
    }

    private boolean hasActiveSubstitutionOnDate(Integer enrollmentId, Integer teacherId, LocalDate targetDate) {
        if (enrollmentId == null || teacherId == null || targetDate == null) {
            return false;
        }
        return !substitutionRepo
                .findActiveForEnrollmentAndSubstitute(enrollmentId, teacherId, targetDate)
                .isEmpty();
    }

    private boolean canAccessEnrollmentOnDate(Enrollment enrollment, User teacher, LocalDate targetDate) {
        if (enrollment == null || teacher == null) {
            return false;
        }
        return isOriginalTeacher(enrollment, teacher)
                || hasActiveSubstitutionOnDate(enrollment.getId(), teacher.getId(), targetDate);
    }

    private School resolveTeacherSchool(User teacher,
                                       List<Enrollment> ownEnrollments,
                                       List<Enrollment> substituteEnrollments,
                                       Enrollment selectedEnrollment) {
        if (selectedEnrollment != null && selectedEnrollment.getSchool() != null) {
            return selectedEnrollment.getSchool();
        }
        if (ownEnrollments != null) {
            for (Enrollment en : ownEnrollments) {
                if (en != null && en.getSchool() != null) {
                    return en.getSchool();
                }
            }
        }
        if (substituteEnrollments != null) {
            for (Enrollment en : substituteEnrollments) {
                if (en != null && en.getSchool() != null) {
                    return en.getSchool();
                }
            }
        }
        return teacher != null ? teacher.getSchool() : null;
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
            LocalDate checkDate = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().toLocalDate()
                    : LocalDate.now();

            if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
                return "redirect:/teacher/dashboard?error=access_denied";
            }

            boolean isSubstitute = !isOriginalTeacher(enrollment, teacher);
            String subNote = isSubstitute
                    ? " (на заміні вчителя " + enrollment.getTeacherDisplayName() + ")"
                    : "";

            String dateStr = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                    : "без дати";

            String auditMsg = String.format("Вчитель %s%s видалив заняття (%s). Предмет: %s. Тема: %s (%s).",
                    teacher.getFullName(),
                    subNote,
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
            LocalDate checkDate = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().toLocalDate()
                    : LocalDate.now();

            if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
                return "redirect:/teacher/dashboard?error=access_denied";
            }

            boolean isSubstitute = !isOriginalTeacher(enrollment, teacher);
            String subNote = isSubstitute
                    ? " (на заміні вчителя " + enrollment.getTeacherDisplayName() + ")"
                    : "";

            String dateStr = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                    : "без дати";

            String auditMsg = String.format("Вчитель %s%s видалив групове заняття для %s. Предмет: %s. Тема: %s (%s).",
                    teacher.getFullName(),
                    subNote,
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
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(defaultValue = "ALL") String scope,
            @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());

        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> activeSubstitutions =
                substitutionRepo.findActiveForSubstituteTeacher(user.getId(), LocalDate.now());

        List<Enrollment> substituteEnrollments = activeSubstitutions.stream()
                .map(TeacherSubstitution::getEnrollment)
                .filter(Objects::nonNull)
                .filter(en -> !isOriginalTeacher(en, user))
                .sorted(ENROLLMENT_JOURNAL_COMPARATOR)
                .collect(Collectors.toList());

        List<Integer> substituteEnrollmentIds = substituteEnrollments.stream()
                .map(Enrollment::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        model.addAttribute("ownEnrollments", ownEnrollments);
        model.addAttribute("substituteEnrollments", substituteEnrollments);
        model.addAttribute("substituteEnrollmentIds", substituteEnrollmentIds);
        model.addAttribute("activeSubstitutions", activeSubstitutions);
        model.addAttribute("school", resolveTeacherSchool(user, ownEnrollments, substituteEnrollments, null));
        model.addAttribute("selectedEnrollmentId", enrollmentId);
        model.addAttribute("scope", scope);

        Map<Integer, Enrollment> combinedEnrollmentsMap = new LinkedHashMap<>();
        String normalizedScope = scope != null ? scope.toUpperCase() : "ALL";

        if (!"SUBSTITUTE".equals(normalizedScope)) {
            for (Enrollment en : ownEnrollments) {
                if (en != null && en.getId() != null) {
                    combinedEnrollmentsMap.put(en.getId(), en);
                }
            }
        }
        if (!"OWN".equals(normalizedScope)) {
            for (Enrollment en : substituteEnrollments) {
                if (en != null && en.getId() != null) {
                    combinedEnrollmentsMap.putIfAbsent(en.getId(), en);
                }
            }
        }

        List<StudentPerformanceDTO> gradebook = new ArrayList<>();

        for (Enrollment en : combinedEnrollmentsMap.values()) {
            if (enrollmentId != null && !Objects.equals(en.getId(), enrollmentId)) {
                continue;
            }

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

            boolean isSub = !isOriginalTeacher(en, user);
            String targetLabel = (isSub ? "[Заміна] " : "") + (en.isGroupEnrollment()
                    ? "[Група] " + en.getStudyGroup().getName()
                    : en.getTargetDisplayName());

            String subjectLabel = isSub && en.getTeacher() != null
                    ? en.getSubject().getName() + " (осн. " + en.getTeacher().getFullName() + ")"
                    : en.getSubject().getName();

            gradebook.add(new StudentPerformanceDTO(
                    en.getId(),
                    targetLabel,
                    subjectLabel,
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

    @GetMapping("/schedule")
    public String schedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now();
        LocalDate referenceDate = (date != null) ? date : today;
        LocalDate weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> todaySubstitutions =
                substitutionRepo.findActiveForSubstituteTeacher(user.getId(), today);

        List<Enrollment> todaySubstituteEnrollments = todaySubstitutions.stream()
                .map(TeacherSubstitution::getEnrollment)
                .filter(Objects::nonNull)
                .filter(en -> !isOriginalTeacher(en, user))
                .sorted(ENROLLMENT_JOURNAL_COMPARATOR)
                .collect(Collectors.toList());

        List<ScheduleDayView> weekDays = buildWeeklySchedule(user, ownEnrollments, weekStart);

        long totalLessonsCount = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(s -> !s.isReplacedByOther())
                .count();

        long substituteLessonsCount = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(ScheduleSlotView::isSubstituteForOther)
                .count();

        long replacedLessonsCount = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(ScheduleSlotView::isReplacedByOther)
                .count();

        long totalMinutes = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(s -> !s.isReplacedByOther() && s.getStartTime() != null && s.getEndTime() != null)
                .mapToLong(s -> Math.max(0, Duration.between(s.getStartTime(), s.getEndTime()).toMinutes()))
                .sum();

        String formattedDuration = (totalMinutes / 60) + " год " + (totalMinutes % 60) + " хв";

        boolean hasSundayLessons = weekDays.stream()
                .filter(d -> d.getDayOfWeek() == DayOfWeek.SUNDAY)
                .anyMatch(d -> !d.getSlots().isEmpty());

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());
        model.addAttribute("school", resolveTeacherSchool(user, ownEnrollments, todaySubstituteEnrollments, null));
        model.addAttribute("activeSubstitutions", todaySubstitutions);
        model.addAttribute("curatedGroups", groupRepo.findByCuratorIdAndIsActiveTrue(user.getId()));

        model.addAttribute("today", today);
        model.addAttribute("referenceDate", referenceDate);
        model.addAttribute("weekStart", weekStart);
        model.addAttribute("weekEnd", weekEnd);
        model.addAttribute("prevWeekDate", weekStart.minusWeeks(1));
        model.addAttribute("nextWeekDate", weekStart.plusWeeks(1));
        model.addAttribute("isCurrentWeek", weekStart.equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));

        model.addAttribute("weekDays", weekDays);
        model.addAttribute("hasSundayLessons", hasSundayLessons);
        model.addAttribute("totalLessonsCount", totalLessonsCount);
        model.addAttribute("substituteLessonsCount", substituteLessonsCount);
        model.addAttribute("replacedLessonsCount", replacedLessonsCount);
        model.addAttribute("formattedDuration", formattedDuration);

        return "teacher-schedule";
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
        model.addAttribute("currentTeacherId", user.getId());

        LocalDate today = LocalDate.now();
        List<Enrollment> enrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        enrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> activeSubstitutions =
                substitutionRepo.findActiveForSubstituteTeacher(user.getId(), today);

        List<Enrollment> substituteEnrollments = activeSubstitutions.stream()
                .map(TeacherSubstitution::getEnrollment)
                .filter(Objects::nonNull)
                .filter(en -> !isOriginalTeacher(en, user))
                .sorted(ENROLLMENT_JOURNAL_COMPARATOR)
                .collect(Collectors.toList());

        List<Integer> substituteEnrollmentIds = substituteEnrollments.stream()
                .map(Enrollment::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        model.addAttribute("enrollments", enrollments);
        model.addAttribute("ownEnrollments", enrollments);
        model.addAttribute("substituteEnrollments", substituteEnrollments);
        model.addAttribute("substituteEnrollmentIds", substituteEnrollmentIds);
        model.addAttribute("activeSubstitutions", activeSubstitutions);
        model.addAttribute("curatedGroups", groupRepo.findByCuratorIdAndIsActiveTrue(user.getId()));

        List<ScheduleDayView> currentWeekDays = buildWeeklySchedule(user, enrollments, today);
        ScheduleDayView todaySchedule = currentWeekDays.stream()
                .filter(d -> d.getDate().equals(today))
                .findFirst()
                .orElse(null);
        model.addAttribute("todaySchedule", todaySchedule);

        if (enrollmentId == null) {
            if (!enrollments.isEmpty()) {
                enrollmentId = enrollments.get(0).getId();
            } else if (!substituteEnrollments.isEmpty()) {
                enrollmentId = substituteEnrollments.get(0).getId();
            }
        }

        Enrollment selectedEnrollment = (enrollmentId != null)
                ? enrollmentRepo.findById(enrollmentId).orElse(null)
                : null;

        model.addAttribute("school", resolveTeacherSchool(user, enrollments, substituteEnrollments, selectedEnrollment));

        if (selectedEnrollment != null) {
            if (!canAccessEnrollmentOnDate(selectedEnrollment, user, today)) {
                return "redirect:/teacher/dashboard?error=access_denied";
            }

            boolean isSubstituteMode = !isOriginalTeacher(selectedEnrollment, user);
            TeacherSubstitution currentSubstitution = null;
            if (isSubstituteMode) {
                currentSubstitution = activeSubstitutions.stream()
                        .filter(s -> s.getEnrollment() != null && Objects.equals(s.getEnrollment().getId(), selectedEnrollment.getId()))
                        .findFirst()
                        .orElse(null);
            }

            String subMinDateTime = (isSubstituteMode && currentSubstitution != null && currentSubstitution.getStartDate() != null)
                    ? currentSubstitution.getStartDate().atStartOfDay().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
                    : null;
            String subMaxDateTime = (isSubstituteMode && currentSubstitution != null && currentSubstitution.getEndDate() != null)
                    ? currentSubstitution.getEndDate().atTime(23, 59).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
                    : null;

            model.addAttribute("selectedEnrollment", selectedEnrollment);
            model.addAttribute("selectedEnrollmentId", enrollmentId);
            model.addAttribute("isSubstituteMode", isSubstituteMode);
            model.addAttribute("currentSubstitution", currentSubstitution);
            model.addAttribute("currentActiveSubstitution", currentSubstitution);
            model.addAttribute("subMinDateTime", subMinDateTime);
            model.addAttribute("subMaxDateTime", subMaxDateTime);

            boolean isGroup = selectedEnrollment.isGroupEnrollment();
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
                // У класному журналі відображаються лише учні очної форми навчання (ONSITE)
                List<User> groupStudents = new ArrayList<>(groupWithStudents.getOnsiteStudents());
                groupStudents.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));
                model.addAttribute("groupStudents", groupStudents);
                model.addAttribute("individualStudentsCount", groupWithStudents.getIndividualStudents().size());
            } else {
                model.addAttribute("groupStudents", Collections.emptyList());
                model.addAttribute("individualStudentsCount", 0);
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
            model.addAttribute("selectedEnrollment", null);
            model.addAttribute("selectedEnrollmentId", null);
            model.addAttribute("lessons", Collections.emptyList());
            model.addAttribute("sessions", Collections.emptyList());
            model.addAttribute("groupStudents", Collections.emptyList());
            model.addAttribute("individualStudentsCount", 0);
            model.addAttribute("isGroupEnrollment", false);
            model.addAttribute("isSubstituteMode", false);
            model.addAttribute("currentSubstitution", null);
            model.addAttribute("currentActiveSubstitution", null);
            model.addAttribute("subMinDateTime", null);
            model.addAttribute("subMaxDateTime", null);
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("totalLessons", 0);
            model.addAttribute("gradedLessons", 0);
            model.addAttribute("attendancePct", 0);
            model.addAttribute("cntPractical", 0);
            model.addAttribute("cntTheory", 0);
            model.addAttribute("cntConcert", 0);
            model.addAttribute("cntExam", 0);
            model.addAttribute("sortField", sort);
            model.addAttribute("sortDir", dir);
            model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");
            model.addAttribute("filterDateFrom", dateFrom);
            model.addAttribute("filterDateTo", dateTo);
            model.addAttribute("filterType", type);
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
        LocalDate checkDate = (lessonDate != null) ? lessonDate.toLocalDate() : LocalDate.now();

        if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
            return "redirect:/teacher/dashboard?error=access_denied";
        }

        boolean isSubstitute = !isOriginalTeacher(enrollment, teacher);
        Integer normalizedGrade = (grade != null && grade == 0) ? null : grade;

        boolean isNew = (id == null);
        LessonSession lessonSession;
        LessonRecord record;

        if (isNew) {
            lessonSession = new LessonSession();
            lessonSession.setEnrollment(enrollment);
            lessonSession.setConductedByTeacher(teacher);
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
            if (lessonSession.getConductedByTeacher() == null) {
                lessonSession.setConductedByTeacher(teacher);
            }
            lessonSession.setLessonDate(lessonDate);
            lessonSession.setLessonType(lessonType);
            lessonSession.setTopic(topic);
            lessonSession.setHomework(homework);

            record.setGrade(normalizedGrade);
            record.setIsPresent(isPresent);
        }

        LessonSession savedSession = sessionRepo.save(lessonSession);

        String action = isNew ? "додав нове заняття" : "оновив дані заняття";
        String subNote = isSubstitute
                ? " (на заміні вчителя " + enrollment.getTeacherDisplayName() + ")"
                : "";
        String dateStr = savedSession.getLessonDate() != null
                ? savedSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                : "без дати";

        String auditMsg = String.format("Вчитель %s%s %s для учня %s. Предмет: %s. Тема: %s (%s).",
                teacher.getFullName(), subNote, action, record.getStudent().getFullName(),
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
            String studentMsg = String.format("Вчитель %s%s виставив вам оцінку %d з предмету «%s» (Тема: %s).",
                    teacher.getFullName(), isSubstitute ? " (заміна)" : "",
                    normalizedGrade, subjectName, savedSession.getTopic());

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
        LocalDate checkDate = (lessonDate != null) ? lessonDate.toLocalDate() : LocalDate.now();

        if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
            return "redirect:/teacher/dashboard?error=access_denied";
        }

        boolean isSubstitute = !isOriginalTeacher(enrollment, teacher);
        boolean isNew = (sessionId == null);

        Set<Integer> allowedOnsiteIds = null;
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup loadedGroup = groupRepo.findByIdWithStudents(enrollment.getStudyGroup().getId())
                    .orElse(enrollment.getStudyGroup());
            allowedOnsiteIds = loadedGroup.getOnsiteStudents().stream()
                    .map(User::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
        }

        LessonSession lessonSession;
        Map<Integer, LessonRecord> existingRecordsByStudent = new HashMap<>();

        if (isNew) {
            lessonSession = new LessonSession();
            lessonSession.setEnrollment(enrollment);
            lessonSession.setConductedByTeacher(teacher);
        } else {
            lessonSession = sessionRepo.findByIdWithRecords(sessionId).orElseThrow();
            if (lessonSession.getConductedByTeacher() == null) {
                lessonSession.setConductedByTeacher(teacher);
            }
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
            if (allowedOnsiteIds != null && !allowedOnsiteIds.contains(studentId)
                    && !existingRecordsByStudent.containsKey(studentId)) {
                continue;
            }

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
                String studentMsg = String.format("Вчитель %s%s виставив вам оцінку %d з предмету «%s» (Групове заняття: %s).",
                        teacher.getFullName(), isSubstitute ? " (заміна)" : "",
                        gradeVal, enrollment.getSubject().getName(),
                        topic != null && !topic.isBlank() ? topic : "без теми");
                gradeNotifications.add(student.getId() + ":" + studentMsg);
            }
        }

        LessonSession savedSession = sessionRepo.save(lessonSession);

        String actionText = isNew ? "провів групове заняття" : "оновив відомість групового заняття";
        String subNote = isSubstitute
                ? " (на заміні вчителя " + enrollment.getTeacherDisplayName() + ")"
                : "";
        String dateStr = savedSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        String auditMsg = String.format("Вчитель %s%s %s для «%s». Предмет: %s. Тема: %s (%s).",
                teacher.getFullName(), subNote, actionText, enrollment.getTargetDisplayName(),
                enrollment.getSubject().getName(), savedSession.getTopic(), dateStr);
        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        for (String payload : gradeNotifications) {
            rabbitTemplate.convertAndSend("student-notifications-queue", payload);
        }

        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
    }

    private List<ScheduleDayView> buildWeeklySchedule(User teacher,
                                                      List<Enrollment> ownEnrollments,
                                                      LocalDate anyDateInWeek) {
        LocalDate weekStart = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate today = LocalDate.now();

        List<TeacherSubstitution> incomingSubstitutions =
                substitutionRepo.findActiveForSubstitutesInRange(teacher.getId(), weekStart, weekEnd);

        Set<Integer> ownEnrollmentIds = new LinkedHashSet<>();
        if (ownEnrollments != null) {
            for (Enrollment en : ownEnrollments) {
                if (en != null && en.getId() != null) {
                    ownEnrollmentIds.add(en.getId());
                }
            }
        }

        Set<Integer> allEnrollmentIds = new LinkedHashSet<>(ownEnrollmentIds);
        for (TeacherSubstitution sub : incomingSubstitutions) {
            if (sub.getEnrollment() != null && sub.getEnrollment().getId() != null) {
                allEnrollmentIds.add(sub.getEnrollment().getId());
            }
        }

        List<ScheduleSlot> allSlots = allEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(new ArrayList<>(allEnrollmentIds));

        List<TeacherSubstitution> outgoingSubstitutions = ownEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : substitutionRepo.findActiveForEnrollmentsInRange(new ArrayList<>(ownEnrollmentIds), weekStart, weekEnd);

        List<ScheduleDayView> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate currentDate = weekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();
            List<ScheduleSlotView> daySlots = new ArrayList<>();

            for (ScheduleSlot slot : allSlots) {
                if (!slot.isActiveOnDate(currentDate)) {
                    continue;
                }

                Enrollment en = slot.getEnrollment();
                if (en == null) {
                    continue;
                }

                if (isOriginalTeacher(en, teacher)) {
                    TeacherSubstitution coveringSub = outgoingSubstitutions.stream()
                            .filter(ts -> ts.getEnrollment() != null
                                    && Objects.equals(ts.getEnrollment().getId(), en.getId())
                                    && ts.getSubstituteTeacher() != null
                                    && !Objects.equals(ts.getSubstituteTeacher().getId(), teacher.getId())
                                    && !currentDate.isBefore(ts.getStartDate())
                                    && !currentDate.isAfter(ts.getEndDate()))
                            .findFirst()
                            .orElse(null);

                    boolean replaced = (coveringSub != null);
                    String partnerName = replaced ? coveringSub.getSubstituteTeacher().getFullName() : null;
                    String reason = replaced ? coveringSub.getReason() : null;

                    daySlots.add(new ScheduleSlotView(
                            slot.getId(),
                            en.getId(),
                            slot.getLessonNumber(),
                            slot.getStartTime(),
                            slot.getEndTime(),
                            slot.getRoom(),
                            slot.getLessonType(),
                            en.getSubject() != null ? en.getSubject().getName() : "Предмет",
                            en.getTargetDisplayName(),
                            en.isGroupEnrollment(),
                            false,
                            replaced,
                            partnerName,
                            reason
                    ));
                } else {
                    TeacherSubstitution activeIncoming = incomingSubstitutions.stream()
                            .filter(ts -> ts.getEnrollment() != null
                                    && Objects.equals(ts.getEnrollment().getId(), en.getId())
                                    && !currentDate.isBefore(ts.getStartDate())
                                    && !currentDate.isAfter(ts.getEndDate()))
                            .findFirst()
                            .orElse(null);

                    if (activeIncoming != null) {
                        String originalName = activeIncoming.getOriginalTeacher() != null
                                ? activeIncoming.getOriginalTeacher().getFullName()
                                : en.getTeacherDisplayName();

                        daySlots.add(new ScheduleSlotView(
                                slot.getId(),
                                en.getId(),
                                slot.getLessonNumber(),
                                slot.getStartTime(),
                                slot.getEndTime(),
                                slot.getRoom(),
                                slot.getLessonType(),
                                en.getSubject() != null ? en.getSubject().getName() : "Предмет",
                                en.getTargetDisplayName(),
                                en.isGroupEnrollment(),
                                true,
                                false,
                                originalName,
                                activeIncoming.getReason()
                        ));
                    }
                }
            }

            daySlots.sort(Comparator
                    .comparing(ScheduleSlotView::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(ScheduleSlotView::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder())));

            days.add(new ScheduleDayView(
                    dow,
                    getUkrainianDayName(dow),
                    getUkrainianShortDayName(dow),
                    currentDate,
                    currentDate.equals(today),
                    daySlots
            ));
        }

        return days;
    }

    private String getUkrainianDayName(DayOfWeek dow) {
        return switch (dow) {
            case MONDAY -> "Понеділок";
            case TUESDAY -> "Вівторок";
            case WEDNESDAY -> "Середа";
            case THURSDAY -> "Четвер";
            case FRIDAY -> "П'ятниця";
            case SATURDAY -> "Субота";
            case SUNDAY -> "Неділя";
        };
    }

    private String getUkrainianShortDayName(DayOfWeek dow) {
        return switch (dow) {
            case MONDAY -> "Пн";
            case TUESDAY -> "Вт";
            case WEDNESDAY -> "Ср";
            case THURSDAY -> "Чт";
            case FRIDAY -> "Пт";
            case SATURDAY -> "Сб";
            case SUNDAY -> "Нд";
        };
    }

    public static class ScheduleDayView {
        private final DayOfWeek dayOfWeek;
        private final String dayName;
        private final String shortDayName;
        private final LocalDate date;
        private final boolean today;
        private final List<ScheduleSlotView> slots;

        public ScheduleDayView(DayOfWeek dayOfWeek,
                               String dayName,
                               String shortDayName,
                               LocalDate date,
                               boolean today,
                               List<ScheduleSlotView> slots) {
            this.dayOfWeek = dayOfWeek;
            this.dayName = dayName;
            this.shortDayName = shortDayName;
            this.date = date;
            this.today = today;
            this.slots = slots;
        }

        public DayOfWeek getDayOfWeek() { return dayOfWeek; }
        public String getDayName() { return dayName; }
        public String getShortDayName() { return shortDayName; }
        public LocalDate getDate() { return date; }
        public boolean isToday() { return today; }
        public List<ScheduleSlotView> getSlots() { return slots; }
    }

    public static class ScheduleSlotView {
        private final Integer slotId;
        private final Integer enrollmentId;
        private final Integer lessonNumber;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final String room;
        private final String lessonType;
        private final String subjectName;
        private final String targetName;
        private final boolean groupEnrollment;
        private final boolean substituteForOther;
        private final boolean replacedByOther;
        private final String partnerTeacherName;
        private final String substitutionReason;

        public ScheduleSlotView(Integer slotId,
                                Integer enrollmentId,
                                Integer lessonNumber,
                                LocalTime startTime,
                                LocalTime endTime,
                                String room,
                                String lessonType,
                                String subjectName,
                                String targetName,
                                boolean groupEnrollment,
                                boolean substituteForOther,
                                boolean replacedByOther,
                                String partnerTeacherName,
                                String substitutionReason) {
            this.slotId = slotId;
            this.enrollmentId = enrollmentId;
            this.lessonNumber = lessonNumber;
            this.startTime = startTime;
            this.endTime = endTime;
            this.room = room;
            this.lessonType = lessonType;
            this.subjectName = subjectName;
            this.targetName = targetName;
            this.groupEnrollment = groupEnrollment;
            this.substituteForOther = substituteForOther;
            this.replacedByOther = replacedByOther;
            this.partnerTeacherName = partnerTeacherName;
            this.substitutionReason = substitutionReason;
        }

        public Integer getSlotId() { return slotId; }
        public Integer getEnrollmentId() { return enrollmentId; }
        public Integer getLessonNumber() { return lessonNumber; }
        public LocalTime getStartTime() { return startTime; }
        public LocalTime getEndTime() { return endTime; }
        public String getRoom() { return room; }
        public String getLessonType() { return lessonType; }
        public String getSubjectName() { return subjectName; }
        public String getTargetName() { return targetName; }
        public boolean isGroupEnrollment() { return groupEnrollment; }
        public boolean isSubstituteForOther() { return substituteForOther; }
        public boolean isReplacedByOther() { return replacedByOther; }
        public String getPartnerTeacherName() { return partnerTeacherName; }
        public String getSubstitutionReason() { return substitutionReason; }
    }
}