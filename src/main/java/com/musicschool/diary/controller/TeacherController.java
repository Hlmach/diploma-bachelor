package com.musicschool.diary.controller;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.musicschool.diary.dto.EffectiveLessonTypeDto;
import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolBell;
import com.musicschool.diary.entity.SchoolShift;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.SchoolBellRepository;
import com.musicschool.diary.repository.SchoolShiftRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.AcademicCalendarService;
import com.musicschool.diary.service.LessonTypeResolverService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private static final Set<String> ABSENCE_CODES = Set.of("Н", "ХВ", "ПП");
    private static final Set<String> NUS_LEVELS = Set.of("В", "Д", "С", "П");
    private static final Set<String> SUMMARY_STATUS_CODES = Set.of("Н/А", "ЗВ", "ЗАР");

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
    private final AcademicCalendarService academicCalendarService;
    private final AcademicYearRepository academicYearRepo;
    private final SchoolBellRepository schoolBellRepo;
    private final SchoolShiftRepository schoolShiftRepo;
    private final LessonTypeResolverService lessonTypeResolver;
    private final RabbitTemplate rabbitTemplate;

    public TeacherController(EnrollmentRepository enrollmentRepo,
                             LessonSessionRepository sessionRepo,
                             LessonRecordRepository recordRepo,
                             StudyGroupRepository groupRepo,
                             UserRepository userRepo,
                             TeacherSubstitutionRepository substitutionRepo,
                             ScheduleSlotRepository scheduleSlotRepo,
                             AcademicCalendarService academicCalendarService,
                             AcademicYearRepository academicYearRepo,
                             SchoolBellRepository schoolBellRepo,
                             SchoolShiftRepository schoolShiftRepo,
                             LessonTypeResolverService lessonTypeResolver,
                             RabbitTemplate rabbitTemplate) {
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.recordRepo = recordRepo;
        this.groupRepo = groupRepo;
        this.userRepo = userRepo;
        this.substitutionRepo = substitutionRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.academicCalendarService = academicCalendarService;
        this.academicYearRepo = academicYearRepo;
        this.schoolBellRepo = schoolBellRepo;
        this.schoolShiftRepo = schoolShiftRepo;
        this.lessonTypeResolver = lessonTypeResolver;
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

    private List<User> resolveRosterForEnrollment(Enrollment enrollment) {
        if (enrollment == null) {
            return Collections.emptyList();
        }
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup groupWithStudents = groupRepo.findByIdWithStudents(enrollment.getStudyGroup().getId())
                    .orElse(enrollment.getStudyGroup());
            List<User> onsite = new ArrayList<>(groupWithStudents.getOnsiteStudents());
            onsite.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));
            return onsite;
        }
        if (enrollment.getStudent() != null) {
            return List.of(enrollment.getStudent());
        }
        return Collections.emptyList();
    }

    private List<StudyGroup> getCuratedGroupsSorted(Integer teacherId) {
        if (teacherId == null) {
            return Collections.emptyList();
        }
        List<StudyGroup> groups = new ArrayList<>(groupRepo.findByCuratorIdAndIsActiveTrue(teacherId));
        groups.sort(Comparator.comparing(StudyGroup::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return groups;
    }

    private void applyExplicitStatus(LessonSession lessonSession, String status) {
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if ("PLANNED".equals(normalized)) {
            lessonSession.markPlanned();
        } else if ("CONDUCTED".equals(normalized)) {
            lessonSession.markConducted();
        } else {
            lessonSession.setStatus(normalized);
        }
    }

    // =========================================================================
    // ОНОВЛЕННЯ ПРИЧИН ПРОПУСКІВ КЛАСНИМ КЕРІВНИКОМ
    // =========================================================================

    @PostMapping("/curator/attendance/reason")
    @Transactional
    public String updateCuratorAbsenceReason(
            @RequestParam Integer recordId,
            @RequestParam Integer groupId,
            @RequestParam(defaultValue = "Н") String reasonCode,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attTo,
            @RequestParam(required = false) Integer attStudentId,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup curatedGroup = getCuratedGroupsSorted(user.getId()).stream()
                .filter(g -> Objects.equals(g.getId(), groupId))
                .findFirst()
                .orElse(null);
        if (curatedGroup == null) {
            return "redirect:/teacher/curator?error=access_denied";
        }

        StudyGroup loadedGroup = groupRepo.findByIdWithStudents(curatedGroup.getId()).orElse(curatedGroup);
        Set<Integer> classStudentIds = new HashSet<>();
        loadedGroup.getOnsiteStudents().forEach(s -> { if (s.getId() != null) classStudentIds.add(s.getId()); });
        loadedGroup.getIndividualStudents().forEach(s -> { if (s.getId() != null) classStudentIds.add(s.getId()); });

        LessonRecord record = recordRepo.findById(recordId).orElse(null);
        if (record != null
                && Boolean.FALSE.equals(record.getIsPresent())
                && record.getStudent() != null
                && classStudentIds.contains(record.getStudent().getId())) {

            String normalizedCode = reasonCode != null ? reasonCode.trim().toUpperCase(Locale.ROOT) : "Н";
            if (!ABSENCE_CODES.contains(normalizedCode)) {
                normalizedCode = "Н";
            }

            String oldCode = record.getTeacherComment() != null ? record.getTeacherComment() : "Н";
            record.setTeacherComment(normalizedCode);
            recordRepo.save(record);

            if (!Objects.equals(oldCode, normalizedCode)) {
                LessonSession ls = record.getSession();
                String dateStr = (ls != null && ls.getLessonDate() != null)
                        ? ls.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                        : "";
                String subjName = (ls != null && ls.getEnrollment() != null && ls.getEnrollment().getSubject() != null)
                        ? ls.getEnrollment().getSubject().getName()
                        : "";
                String auditMsg = String.format(
                        "Класний керівник %s (%s) оновив причину пропуску учня %s (%s, %s): «%s» -> «%s».",
                        user.getFullName(),
                        loadedGroup.getName(),
                        record.getStudent().getFullName(),
                        subjName,
                        dateStr,
                        oldCode,
                        normalizedCode);
                rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
            }
        }

        StringBuilder redirectUrl = new StringBuilder("/teacher/curator?groupId=")
                .append(groupId)
                .append("&tab=attendance");
        if (termId != null) redirectUrl.append("&termId=").append(termId);
        if (attFrom != null) redirectUrl.append("&attFrom=").append(attFrom);
        if (attTo != null) redirectUrl.append("&attTo=").append(attTo);
        if (attStudentId != null) redirectUrl.append("&attStudentId=").append(attStudentId);

        return "redirect:" + redirectUrl;
    }

    @PostMapping("/curator/attendance/reason/ajax")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> updateCuratorAbsenceReasonAjax(
            @RequestBody Map<String, Object> payload,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "error", "Сесія завершена"));
        }

        Integer recordId = parseInteger(payload.get("recordId"));
        Integer groupId = parseInteger(payload.get("groupId"));
        String rawCode = payload.get("reasonCode") != null
                ? String.valueOf(payload.get("reasonCode")).trim().toUpperCase(Locale.ROOT)
                : "Н";

        if (recordId == null || groupId == null || !ABSENCE_CODES.contains(rawCode)) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "Некоректні параметри запиту"));
        }

        StudyGroup curatedGroup = getCuratedGroupsSorted(user.getId()).stream()
                .filter(g -> Objects.equals(g.getId(), groupId))
                .findFirst()
                .orElse(null);
        if (curatedGroup == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("ok", false, "error", "Немає доступу до класу"));
        }

        StudyGroup loadedGroup = groupRepo.findByIdWithStudents(curatedGroup.getId()).orElse(curatedGroup);
        Set<Integer> classStudentIds = new HashSet<>();
        loadedGroup.getOnsiteStudents().forEach(s -> { if (s.getId() != null) classStudentIds.add(s.getId()); });
        loadedGroup.getIndividualStudents().forEach(s -> { if (s.getId() != null) classStudentIds.add(s.getId()); });

        LessonRecord record = recordRepo.findById(recordId).orElse(null);
        if (record == null || !Boolean.FALSE.equals(record.getIsPresent())
                || record.getStudent() == null || !classStudentIds.contains(record.getStudent().getId())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false, "error", "Запис пропуску не знайдено"));
        }

        String oldCode = record.getTeacherComment() != null ? record.getTeacherComment() : "Н";
        record.setTeacherComment(rawCode);
        recordRepo.save(record);

        if (!Objects.equals(oldCode, rawCode)) {
            LessonSession ls = record.getSession();
            String dateStr = (ls != null && ls.getLessonDate() != null)
                    ? ls.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                    : "";
            String subjName = (ls != null && ls.getEnrollment() != null && ls.getEnrollment().getSubject() != null)
                    ? ls.getEnrollment().getSubject().getName()
                    : "";
            String auditMsg = String.format(
                    "Класний керівник %s (%s) оновив причину пропуску учня %s (%s, %s): «%s» -> «%s».",
                    user.getFullName(),
                    loadedGroup.getName(),
                    record.getStudent().getFullName(),
                    subjName,
                    dateStr,
                    oldCode,
                    rawCode);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "reasonCode", rawCode,
                "reasonLabel", getAbsenceReasonLabel(rawCode)
        ));
    }

    private String getAbsenceReasonLabel(String code) {
        if ("ХВ".equals(code)) {
            return "Хвороба";
        }
        if ("ПП".equals(code)) {
            return "Поважна причина";
        }
        return "Без поважної / невідома";
    }

    // =========================================================================
    // ВИДАЛЕННЯ ЗАПИСІВ УРОКІВ ТА ЗАНЯТЬ
    // =========================================================================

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

    @PostMapping("/lessons/bulk-delete")
    @Transactional
    public String bulkDeleteLessons(
            @RequestParam Integer enrollmentId,
            @RequestParam(value = "selectedIds", required = false) List<Integer> selectedIds,
            @RequestParam(defaultValue = "false") boolean groupMode,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        if (selectedIds == null || selectedIds.isEmpty()) {
            return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId;
        }

        Enrollment targetEnrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (targetEnrollment == null) {
            return "redirect:/teacher/dashboard?error=access_denied";
        }

        Set<Integer> uniqueIds = new LinkedHashSet<>(selectedIds);
        int deletedCount = 0;

        if (groupMode) {
            for (Integer sessionId : uniqueIds) {
                LessonSession lessonSession = sessionRepo.findById(sessionId).orElse(null);
                if (lessonSession == null || lessonSession.getEnrollment() == null) {
                    continue;
                }
                Enrollment en = lessonSession.getEnrollment();
                if (!Objects.equals(en.getId(), enrollmentId)) {
                    continue;
                }
                LocalDate checkDate = lessonSession.getLessonDate() != null
                        ? lessonSession.getLessonDate().toLocalDate()
                        : LocalDate.now();
                if (!canAccessEnrollmentOnDate(en, teacher, checkDate)) {
                    continue;
                }
                sessionRepo.delete(lessonSession);
                deletedCount++;
            }
        } else {
            for (Integer lessonId : uniqueIds) {
                LessonRecord record = recordRepo.findById(lessonId).orElse(null);
                if (record == null || record.getSession() == null || record.getSession().getEnrollment() == null) {
                    continue;
                }
                LessonSession lessonSession = record.getSession();
                Enrollment en = lessonSession.getEnrollment();
                if (!Objects.equals(en.getId(), enrollmentId)) {
                    continue;
                }
                LocalDate checkDate = lessonSession.getLessonDate() != null
                        ? lessonSession.getLessonDate().toLocalDate()
                        : LocalDate.now();
                if (!canAccessEnrollmentOnDate(en, teacher, checkDate)) {
                    continue;
                }
                if (lessonSession.getRecords().size() <= 1) {
                    sessionRepo.delete(lessonSession);
                } else {
                    lessonSession.getRecords().remove(record);
                    recordRepo.delete(record);
                }
                deletedCount++;
            }
        }

        if (deletedCount > 0) {
            boolean isSubstitute = !isOriginalTeacher(targetEnrollment, teacher);
            String subNote = isSubstitute
                    ? " (на заміні вчителя " + targetEnrollment.getTeacherDisplayName() + ")"
                    : "";
            String auditMsg = String.format(
                    "Вчитель %s%s масово видалив заняття (%s). Предмет: %s. Кількість: %d.",
                    teacher.getFullName(),
                    subNote,
                    targetEnrollment.getTargetDisplayName(),
                    targetEnrollment.getSubject().getName(),
                    deletedCount);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/dashboard?enrollmentId=" + enrollmentId + "&msg=bulk_deleted&count=" + deletedCount;
    }

    // =========================================================================
    // ЕЛЕКТРОННИЙ КЛАСНИЙ / ПРЕДМЕТНИЙ ЖУРНАЛ (ДВОСТОРОННЯ МАТРИЦЯ + AJAX)
    // =========================================================================

    @GetMapping("/gradebook")
    public String gradebook(
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now();
        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());

        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> semesterSubstitutions = substitutionRepo.findActiveForSubstitutesInRange(
                user.getId(), today.minusMonths(5), today.plusMonths(5));

        List<TeacherSubstitution> todaySubstitutions = semesterSubstitutions.stream()
                .filter(s -> s.getStartDate() != null && s.getEndDate() != null
                        && !today.isBefore(s.getStartDate()) && !today.isAfter(s.getEndDate()))
                .collect(Collectors.toList());

        Map<Integer, Enrollment> substituteEnrollmentMap = new LinkedHashMap<>();
        for (TeacherSubstitution sub : semesterSubstitutions) {
            Enrollment en = sub.getEnrollment();
            if (en != null && en.getId() != null && !isOriginalTeacher(en, user)) {
                substituteEnrollmentMap.putIfAbsent(en.getId(), en);
            }
        }
        List<Enrollment> substituteEnrollments = new ArrayList<>(substituteEnrollmentMap.values());
        substituteEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        if (enrollmentId == null) {
            if (!ownEnrollments.isEmpty()) {
                enrollmentId = ownEnrollments.get(0).getId();
            } else if (!substituteEnrollments.isEmpty()) {
                enrollmentId = substituteEnrollments.get(0).getId();
            }
        }

        Enrollment selectedEnrollment = (enrollmentId != null)
                ? enrollmentRepo.findById(enrollmentId).orElse(null)
                : null;

        boolean isOriginal = isOriginalTeacher(selectedEnrollment, user);
        List<TeacherSubstitution> enrollmentSubstitutions = Collections.emptyList();
        if (selectedEnrollment != null && !isOriginal) {
            final Integer targetEnId = selectedEnrollment.getId();
            enrollmentSubstitutions = semesterSubstitutions.stream()
                    .filter(s -> s.getEnrollment() != null && Objects.equals(s.getEnrollment().getId(), targetEnId))
                    .collect(Collectors.toList());
            if (enrollmentSubstitutions.isEmpty()) {
                return "redirect:/teacher/gradebook?error=access_denied";
            }
        }

        School school = resolveTeacherSchool(user, ownEnrollments, substituteEnrollments, selectedEnrollment);
        model.addAttribute("school", school);
        model.addAttribute("ownEnrollments", ownEnrollments);
        model.addAttribute("substituteEnrollments", substituteEnrollments);
        model.addAttribute("activeSubstitutions", todaySubstitutions);
        model.addAttribute("enrollmentSubstitutions", enrollmentSubstitutions);
        model.addAttribute("selectedEnrollment", selectedEnrollment);
        model.addAttribute("selectedEnrollmentId", selectedEnrollment != null ? selectedEnrollment.getId() : null);
        model.addAttribute("isSubstituteMode", selectedEnrollment != null && !isOriginal);
        model.addAttribute("curatedGroups", getCuratedGroupsSorted(user.getId()));

        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;
        List<AcademicTerm> terms = (activeYear != null && activeYear.getTerms() != null)
                ? activeYear.getTerms().stream()
                    .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                    .collect(Collectors.toList())
                : Collections.emptyList();

        AcademicTerm selectedTerm = null;
        if (!terms.isEmpty()) {
            if (termId != null) {
                selectedTerm = terms.stream()
                        .filter(t -> Objects.equals(t.getId(), termId))
                        .findFirst()
                        .orElse(null);
            } else {
                selectedTerm = terms.stream()
                        .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                                && !today.isBefore(t.getStartDate()) && !today.isAfter(t.getEndDate()))
                        .findFirst()
                        .orElse(terms.get(0));
            }
        }

        model.addAttribute("activeYear", activeYear);
        model.addAttribute("terms", terms);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("selectedTermId", selectedTerm != null ? selectedTerm.getId() : null);

        if (selectedEnrollment == null) {
            Map<String, EffectiveLessonTypeDto> fallbackMap = lessonTypeResolver.getSchoolMapByCode(school);
            model.addAttribute("gradebookLessonTypes", new ArrayList<>(fallbackMap.values()));
            model.addAttribute("configurableLessonTypes", Collections.emptyList());
            model.addAttribute("lessonTypeByCode", fallbackMap);
            model.addAttribute("hasCustomLessonTypes", false);
            model.addAttribute("rosterStudents", Collections.emptyList());
            model.addAttribute("journalSessions", Collections.emptyList());
            model.addAttribute("editableSessionIds", Collections.emptySet());
            model.addAttribute("cellDisplayMap", Collections.emptyMap());
            model.addAttribute("studentWeightedAvgMap", Collections.emptyMap());
            model.addAttribute("studentAttendancePctMap", Collections.emptyMap());
            model.addAttribute("isElementaryNus", false);
            model.addAttribute("individualStudentsCount", 0);
            model.addAttribute("hasScheduleSlots", false);
            model.addAttribute("conductedSessionsCount", 0L);
            model.addAttribute("plannedSessionsCount", 0L);
            return "teacher-gradebook";
        }

        List<EffectiveLessonTypeDto> enabledLessonTypes = lessonTypeResolver.getEnabledForEnrollment(selectedEnrollment);
        List<EffectiveLessonTypeDto> configurableLessonTypes = lessonTypeResolver.getConfigurableForEnrollment(selectedEnrollment);
        Map<String, EffectiveLessonTypeDto> lessonTypeByCode = lessonTypeResolver.getEffectiveMapByCode(selectedEnrollment);
        boolean hasCustomLessonTypes = configurableLessonTypes.stream().anyMatch(EffectiveLessonTypeDto::isCustomized);

        model.addAttribute("gradebookLessonTypes", enabledLessonTypes);
        model.addAttribute("configurableLessonTypes", configurableLessonTypes);
        model.addAttribute("lessonTypeByCode", lessonTypeByCode);
        model.addAttribute("hasCustomLessonTypes", hasCustomLessonTypes);

        boolean isElementaryNus = false;
        int individualStudentsCount = 0;
        if (selectedEnrollment.isGroupEnrollment() && selectedEnrollment.getStudyGroup() != null) {
            StudyGroup sg = groupRepo.findByIdWithStudents(selectedEnrollment.getStudyGroup().getId())
                    .orElse(selectedEnrollment.getStudyGroup());
            Integer gl = sg.getGradeLevel();
            isElementaryNus = (gl != null && gl >= 1 && gl <= 4);
            individualStudentsCount = sg.getIndividualStudents().size();
        }
        model.addAttribute("isElementaryNus", isElementaryNus);
        model.addAttribute("individualStudentsCount", individualStudentsCount);

        List<ScheduleSlot> activeSlots = scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(List.of(selectedEnrollment.getId()));
        model.addAttribute("hasScheduleSlots", !activeSlots.isEmpty());

        List<User> rosterStudents = resolveRosterForEnrollment(selectedEnrollment);
        model.addAttribute("rosterStudents", rosterStudents);

        List<LessonSession> allSessions = sessionRepo.findSessionsWithFilters(
                selectedEnrollment.getId(),
                null,
                null,
                null,
                Sort.by(Sort.Direction.ASC, "lessonDate", "id"));

        final AcademicTerm filterTerm = selectedTerm;
        List<LessonSession> journalSessions = allSessions.stream()
                .filter(s -> {
                    if (filterTerm == null || s.getLessonDate() == null) {
                        return true;
                    }
                    LocalDate d = s.getLessonDate().toLocalDate();
                    return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                })
                .collect(Collectors.toList());

        Set<Integer> editableSessionIds = new HashSet<>();
        Map<String, String> cellDisplayMap = new HashMap<>();
        Map<Integer, Map<Integer, LessonRecord>> recordsBySessionAndStudent = new HashMap<>();

        for (LessonSession ls : journalSessions) {
            Integer lsId = ls.getId();
            LocalDate d = ls.getLessonDate() != null ? ls.getLessonDate().toLocalDate() : today;
            boolean canEditCol = isOriginal || enrollmentSubstitutions.stream()
                    .anyMatch(sub -> sub.getStartDate() != null && sub.getEndDate() != null
                            && !d.isBefore(sub.getStartDate()) && !d.isAfter(sub.getEndDate()));
            if (canEditCol && lsId != null) {
                editableSessionIds.add(lsId);
            }

            if (lsId != null && ls.getRecords() != null) {
                Map<Integer, LessonRecord> byStudent = new HashMap<>();
                for (LessonRecord rec : ls.getRecords()) {
                    if (rec.getStudent() == null || rec.getStudent().getId() == null) {
                        continue;
                    }
                    Integer stId = rec.getStudent().getId();
                    byStudent.put(stId, rec);
                    cellDisplayMap.put(stId + "_" + lsId, formatRecordDisplayValue(rec));
                }
                recordsBySessionAndStudent.put(lsId, byStudent);
            }
        }

        Map<Integer, String> studentWeightedAvgMap = new HashMap<>();
        Map<Integer, Integer> studentAttendancePctMap = new HashMap<>();

        for (User st : rosterStudents) {
            Integer stId = st.getId();
            double weightedSum = 0.0;
            double totalWeight = 0.0;
            int totalMarked = 0;
            int presentCount = 0;

            for (LessonSession ls : journalSessions) {
                if (ls.isPlanned()) {
                    continue;
                }
                boolean isSummaryCol = lessonTypeResolver.isSummary(lessonTypeByCode, ls.getLessonType());
                double weight = lessonTypeResolver.resolveWeight(lessonTypeByCode, ls.getLessonType());

                Map<Integer, LessonRecord> sessionRecords = recordsBySessionAndStudent.get(ls.getId());
                LessonRecord rec = (sessionRecords != null) ? sessionRecords.get(stId) : null;

                if (rec != null) {
                    if (!isSummaryCol) {
                        totalMarked++;
                        if (Boolean.TRUE.equals(rec.getIsPresent())) {
                            presentCount++;
                        }
                        if (rec.getGrade() != null && rec.getGrade() > 0) {
                            weightedSum += rec.getGrade() * weight;
                            totalWeight += weight;
                        }
                    }
                }
            }

            String avgStr = (totalWeight > 0)
                    ? String.format(Locale.US, "%.1f", weightedSum / totalWeight)
                    : "—";
            int attPct = (totalMarked > 0) ? (int) Math.round((presentCount * 100.0) / totalMarked) : 100;

            studentWeightedAvgMap.put(stId, avgStr);
            studentAttendancePctMap.put(stId, attPct);
        }

        long conductedSessionsCount = journalSessions.stream().filter(LessonSession::isConducted).count();
        long plannedSessionsCount = journalSessions.stream().filter(LessonSession::isPlanned).count();

        model.addAttribute("journalSessions", journalSessions);
        model.addAttribute("editableSessionIds", editableSessionIds);
        model.addAttribute("cellDisplayMap", cellDisplayMap);
        model.addAttribute("studentWeightedAvgMap", studentWeightedAvgMap);
        model.addAttribute("studentAttendancePctMap", studentAttendancePctMap);
        model.addAttribute("conductedSessionsCount", conductedSessionsCount);
        model.addAttribute("plannedSessionsCount", plannedSessionsCount);

        return "teacher-gradebook";
    }

    private String formatRecordDisplayValue(LessonRecord rec) {
        if (rec == null) {
            return "";
        }
        String comment = rec.getTeacherComment() != null ? rec.getTeacherComment().trim().toUpperCase(Locale.ROOT) : "";
        if (Boolean.FALSE.equals(rec.getIsPresent())) {
            return ABSENCE_CODES.contains(comment) ? comment : "Н";
        }
        if (NUS_LEVELS.contains(comment) || SUMMARY_STATUS_CODES.contains(comment)) {
            return comment;
        }
        if (rec.getGrade() != null && rec.getGrade() > 0) {
            return String.valueOf(rec.getGrade());
        }
        return "";
    }

    @PostMapping("/gradebook/generate-sessions")
    @Transactional
    public String generateSessionsFromSchedule(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(defaultValue = "TERM") String rangeMode,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (enrollment == null || !isOriginalTeacher(enrollment, teacher)) {
            return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId + "&error=access_denied";
        }

        School school = enrollment.getSchool();
        if (school == null || school.getId() == null) {
            return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId;
        }

        AcademicYear activeYear = academicYearRepo.findActiveWithTerms(school.getId()).orElse(null);
        AcademicTerm selectedTerm = null;
        if (activeYear != null && activeYear.getTerms() != null) {
            if (termId != null) {
                selectedTerm = activeYear.getTerms().stream()
                        .filter(t -> Objects.equals(t.getId(), termId))
                        .findFirst()
                        .orElse(null);
            }
            if (selectedTerm == null) {
                LocalDate today = LocalDate.now();
                selectedTerm = activeYear.getTerms().stream()
                        .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                                && !today.isBefore(t.getStartDate()) && !today.isAfter(t.getEndDate()))
                        .findFirst()
                        .orElse(activeYear.getTerms().isEmpty() ? null : activeYear.getTerms().get(0));
            }
        }

        LocalDate startDate;
        LocalDate endDate;
        if ("MONTH".equalsIgnoreCase(rangeMode)) {
            LocalDate now = LocalDate.now();
            startDate = now.withDayOfMonth(1);
            endDate = now.with(TemporalAdjusters.lastDayOfMonth());
        } else if (selectedTerm != null) {
            startDate = selectedTerm.getStartDate();
            endDate = selectedTerm.getEndDate();
        } else if (school.getSemesterStartDate() != null && school.getSemesterEndDate() != null) {
            startDate = school.getSemesterStartDate();
            endDate = school.getSemesterEndDate();
        } else {
            LocalDate now = LocalDate.now();
            startDate = now.withDayOfMonth(1);
            endDate = now.plusMonths(1);
        }

        List<ScheduleSlot> slots = scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(List.of(enrollmentId));
        if (slots.isEmpty()) {
            return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId
                    + (termId != null ? "&termId=" + termId : "")
                    + "&msg=no_slots";
        }

        List<LessonSession> existingSessions = sessionRepo.findByEnrollmentIdOrderByLessonDateDesc(enrollmentId);
        Set<String> existingDateTimeKeys = existingSessions.stream()
                .filter(s -> s.getLessonDate() != null)
                .map(s -> s.getLessonDate().toLocalDate() + "_" + s.getLessonDate().toLocalTime().withSecond(0).withNano(0))
                .collect(Collectors.toSet());

        List<User> roster = resolveRosterForEnrollment(enrollment);
        StudyGroup group = enrollment.getStudyGroup();
        LocalDate today = LocalDate.now();
        int createdCount = 0;

        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            if (academicCalendarService.isLessonHiddenOnDate(school.getId(), d, group)) {
                continue;
            }
            for (ScheduleSlot slot : slots) {
                if (!slot.isActiveOnDate(d)) {
                    continue;
                }
                LocalTime time = (slot.getStartTime() != null)
                        ? slot.getStartTime().withSecond(0).withNano(0)
                        : LocalTime.of(8, 30);
                String key = d + "_" + time;
                if (existingDateTimeKeys.contains(key)) {
                    continue;
                }

                LessonSession ls = new LessonSession();
                ls.setEnrollment(enrollment);
                ls.setConductedByTeacher(teacher);
                ls.setLessonDate(LocalDateTime.of(d, time));
                ls.setLessonType(slot.getLessonType() != null && !slot.getLessonType().isBlank()
                        ? slot.getLessonType()
                        : "LESSON");
                ls.setTopic("");
                ls.setHomework("");
                if (d.isAfter(today)) {
                    ls.markPlanned();
                } else {
                    ls.markConducted();
                }

                for (User student : roster) {
                    LessonRecord rec = new LessonRecord();
                    rec.setStudent(student);
                    rec.setIsPresent(true);
                    rec.setGrade(null);
                    ls.addRecord(rec);
                }

                sessionRepo.save(ls);
                existingDateTimeKeys.add(key);
                createdCount++;
            }
        }

        if (createdCount > 0) {
            String auditMsg = String.format("Вчитель %s згенерував %d дат журналу з розкладу для «%s» (%s).",
                    teacher.getFullName(), createdCount, enrollment.getTargetDisplayName(), enrollment.getSubject().getName());
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId
                + (selectedTerm != null ? "&termId=" + selectedTerm.getId() : "")
                + "&generated=" + createdCount;
    }

    @PostMapping("/gradebook/session/create")
    @Transactional
    public String createGradebookColumn(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sessionDate,
            @RequestParam(defaultValue = "08:30") String sessionTime,
            @RequestParam(defaultValue = "LESSON") String lessonType,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String homework,
            @RequestParam(required = false) String status,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElseThrow();
        if (!canAccessEnrollmentOnDate(enrollment, teacher, sessionDate)) {
            return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId + "&error=access_denied";
        }

        LocalTime parsedTime;
        try {
            parsedTime = LocalTime.parse(sessionTime);
        } catch (Exception ex) {
            parsedTime = LocalTime.of(8, 30);
        }

        String trimmedTopic = topic != null ? topic.trim() : "";
        String trimmedHomework = homework != null ? homework.trim() : "";

        LessonSession ls = new LessonSession();
        ls.setEnrollment(enrollment);
        ls.setConductedByTeacher(teacher);
        ls.setLessonDate(LocalDateTime.of(sessionDate, parsedTime));
        ls.setLessonType(lessonType);
        ls.setTopic(trimmedTopic);
        ls.setHomework(trimmedHomework);
        if (status != null && !status.isBlank()) {
            applyExplicitStatus(ls, status);
        } else if (sessionDate != null && sessionDate.isAfter(LocalDate.now())
                && trimmedTopic.isEmpty()
                && trimmedHomework.isEmpty()) {
            ls.markPlanned();
        } else {
            ls.markConducted();
        }

        for (User student : resolveRosterForEnrollment(enrollment)) {
            LessonRecord rec = new LessonRecord();
            rec.setStudent(student);
            rec.setIsPresent(true);
            rec.setGrade(null);
            ls.addRecord(rec);
        }

        sessionRepo.save(ls);

        return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId
                + (termId != null ? "&termId=" + termId : "");
    }

    @PostMapping("/gradebook/record/save")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> saveGradebookCellAjax(
            @RequestBody Map<String, Object> payload,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "error", "Сесія завершена"));
        }

        Integer sessionId = parseInteger(payload.get("sessionId"));
        Integer studentId = parseInteger(payload.get("studentId"));
        String rawValue = payload.get("value") != null ? String.valueOf(payload.get("value")).trim().toUpperCase(Locale.ROOT) : "";

        if (sessionId == null || studentId == null) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "Некоректні параметри комірки"));
        }

        LessonSession lessonSession = sessionRepo.findByIdWithRecords(sessionId).orElse(null);
        if (lessonSession == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false, "error", "Колонку уроку не знайдено"));
        }

        Enrollment enrollment = lessonSession.getEnrollment();
        LocalDate checkDate = lessonSession.getLessonDate() != null
                ? lessonSession.getLessonDate().toLocalDate()
                : LocalDate.now();

        if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("ok", false, "error", "Немає доступу до редагування цієї дати"));
        }

        User student = userRepo.findById(studentId).orElse(null);
        if (student == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false, "error", "Учня не знайдено"));
        }

        boolean isSummaryCol = lessonTypeResolver.isSummary(enrollment, lessonSession.getLessonType());
        int maxGrade = (enrollment.getSchool() != null && enrollment.getSchool().getMaxGrade() != null)
                ? enrollment.getSchool().getMaxGrade()
                : 12;

        LessonRecord record = lessonSession.getRecords().stream()
                .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getId(), studentId))
                .findFirst()
                .orElseGet(() -> {
                    LessonRecord created = new LessonRecord();
                    created.setStudent(student);
                    created.setIsPresent(true);
                    lessonSession.addRecord(created);
                    return created;
                });

        String oldDisplay = formatRecordDisplayValue(record);

        if (rawValue.isEmpty()) {
            record.setGrade(null);
            record.setIsPresent(true);
            record.setTeacherComment(null);
        } else if (ABSENCE_CODES.contains(rawValue) || "H".equals(rawValue)) {
            if (isSummaryCol) {
                return ResponseEntity.badRequest().body(Map.of(
                        "ok", false,
                        "error", "У підсумковій колонці не можна ставити позначку відсутності (Н, ХВ, ПП)"));
            }
            String normalizedAbs = "H".equals(rawValue) ? "Н" : rawValue;
            record.setGrade(null);
            record.setIsPresent(false);
            record.setTeacherComment(normalizedAbs);
        } else if (NUS_LEVELS.contains(rawValue)) {
            record.setGrade(null);
            record.setIsPresent(true);
            record.setTeacherComment(rawValue);
        } else if (isSummaryCol && SUMMARY_STATUS_CODES.contains(rawValue)) {
            record.setGrade(null);
            record.setIsPresent(true);
            record.setTeacherComment(rawValue);
        } else {
            int numericGrade;
            try {
                numericGrade = Integer.parseInt(rawValue);
            } catch (NumberFormatException ex) {
                return ResponseEntity.badRequest().body(Map.of(
                        "ok", false,
                        "error", "Допустимі значення: 1–" + maxGrade + (isSummaryCol ? ", Н/А, ЗВ, ЗАР" : ", Н, ХВ, ПП") + " або В, Д, С, П"));
            }
            if (numericGrade < 1 || numericGrade > maxGrade) {
                return ResponseEntity.badRequest().body(Map.of(
                        "ok", false,
                        "error", "Оцінка повинна бути в межах від 1 до " + maxGrade));
            }
            record.setGrade(numericGrade);
            record.setIsPresent(true);
            record.setTeacherComment(null);
        }

        if (!rawValue.isEmpty() && lessonSession.isPlanned()) {
            lessonSession.markConducted();
        }
        if (lessonSession.getConductedByTeacher() == null) {
            lessonSession.setConductedByTeacher(teacher);
        }
        sessionRepo.save(lessonSession);

        String newDisplay = formatRecordDisplayValue(record);
        if (!Objects.equals(oldDisplay, newDisplay)) {
            boolean isSubstitute = !isOriginalTeacher(enrollment, teacher);
            String subNote = isSubstitute ? " (на заміні вчителя " + enrollment.getTeacherDisplayName() + ")" : "";
            String dateStr = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                    : "";
            String auditMsg = String.format("Журнал [%s, %s, %s]: вчитель %s%s змінив запис для %s: «%s» -> «%s».",
                    enrollment.getTargetDisplayName(),
                    enrollment.getSubject().getName(),
                    dateStr,
                    teacher.getFullName(),
                    subNote,
                    student.getFullName(),
                    oldDisplay.isEmpty() ? "порожньо" : oldDisplay,
                    newDisplay.isEmpty() ? "порожньо" : newDisplay);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

            if (record.getGrade() != null && !Objects.equals(oldDisplay, newDisplay)) {
                String studentMsg = String.format("Вчитель %s%s виставив вам оцінку %d з предмету «%s» (%s).",
                        teacher.getFullName(), isSubstitute ? " (заміна)" : "",
                        record.getGrade(), enrollment.getSubject().getName(), dateStr);
                rabbitTemplate.convertAndSend("student-notifications-queue", student.getId() + ":" + studentMsg);
            }
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "displayValue", newDisplay,
                "isPresent", Boolean.TRUE.equals(record.getIsPresent()),
                "grade", record.getGrade() != null ? record.getGrade() : 0,
                "status", lessonSession.getStatus(),
                "isPlanned", lessonSession.isPlanned()
        ));
    }

    @PostMapping("/gradebook/session/update")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> updateGradebookSessionAjax(
            @RequestBody Map<String, Object> payload,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "error", "Сесія завершена"));
        }

        Integer sessionId = parseInteger(payload.get("sessionId"));
        if (sessionId == null) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "Не вказано ID уроку"));
        }

        LessonSession lessonSession = sessionRepo.findById(sessionId).orElse(null);
        if (lessonSession == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false, "error", "Урок не знайдено"));
        }

        Enrollment enrollment = lessonSession.getEnrollment();
        LocalDate checkDate = lessonSession.getLessonDate() != null
                ? lessonSession.getLessonDate().toLocalDate()
                : LocalDate.now();

        if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("ok", false, "error", "Немає доступу до редагування цієї дати"));
        }

        boolean explicitStatusProvided = false;
        if (payload.containsKey("status") && payload.get("status") != null) {
            String requestedStatus = String.valueOf(payload.get("status")).trim().toUpperCase(Locale.ROOT);
            if ("PLANNED".equals(requestedStatus)) {
                lessonSession.markPlanned();
                explicitStatusProvided = true;
            } else if ("CONDUCTED".equals(requestedStatus)) {
                lessonSession.markConducted();
                explicitStatusProvided = true;
            } else if (!requestedStatus.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("ok", false, "error", "Некоректний статус заняття"));
            }
        }

        if (payload.containsKey("lessonType") && payload.get("lessonType") != null) {
            lessonSession.setLessonType(String.valueOf(payload.get("lessonType")).trim());
        }
        if (payload.containsKey("topic")) {
            Object t = payload.get("topic");
            lessonSession.setTopic(t != null ? String.valueOf(t).trim() : "");
        }
        if (payload.containsKey("homework")) {
            Object hw = payload.get("homework");
            lessonSession.setHomework(hw != null ? String.valueOf(hw).trim() : "");
        }

        LocalDate updatedDate = null;
        if (payload.containsKey("lessonDate") && payload.get("lessonDate") != null) {
            String dateStr = String.valueOf(payload.get("lessonDate")).trim();
            if (!dateStr.isEmpty()) {
                LocalDate newDate;
                try {
                    newDate = LocalDate.parse(dateStr);
                } catch (DateTimeParseException ex) {
                    return ResponseEntity.badRequest()
                            .body(Map.of("ok", false, "error", "Некоректний формат дати уроку"));
                }
                if (!canAccessEnrollmentOnDate(enrollment, teacher, newDate)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(Map.of("ok", false, "error", "Нова дата виходить за межі доступу"));
                }
                LocalTime oldTime = lessonSession.getLessonDate() != null
                        ? lessonSession.getLessonDate().toLocalTime()
                        : LocalTime.of(8, 30);
                lessonSession.setLessonDate(LocalDateTime.of(newDate, oldTime));
                updatedDate = newDate;
            }
        }

        if (!explicitStatusProvided) {
            boolean hasTextContent = (lessonSession.getTopic() != null && !lessonSession.getTopic().isBlank())
                    || (lessonSession.getHomework() != null && !lessonSession.getHomework().isBlank());
            if (lessonSession.isPlanned() && hasTextContent) {
                lessonSession.markConducted();
            } else if (updatedDate != null && !hasTextContent) {
                boolean hasAnyRecordActivity = lessonSession.getRecords() != null && lessonSession.getRecords().stream()
                        .anyMatch(r -> (r.getGrade() != null && r.getGrade() > 0)
                                || Boolean.FALSE.equals(r.getIsPresent())
                                || (r.getTeacherComment() != null && !r.getTeacherComment().isBlank()));
                if (!hasAnyRecordActivity) {
                    if (updatedDate.isAfter(LocalDate.now())) {
                        lessonSession.markPlanned();
                    } else {
                        lessonSession.markConducted();
                    }
                }
            }
        }

        if (lessonSession.getConductedByTeacher() == null) {
            lessonSession.setConductedByTeacher(teacher);
        }
        sessionRepo.save(lessonSession);

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "status", lessonSession.getStatus(),
                "isPlanned", lessonSession.isPlanned()
        ));
    }

    @PostMapping("/gradebook/session/delete")
    @Transactional
    public String deleteGradebookColumn(
            @RequestParam Integer sessionId,
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        LessonSession lessonSession = sessionRepo.findById(sessionId).orElse(null);
        if (lessonSession != null) {
            Enrollment enrollment = lessonSession.getEnrollment();
            LocalDate checkDate = lessonSession.getLessonDate() != null
                    ? lessonSession.getLessonDate().toLocalDate()
                    : LocalDate.now();
            if (!canAccessEnrollmentOnDate(enrollment, teacher, checkDate)) {
                return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId + "&error=access_denied";
            }
            sessionRepo.delete(lessonSession);
        }

        return "redirect:/teacher/gradebook?enrollmentId=" + enrollmentId
                + (termId != null ? "&termId=" + termId : "");
    }

    @PostMapping("/gradebook/summary/auto-fill")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> autoFillSummaryColumn(
            @RequestBody Map<String, Object> payload,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false, "error", "Сесія завершена"));
        }

        Integer sessionId = parseInteger(payload.get("sessionId"));
        Integer termId = parseInteger(payload.get("termId"));
        if (sessionId == null) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "Не вказано колонку"));
        }

        LessonSession targetSession = sessionRepo.findByIdWithRecords(sessionId).orElse(null);
        if (targetSession == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false, "error", "Колонку не знайдено"));
        }

        Enrollment enrollment = targetSession.getEnrollment();
        if (!isOriginalTeacher(enrollment, teacher)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("ok", false, "error", "Лише основний вчитель може виставляти підсумкові"));
        }

        School school = enrollment.getSchool();
        int maxGrade = (school != null && school.getMaxGrade() != null) ? school.getMaxGrade() : 12;

        Map<String, EffectiveLessonTypeDto> lessonTypeByCode = lessonTypeResolver.getEffectiveMapByCode(enrollment);

        EffectiveLessonTypeDto targetLt = lessonTypeByCode.get(targetSession.getLessonType());
        String targetCodeLower = targetSession.getLessonType() != null
                ? targetSession.getLessonType().toLowerCase(Locale.ROOT)
                : "";
        String targetNameLower = (targetLt != null && targetLt.getName() != null)
                ? targetLt.getName().toLowerCase(Locale.ROOT)
                : "";

        boolean isAnnualTarget = targetCodeLower.contains("annual") || targetNameLower.contains("річн");
        boolean isSemesterTarget = !isAnnualTarget && (targetCodeLower.contains("semest") || targetNameLower.contains("семестр"));

        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        AcademicTerm selectedTerm = null;
        if (activeYear != null && activeYear.getTerms() != null && !activeYear.getTerms().isEmpty()) {
            if (termId != null) {
                selectedTerm = activeYear.getTerms().stream()
                        .filter(t -> Objects.equals(t.getId(), termId))
                        .findFirst()
                        .orElse(null);
            }
            if (selectedTerm == null && targetSession.getLessonDate() != null) {
                LocalDate targetDate = targetSession.getLessonDate().toLocalDate();
                selectedTerm = activeYear.getTerms().stream()
                        .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                                && !targetDate.isBefore(t.getStartDate()) && !targetDate.isAfter(t.getEndDate()))
                        .findFirst()
                        .orElse(null);
            }
        }

        List<LessonSession> allOrderedSessions = sessionRepo.findSessionsWithFilters(
                enrollment.getId(), null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"));

        List<LessonSession> scopeSessions;
        if (isAnnualTarget) {
            if (activeYear != null && activeYear.getTerms() != null && !activeYear.getTerms().isEmpty()) {
                LocalDate yearStart = activeYear.getTerms().stream()
                        .map(AcademicTerm::getStartDate)
                        .filter(Objects::nonNull)
                        .min(LocalDate::compareTo)
                        .orElse(null);
                LocalDate yearEnd = activeYear.getTerms().stream()
                        .map(AcademicTerm::getEndDate)
                        .filter(Objects::nonNull)
                        .max(LocalDate::compareTo)
                        .orElse(null);
                scopeSessions = allOrderedSessions.stream()
                        .filter(s -> {
                            if (s.getLessonDate() == null) return true;
                            LocalDate d = s.getLessonDate().toLocalDate();
                            return (yearStart == null || !d.isBefore(yearStart))
                                    && (yearEnd == null || !d.isAfter(yearEnd));
                        })
                        .collect(Collectors.toList());
            } else {
                scopeSessions = allOrderedSessions;
            }
        } else {
            final AcademicTerm filterTerm = selectedTerm;
            scopeSessions = allOrderedSessions.stream()
                    .filter(s -> {
                        if (filterTerm == null || s.getLessonDate() == null) return true;
                        LocalDate d = s.getLessonDate().toLocalDate();
                        return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                    })
                    .collect(Collectors.toList());
        }

        int targetIndex = -1;
        for (int i = 0; i < scopeSessions.size(); i++) {
            if (Objects.equals(scopeSessions.get(i).getId(), targetSession.getId())) {
                targetIndex = i;
                break;
            }
        }

        List<LessonSession> rawPriorSessions = (targetIndex >= 0)
                ? scopeSessions.subList(0, targetIndex)
                : scopeSessions.stream()
                    .filter(s -> !Objects.equals(s.getId(), targetSession.getId()))
                    .collect(Collectors.toList());
        List<LessonSession> priorSessions = rawPriorSessions.stream()
                .filter(LessonSession::isConducted)
                .collect(Collectors.toList());

        List<LessonSession> sourceSessions;
        if (isAnnualTarget) {
            sourceSessions = priorSessions.stream()
                    .filter(s -> {
                        EffectiveLessonTypeDto lt = lessonTypeByCode.get(s.getLessonType());
                        if (lt == null || !lt.isSummary()) return false;
                        String c = s.getLessonType() != null ? s.getLessonType().toLowerCase(Locale.ROOT) : "";
                        String n = lt.getName() != null ? lt.getName().toLowerCase(Locale.ROOT) : "";
                        return c.contains("semest") || n.contains("семестр") || c.contains("adjust") || n.contains("скориг");
                    })
                    .collect(Collectors.toList());
        } else if (isSemesterTarget) {
            List<LessonSession> thematicSessions = priorSessions.stream()
                    .filter(s -> {
                        EffectiveLessonTypeDto lt = lessonTypeByCode.get(s.getLessonType());
                        if (lt == null || !lt.isSummary()) return false;
                        String c = s.getLessonType() != null ? s.getLessonType().toLowerCase(Locale.ROOT) : "";
                        String n = lt.getName() != null ? lt.getName().toLowerCase(Locale.ROOT) : "";
                        return !c.contains("semest") && !n.contains("семестр") && !c.contains("annual") && !n.contains("річн");
                    })
                    .collect(Collectors.toList());

            if (!thematicSessions.isEmpty()) {
                sourceSessions = thematicSessions;
            } else {
                sourceSessions = priorSessions.stream()
                        .filter(s -> {
                            EffectiveLessonTypeDto lt = lessonTypeByCode.get(s.getLessonType());
                            return lt == null || !lt.isSummary();
                        })
                        .collect(Collectors.toList());
            }
        } else {
            int prevSummaryIdx = -1;
            for (int i = priorSessions.size() - 1; i >= 0; i--) {
                EffectiveLessonTypeDto lt = lessonTypeByCode.get(priorSessions.get(i).getLessonType());
                if (lt != null && lt.isSummary()) {
                    prevSummaryIdx = i;
                    break;
                }
            }
            sourceSessions = priorSessions.subList(prevSummaryIdx + 1, priorSessions.size()).stream()
                    .filter(s -> {
                        EffectiveLessonTypeDto lt = lessonTypeByCode.get(s.getLessonType());
                        return lt == null || !lt.isSummary();
                    })
                    .collect(Collectors.toList());
        }

        Map<Integer, Map<Integer, LessonRecord>> sourceRecordsMap = new HashMap<>();
        for (LessonSession ls : sourceSessions) {
            if (ls.getId() != null && ls.getRecords() != null) {
                Map<Integer, LessonRecord> byStudent = new HashMap<>();
                for (LessonRecord rec : ls.getRecords()) {
                    if (rec.getStudent() != null && rec.getStudent().getId() != null) {
                        byStudent.put(rec.getStudent().getId(), rec);
                    }
                }
                sourceRecordsMap.put(ls.getId(), byStudent);
            }
        }

        Map<Integer, LessonRecord> targetRecordsByStudent = new HashMap<>();
        for (LessonRecord r : targetSession.getRecords()) {
            if (r.getStudent() != null && r.getStudent().getId() != null) {
                targetRecordsByStudent.put(r.getStudent().getId(), r);
            }
        }

        List<User> roster = resolveRosterForEnrollment(enrollment);
        Map<Integer, Integer> computedGrades = new HashMap<>();

        for (User st : roster) {
            Integer stId = st.getId();
            LessonRecord targetRec = targetRecordsByStudent.computeIfAbsent(stId, id -> {
                LessonRecord created = new LessonRecord();
                created.setStudent(st);
                created.setIsPresent(true);
                targetSession.addRecord(created);
                return created;
            });

            if (targetRec.getGrade() != null && targetRec.getGrade() > 0) {
                computedGrades.put(stId, targetRec.getGrade());
                continue;
            }

            double weightedSum = 0.0;
            double totalWeight = 0.0;

            for (LessonSession ls : sourceSessions) {
                double w = (!isSemesterTarget && !isAnnualTarget)
                        ? lessonTypeResolver.resolveWeight(lessonTypeByCode, ls.getLessonType())
                        : 1.0;

                Map<Integer, LessonRecord> byStudent = sourceRecordsMap.get(ls.getId());
                LessonRecord r = (byStudent != null) ? byStudent.get(stId) : null;

                if (r != null && r.getGrade() != null && r.getGrade() > 0) {
                    weightedSum += r.getGrade() * w;
                    totalWeight += w;
                }
            }

            if (totalWeight > 0) {
                int rounded = (int) Math.round(weightedSum / totalWeight);
                int clamped = Math.max(1, Math.min(maxGrade, rounded));
                targetRec.setGrade(clamped);
                targetRec.setIsPresent(true);
                targetRec.setTeacherComment(null);
                computedGrades.put(stId, clamped);
            }
        }

        if (!computedGrades.isEmpty() && targetSession.isPlanned()) {
            targetSession.markConducted();
        }
        sessionRepo.save(targetSession);
        return ResponseEntity.ok(Map.of(
                "ok", true,
                "grades", computedGrades,
                "status", targetSession.getStatus(),
                "isPlanned", targetSession.isPlanned()
        ));
    }

    @GetMapping("/lesson-types")
    public String teacherLessonTypesPage(
            @RequestParam(required = false) Integer enrollmentId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now();
        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());

        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> semesterSubstitutions = substitutionRepo.findActiveForSubstitutesInRange(
                user.getId(), today.minusMonths(5), today.plusMonths(5));

        List<TeacherSubstitution> todaySubstitutions = semesterSubstitutions.stream()
                .filter(s -> s.getStartDate() != null && s.getEndDate() != null
                        && !today.isBefore(s.getStartDate()) && !today.isAfter(s.getEndDate()))
                .collect(Collectors.toList());

        Enrollment selectedEnrollment = null;
        if (enrollmentId != null) {
            selectedEnrollment = enrollmentRepo.findById(enrollmentId)
                    .filter(en -> isOriginalTeacher(en, user))
                    .orElse(null);
        }
        if (selectedEnrollment == null && !ownEnrollments.isEmpty()) {
            selectedEnrollment = ownEnrollments.get(0);
        }

        School school = resolveTeacherSchool(user, ownEnrollments, Collections.emptyList(), selectedEnrollment);
        model.addAttribute("school", school);
        model.addAttribute("ownEnrollments", ownEnrollments);
        model.addAttribute("activeSubstitutions", todaySubstitutions);
        model.addAttribute("selectedEnrollment", selectedEnrollment);
        model.addAttribute("selectedEnrollmentId", selectedEnrollment != null ? selectedEnrollment.getId() : null);
        model.addAttribute("isSubstituteMode", false);
        model.addAttribute("curatedGroups", getCuratedGroupsSorted(user.getId()));

        if (selectedEnrollment == null) {
            model.addAttribute("configurableLessonTypes", Collections.emptyList());
            model.addAttribute("hasCustomLessonTypes", false);
            model.addAttribute("enabledCount", 0L);
            model.addAttribute("customizedCount", 0L);
            return "teacher-lesson-types";
        }

        List<EffectiveLessonTypeDto> configurableLessonTypes =
                lessonTypeResolver.getConfigurableForEnrollment(selectedEnrollment);
        long enabledCount = configurableLessonTypes.stream()
                .filter(EffectiveLessonTypeDto::isEnabled)
                .count();
        long customizedCount = configurableLessonTypes.stream()
                .filter(EffectiveLessonTypeDto::isCustomized)
                .count();

        model.addAttribute("configurableLessonTypes", configurableLessonTypes);
        model.addAttribute("hasCustomLessonTypes", customizedCount > 0);
        model.addAttribute("enabledCount", enabledCount);
        model.addAttribute("customizedCount", customizedCount);

        return "teacher-lesson-types";
    }

    @PostMapping("/gradebook/lesson-types/save")
    @Transactional
    public String saveEnrollmentLessonTypes(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false, defaultValue = "gradebook") String redirectTo,
            @RequestParam(value = "enabledTypeIds", required = false) List<Integer> enabledTypeIds,
            @RequestParam Map<String, String> allParams,
            HttpSession session) {

        String baseRedirect = "page".equalsIgnoreCase(redirectTo)
                ? "/teacher/lesson-types?enrollmentId=" + enrollmentId
                : "/teacher/gradebook?enrollmentId=" + enrollmentId + (termId != null ? "&termId=" + termId : "");

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (enrollment == null || !isOriginalTeacher(enrollment, teacher)) {
            return "redirect:" + baseRedirect + "&error=access_denied";
        }

        Map<Integer, Double> customWeights = new HashMap<>();
        for (Map.Entry<String, String> entry : allParams.entrySet()) {
            String key = entry.getKey();
            if (key != null && key.startsWith("weight_")) {
                try {
                    Integer ltId = Integer.parseInt(key.substring("weight_".length()));
                    String rawWeight = entry.getValue() != null ? entry.getValue().trim().replace(',', '.') : "";
                    if (!rawWeight.isEmpty()) {
                        double parsedWeight = Double.parseDouble(rawWeight);
                        if (parsedWeight > 0) {
                            customWeights.put(ltId, parsedWeight);
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }

        try {
            lessonTypeResolver.saveEnrollmentSettings(enrollment, enabledTypeIds, customWeights);
        } catch (IllegalArgumentException ex) {
            return "redirect:" + baseRedirect + "&error=lesson_types_invalid";
        }

        String auditMsg = String.format(
                "Вчитель %s оновив індивідуальні види занять та коефіцієнти для журналу «%s — %s».",
                teacher.getFullName(),
                enrollment.getTargetDisplayName(),
                enrollment.getSubject() != null ? enrollment.getSubject().getName() : "");
        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        return "redirect:" + baseRedirect + "&saved=lesson_types";
    }

    @PostMapping("/gradebook/lesson-types/reset")
    @Transactional
    public String resetEnrollmentLessonTypes(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false, defaultValue = "gradebook") String redirectTo,
            HttpSession session) {

        String baseRedirect = "page".equalsIgnoreCase(redirectTo)
                ? "/teacher/lesson-types?enrollmentId=" + enrollmentId
                : "/teacher/gradebook?enrollmentId=" + enrollmentId + (termId != null ? "&termId=" + termId : "");

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (enrollment == null || !isOriginalTeacher(enrollment, teacher)) {
            return "redirect:" + baseRedirect + "&error=access_denied";
        }

        lessonTypeResolver.resetEnrollmentSettings(enrollment);

        String auditMsg = String.format(
                "Вчитель %s скинув види занять журналу «%s — %s» до шкільних налаштувань за замовчуванням.",
                teacher.getFullName(),
                enrollment.getTargetDisplayName(),
                enrollment.getSubject() != null ? enrollment.getSubject().getName() : "");
        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        return "redirect:" + baseRedirect + "&saved=lesson_types_reset";
    }

    private Integer parseInteger(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.intValue();
        try {
            String s = String.valueOf(val).trim();
            return s.isEmpty() ? null : Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // =========================================================================
    // РОЗКЛАД ВЧИТЕЛЯ ТА КАБІНЕТ УРОКІВ
    // =========================================================================

    @GetMapping("/schedule")
    @Transactional(readOnly = true)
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

        School school = resolveTeacherSchool(user, ownEnrollments, todaySubstituteEnrollments, null);
        Integer schoolId = (school != null) ? school.getId() : null;

        AcademicCalendarService.WeekScheduleSummary weekSummary = (schoolId != null)
                ? academicCalendarService.evaluateWeek(schoolId, weekStart, null)
                : null;

        boolean isNumeratorWeek = resolveIsNumeratorWeek(school, weekStart);
        String weekParity = isNumeratorWeek ? "NUMERATOR" : "DENOMINATOR";
        String weekParityLabel = isNumeratorWeek ? "Чисельник" : "Знаменник";

        WeeklyScheduleBuildResult buildResult =
                buildWeeklyScheduleDetailed(user, ownEnrollments, weekStart, isNumeratorWeek, weekSummary);
        List<ScheduleDayView> allSevenDays = buildResult.getDays();

        boolean hasSundayLessons = allSevenDays.stream()
                .filter(d -> d.getDayOfWeek() == DayOfWeek.SUNDAY)
                .anyMatch(d -> !d.getSlots().isEmpty());

        List<ScheduleDayView> weekDays = allSevenDays.stream()
                .filter(d -> hasSundayLessons || d.getDayOfWeek() != DayOfWeek.SUNDAY)
                .collect(Collectors.toList());

        boolean hideEntireGrid = (weekSummary != null && weekSummary.isHideEntireGrid())
                || weekDays.stream().noneMatch(ScheduleDayView::isWorking);

        String bannerReason = (weekSummary != null && weekSummary.getBannerReason() != null && !weekSummary.getBannerReason().isBlank())
                ? weekSummary.getBannerReason()
                : "Канікули";

        List<ScheduleDayView> nonWorkingDaysList = hideEntireGrid
                ? Collections.emptyList()
                : weekDays.stream().filter(d -> !d.isWorking()).collect(Collectors.toList());

        List<SchoolShift> schoolShifts = getSchoolShiftsSorted(schoolId);
        List<SchoolBell> schoolBells = getSchoolBellsSorted(schoolId);
        List<ScheduleMatrixRow> scheduleMatrix = buildScheduleMatrix(weekDays, schoolShifts, schoolBells);

        Map<Integer, SchoolBell> bellsByLessonNum = new LinkedHashMap<>();
        for (SchoolBell bell : schoolBells) {
            if (bell.getLessonNumber() != null && !bellsByLessonNum.containsKey(bell.getLessonNumber())) {
                bellsByLessonNum.put(bell.getLessonNumber(), bell);
            }
        }

        Set<Integer> lessonNumbersSet = new TreeSet<>(bellsByLessonNum.keySet());
        Map<Integer, Map<DayOfWeek, List<ScheduleSlotView>>> itemsGrid = new LinkedHashMap<>();

        for (ScheduleDayView day : weekDays) {
            if (!day.isWorking()) {
                continue;
            }
            for (ScheduleSlotView slot : day.getSlots()) {
                int lessonNum = (slot.getLessonNumber() != null) ? slot.getLessonNumber() : 1;
                lessonNumbersSet.add(lessonNum);
                itemsGrid.computeIfAbsent(lessonNum, k -> new EnumMap<>(DayOfWeek.class))
                        .computeIfAbsent(day.getDayOfWeek(), k -> new ArrayList<>())
                        .add(slot);
            }
        }

        TeacherScheduleView teacherSchedule = new TeacherScheduleView(
                hideEntireGrid,
                bannerReason,
                buildResult.getHiddenFirstGradeSlotsCount(),
                new ArrayList<>(lessonNumbersSet),
                bellsByLessonNum,
                itemsGrid
        );

        List<ScheduleSlotView> allRenderedSlots = hideEntireGrid
                ? Collections.emptyList()
                : weekDays.stream()
                        .filter(ScheduleDayView::isWorking)
                        .flatMap(d -> d.getSlots().stream())
                        .collect(Collectors.toList());

        long totalLessonsCount = allRenderedSlots.stream()
                .filter(s -> !s.isReplacedByOther())
                .count();

        long ownLessonsCount = allRenderedSlots.stream()
                .filter(s -> !s.isSubstituteForOther() && !s.isReplacedByOther())
                .count();

        long substituteLessonsCount = allRenderedSlots.stream()
                .filter(ScheduleSlotView::isSubstituteForOther)
                .count();

        long replacedLessonsCount = allRenderedSlots.stream()
                .filter(ScheduleSlotView::isReplacedByOther)
                .count();

        long wholeClassCount = allRenderedSlots.stream()
                .filter(s -> "WHOLE_CLASS".equals(s.getCategory()))
                .count();

        long subgroupCount = allRenderedSlots.stream()
                .filter(s -> "SUBGROUP".equals(s.getCategory()))
                .count();

        long individualCount = allRenderedSlots.stream()
                .filter(s -> "INDIVIDUAL".equals(s.getCategory()))
                .count();

        long totalMinutes = allRenderedSlots.stream()
                .filter(s -> !s.isReplacedByOther() && s.getStartTime() != null && s.getEndTime() != null)
                .mapToLong(s -> Math.max(0, Duration.between(s.getStartTime(), s.getEndTime()).toMinutes()))
                .sum();

        String formattedDuration = (totalMinutes / 60) + " год " + (totalMinutes % 60) + " хв";

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());
        model.addAttribute("school", school);
        model.addAttribute("activeSubstitutions", todaySubstitutions);
        model.addAttribute("curatedGroups", getCuratedGroupsSorted(user.getId()));
        model.addAttribute("isSubstituteMode", false);

        model.addAttribute("today", today);
        model.addAttribute("referenceDate", referenceDate);
        model.addAttribute("weekStart", weekStart);
        model.addAttribute("weekEnd", weekEnd);
        model.addAttribute("prevWeekDate", weekStart.minusWeeks(1));
        model.addAttribute("nextWeekDate", weekStart.plusWeeks(1));
        model.addAttribute("isCurrentWeek", weekStart.equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));

        model.addAttribute("teacherSchedule", teacherSchedule);
        model.addAttribute("nonWorkingDaysList", nonWorkingDaysList);
        model.addAttribute("weekSummary", weekSummary);
        model.addAttribute("isNumeratorWeek", isNumeratorWeek);
        model.addAttribute("weekParity", weekParity);
        model.addAttribute("weekParityLabel", weekParityLabel);

        model.addAttribute("weekDays", weekDays);
        model.addAttribute("scheduleMatrix", scheduleMatrix);
        model.addAttribute("schoolShifts", schoolShifts);
        model.addAttribute("schoolBells", schoolBells);
        model.addAttribute("hasMultiShift", schoolShifts.size() > 1);
        model.addAttribute("hasSundayLessons", hasSundayLessons);

        model.addAttribute("totalLessonsCount", totalLessonsCount);
        model.addAttribute("ownLessonsCount", ownLessonsCount);
        model.addAttribute("substituteLessonsCount", substituteLessonsCount);
        model.addAttribute("replacedLessonsCount", replacedLessonsCount);
        model.addAttribute("wholeClassCount", wholeClassCount);
        model.addAttribute("subgroupCount", subgroupCount);
        model.addAttribute("individualCount", individualCount);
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
        model.addAttribute("curatedGroups", getCuratedGroupsSorted(user.getId()));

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

            List<EffectiveLessonTypeDto> enabledLessonTypes =
                    lessonTypeResolver.getEnabledForEnrollment(selectedEnrollment);
            List<EffectiveLessonTypeDto> allLessonTypes =
                    lessonTypeResolver.resolveAllForEnrollment(selectedEnrollment);
            Map<String, EffectiveLessonTypeDto> lessonTypeMap =
                    lessonTypeResolver.getEffectiveMapByCode(selectedEnrollment);

            model.addAttribute("lessonTypes", enabledLessonTypes);
            model.addAttribute("allLessonTypes", allLessonTypes);
            model.addAttribute("lessonTypeMap", lessonTypeMap);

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
                List<User> groupStudents = new ArrayList<>(groupWithStudents.getOnsiteStudents());
                groupStudents.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));
                model.addAttribute("groupStudents", groupStudents);
                model.addAttribute("individualStudentsCount", groupWithStudents.getIndividualStudents().size());
            } else {
                model.addAttribute("groupStudents", Collections.emptyList());
                model.addAttribute("individualStudentsCount", 0);
            }

            List<LessonSession> conductedSessions = sessions.stream()
                    .filter(LessonSession::isConducted)
                    .collect(Collectors.toList());
            List<LessonRecord> conductedRecords = records.stream()
                    .filter(r -> r.getSession() == null || r.getSession().isConducted())
                    .collect(Collectors.toList());

            double averageGrade = conductedRecords.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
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

            long totalLessons = conductedSessions.size();
            long plannedLessonsCount = sessions.stream().filter(LessonSession::isPlanned).count();
            long gradedLessons = conductedRecords.stream().filter(r -> r.getGrade() != null).count();
            model.addAttribute("totalLessons", totalLessons);
            model.addAttribute("plannedLessonsCount", plannedLessonsCount);
            model.addAttribute("gradedLessons", gradedLessons);

            long presentCount = conductedRecords.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (!conductedRecords.isEmpty()) ? (int) ((presentCount * 100) / conductedRecords.size()) : 0;
            model.addAttribute("attendancePct", attendancePct);

            long cntPractical = conductedSessions.stream().filter(s -> "PRACTICAL".equals(s.getLessonType())).count();
            long cntTheory = conductedSessions.stream().filter(s -> "THEORY".equals(s.getLessonType())).count();
            long cntConcert = conductedSessions.stream().filter(s -> "CONCERT".equals(s.getLessonType())).count();
            long cntExam = conductedSessions.stream().filter(s -> "EXAM".equals(s.getLessonType())).count();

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
            model.addAttribute("plannedLessonsCount", 0L);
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
            
            Map<String, EffectiveLessonTypeDto> fallbackMap = lessonTypeResolver.getSchoolMapByCode(
                    resolveTeacherSchool(user, enrollments, substituteEnrollments, null));
            List<EffectiveLessonTypeDto> fallbackList = new ArrayList<>(fallbackMap.values());
            model.addAttribute("lessonTypes", fallbackList);
            model.addAttribute("allLessonTypes", fallbackList);
            model.addAttribute("lessonTypeMap", fallbackMap);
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
            @RequestParam(required = false) String status,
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

        if (status != null && !status.isBlank()) {
            applyExplicitStatus(lessonSession, status);
        } else if (isNew && checkDate.isAfter(LocalDate.now())
                && normalizedGrade == null
                && Boolean.TRUE.equals(isPresent)
                && (topic == null || topic.isBlank())
                && (homework == null || homework.isBlank())) {
            lessonSession.markPlanned();
        } else {
            lessonSession.markConducted();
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
            @RequestParam(required = false) String status,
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

        boolean hasAnyGradeOrAbsence = lessonSession.getRecords() != null && lessonSession.getRecords().stream()
                .anyMatch(r -> (r.getGrade() != null && r.getGrade() > 0)
                        || Boolean.FALSE.equals(r.getIsPresent()));

        if (status != null && !status.isBlank()) {
            applyExplicitStatus(lessonSession, status);
        } else if (isNew && checkDate.isAfter(LocalDate.now())
                && !hasAnyGradeOrAbsence
                && (topic == null || topic.isBlank())
                && (homework == null || homework.isBlank())) {
            lessonSession.markPlanned();
        } else {
            lessonSession.markConducted();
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

    // =========================================================================
    // ПОБУДОВА РОЗКЛАДУ, СІТКИ ДЗВІНКІВ ТА МАТРИЦІ [УРОК / ЧАС x ДНІ ТИЖНЯ]
    // =========================================================================

    private boolean resolveIsNumeratorWeek(School school, LocalDate weekStart) {
        LocalDate anchorDate = null;
        if (school != null && school.getId() != null) {
            AcademicYear activeYear = academicYearRepo.findActiveWithTerms(school.getId()).orElse(null);
            if (activeYear != null && activeYear.getTerms() != null && !activeYear.getTerms().isEmpty()) {
                anchorDate = activeYear.getTerms().stream()
                        .map(AcademicTerm::getStartDate)
                        .filter(Objects::nonNull)
                        .min(LocalDate::compareTo)
                        .orElse(null);
            }
            if (anchorDate == null && school.getSemesterStartDate() != null) {
                anchorDate = school.getSemesterStartDate();
            }
        }
        if (anchorDate == null) {
            int startYear = (weekStart.getMonthValue() >= 9) ? weekStart.getYear() : weekStart.getYear() - 1;
            anchorDate = LocalDate.of(startYear, 9, 1);
        }
        LocalDate anchorMonday = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        long weeksBetween = ChronoUnit.WEEKS.between(anchorMonday, weekStart);
        return Math.floorMod(weeksBetween, 2) == 0;
    }

    private String resolveLessonCategory(Enrollment en) {
        if (en == null || !en.isGroupEnrollment() || en.getStudyGroup() == null) {
            return "INDIVIDUAL";
        }
        StudyGroup sg = en.getStudyGroup();
        if (sg.getParentGroup() != null || "SUBGROUP".equalsIgnoreCase(sg.getGroupType())) {
            return "SUBGROUP";
        }
        return "WHOLE_CLASS";
    }

    private String getLessonCategoryLabel(String category) {
        if ("SUBGROUP".equals(category)) {
            return "Підгрупа";
        }
        if ("INDIVIDUAL".equals(category)) {
            return "Індивідуальне";
        }
        return "Весь клас";
    }

    private List<SchoolShift> getSchoolShiftsSorted(Integer schoolId) {
        if (schoolId == null) {
            return Collections.emptyList();
        }
        return schoolShiftRepo.findAll().stream()
                .filter(sh -> sh.getSchool() != null && Objects.equals(sh.getSchool().getId(), schoolId))
                .sorted(Comparator
                        .comparing(SchoolShift::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SchoolShift::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    private List<SchoolBell> getSchoolBellsSorted(Integer schoolId) {
        if (schoolId == null) {
            return Collections.emptyList();
        }
        return schoolBellRepo.findAll().stream()
                .filter(b -> b.getSchool() != null && Objects.equals(b.getSchool().getId(), schoolId))
                .sorted(Comparator
                        .comparing((SchoolBell b) -> b.getShift() != null && b.getShift().getSortOrder() != null
                                ? b.getShift().getSortOrder()
                                : 0)
                        .thenComparing(SchoolBell::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SchoolBell::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    private List<ScheduleDayView> buildWeeklySchedule(User teacher,
                                                      List<Enrollment> ownEnrollments,
                                                      LocalDate anyDateInWeek) {
        LocalDate weekStart = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        School school = resolveTeacherSchool(teacher, ownEnrollments, Collections.emptyList(), null);
        boolean isNumeratorWeek = resolveIsNumeratorWeek(school, weekStart);
        return buildWeeklySchedule(teacher, ownEnrollments, anyDateInWeek, isNumeratorWeek);
    }

    private List<ScheduleDayView> buildWeeklySchedule(User teacher,
                                                      List<Enrollment> ownEnrollments,
                                                      LocalDate anyDateInWeek,
                                                      boolean isNumeratorWeek) {
        return buildWeeklyScheduleDetailed(teacher, ownEnrollments, anyDateInWeek, isNumeratorWeek, null).getDays();
    }

    private WeeklyScheduleBuildResult buildWeeklyScheduleDetailed(
            User teacher,
            List<Enrollment> ownEnrollments,
            LocalDate anyDateInWeek,
            boolean isNumeratorWeek,
            AcademicCalendarService.WeekScheduleSummary weekSummary) {

        LocalDate weekStart = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate today = LocalDate.now();

        List<TeacherSubstitution> incomingSubstitutions =
                substitutionRepo.findActiveForSubstitutesInRange(teacher.getId(), weekStart, weekEnd);

        List<Enrollment> incomingEnrollments = incomingSubstitutions.stream()
                .map(TeacherSubstitution::getEnrollment)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        School school = resolveTeacherSchool(teacher, ownEnrollments, incomingEnrollments, null);
        Integer schoolId = (school != null) ? school.getId() : null;
        List<SchoolBell> schoolBells = getSchoolBellsSorted(schoolId);

        boolean wholeWeekHidden = (weekSummary != null && weekSummary.isHideEntireGrid());
        String summaryReason = (weekSummary != null && weekSummary.getBannerReason() != null && !weekSummary.getBannerReason().isBlank())
                ? weekSummary.getBannerReason()
                : null;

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

        int hiddenFirstGradeSlotsCount = 0;
        List<ScheduleDayView> days = new ArrayList<>();

        for (int i = 0; i < 7; i++) {
            LocalDate currentDate = weekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();
            boolean isSchoolHoliday = wholeWeekHidden
                    || ((schoolId != null) && academicCalendarService.isLessonHiddenOnDate(schoolId, currentDate, null));
            String nonWorkingReason = isSchoolHoliday
                    ? (summaryReason != null ? summaryReason : "Вихідний / святковий день")
                    : null;

            List<ScheduleSlotView> daySlots = new ArrayList<>();

            for (ScheduleSlot slot : allSlots) {
                if (!slot.isActiveOnDate(currentDate)) {
                    continue;
                }

                Enrollment en = slot.getEnrollment();
                if (en == null) {
                    continue;
                }

                if (schoolId != null
                        && academicCalendarService.isLessonHiddenOnDate(schoolId, currentDate, en.getStudyGroup())) {
                    if (!isSchoolHoliday && en.getStudyGroup() != null) {
                        hiddenFirstGradeSlotsCount++;
                    }
                    continue;
                }

                String slotParity = (slot.getWeekParity() != null && !slot.getWeekParity().isBlank())
                        ? slot.getWeekParity().trim().toUpperCase(Locale.ROOT)
                        : "EVERY";
                String slotParityLabel = switch (slotParity) {
                    case "NUMERATOR" -> "Чисельник";
                    case "DENOMINATOR" -> "Знаменник";
                    default -> "Щотижня";
                };

                String category = resolveLessonCategory(en);
                String categoryLabel = getLessonCategoryLabel(category);
                Optional<SchoolBell> matchedBell = findMatchingBell(slot, schoolBells);
                Integer shiftNumber = matchedBell
                        .map(b -> b.getShift() != null
                                ? (b.getShift().getSortOrder() != null ? b.getShift().getSortOrder() : b.getShift().getId())
                                : null)
                        .orElse(null);
                String shiftName = matchedBell
                        .map(b -> b.getShift() != null ? b.getShift().getName() : null)
                        .orElse(null);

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
                            reason,
                            category,
                            categoryLabel,
                            shiftNumber,
                            shiftName,
                            slotParity,
                            slotParityLabel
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
                                activeIncoming.getReason(),
                                category,
                                categoryLabel,
                                shiftNumber,
                                shiftName,
                                slotParity,
                                slotParityLabel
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
                    isSchoolHoliday,
                    nonWorkingReason,
                    daySlots
            ));
        }

        return new WeeklyScheduleBuildResult(days, hiddenFirstGradeSlotsCount);
    }

    private Optional<SchoolBell> findMatchingBell(ScheduleSlot slot, List<SchoolBell> bells) {
        if (slot == null || bells == null || bells.isEmpty()) {
            return Optional.empty();
        }
        LocalTime slotStart = slot.getStartTime() != null ? slot.getStartTime().withSecond(0).withNano(0) : null;
        Integer lessonNum = slot.getLessonNumber();

        if (lessonNum != null && slotStart != null) {
            Optional<SchoolBell> exact = bells.stream()
                    .filter(b -> Objects.equals(b.getLessonNumber(), lessonNum)
                            && b.getStartTime() != null
                            && b.getStartTime().withSecond(0).withNano(0).equals(slotStart))
                    .findFirst();
            if (exact.isPresent()) {
                return exact;
            }
        }
        if (slotStart != null) {
            Optional<SchoolBell> byTime = bells.stream()
                    .filter(b -> b.getStartTime() != null
                            && b.getStartTime().withSecond(0).withNano(0).equals(slotStart))
                    .findFirst();
            if (byTime.isPresent()) {
                return byTime;
            }
        }
        if (lessonNum != null) {
            return bells.stream()
                    .filter(b -> Objects.equals(b.getLessonNumber(), lessonNum))
                    .findFirst();
        }
        return Optional.empty();
    }

    private Optional<SchoolBell> findMatchingBellForView(ScheduleSlotView slotView, List<SchoolBell> bells) {
        if (slotView == null || bells == null || bells.isEmpty()) {
            return Optional.empty();
        }
        LocalTime slotStart = slotView.getStartTime() != null ? slotView.getStartTime().withSecond(0).withNano(0) : null;
        Integer lessonNum = slotView.getLessonNumber();

        if (lessonNum != null && slotStart != null) {
            Optional<SchoolBell> exact = bells.stream()
                    .filter(b -> Objects.equals(b.getLessonNumber(), lessonNum)
                            && b.getStartTime() != null
                            && b.getStartTime().withSecond(0).withNano(0).equals(slotStart))
                    .findFirst();
            if (exact.isPresent()) {
                return exact;
            }
        }
        if (slotStart != null) {
            Optional<SchoolBell> byTime = bells.stream()
                    .filter(b -> b.getStartTime() != null
                            && b.getStartTime().withSecond(0).withNano(0).equals(slotStart))
                    .findFirst();
            if (byTime.isPresent()) {
                return byTime;
            }
        }
        if (lessonNum != null) {
            return bells.stream()
                    .filter(b -> Objects.equals(b.getLessonNumber(), lessonNum))
                    .findFirst();
        }
        return Optional.empty();
    }

    private List<ScheduleMatrixRow> buildScheduleMatrix(List<ScheduleDayView> weekDays,
                                                        List<SchoolShift> schoolShifts,
                                                        List<SchoolBell> schoolBells) {
        Map<String, ScheduleMatrixRow> rowsByKey = new LinkedHashMap<>();
        Set<Integer> usedShiftIds = new LinkedHashSet<>();

        for (ScheduleDayView day : weekDays) {
            for (ScheduleSlotView slot : day.getSlots()) {
                Optional<SchoolBell> matched = findMatchingBellForView(slot, schoolBells);
                if (matched.isPresent() && matched.get().getShift() != null && matched.get().getShift().getId() != null) {
                    usedShiftIds.add(matched.get().getShift().getId());
                }
            }
        }

        if (usedShiftIds.isEmpty() && !schoolShifts.isEmpty() && schoolShifts.get(0).getId() != null) {
            usedShiftIds.add(schoolShifts.get(0).getId());
        }

        for (SchoolBell bell : schoolBells) {
            SchoolShift shift = bell.getShift();
            boolean includeBell = (shift == null)
                    || schoolShifts.size() <= 1
                    || (shift.getId() != null && usedShiftIds.contains(shift.getId()));
            if (!includeBell) {
                continue;
            }
            String key = "BELL_" + bell.getId();
            Integer shiftOrder = shift != null
                    ? (shift.getSortOrder() != null ? shift.getSortOrder() : shift.getId())
                    : null;
            rowsByKey.putIfAbsent(key, new ScheduleMatrixRow(
                    key,
                    bell.getLessonNumber(),
                    bell.getStartTime(),
                    bell.getEndTime(),
                    shiftOrder,
                    shift != null ? shift.getName() : null,
                    true
            ));
        }

        for (ScheduleDayView day : weekDays) {
            DayOfWeek dow = day.getDayOfWeek();
            for (ScheduleSlotView slot : day.getSlots()) {
                Optional<SchoolBell> matched = findMatchingBellForView(slot, schoolBells);
                String rowKey;
                if (matched.isPresent() && rowsByKey.containsKey("BELL_" + matched.get().getId())) {
                    rowKey = "BELL_" + matched.get().getId();
                } else {
                    LocalTime st = slot.getStartTime() != null ? slot.getStartTime().withSecond(0).withNano(0) : null;
                    LocalTime et = slot.getEndTime() != null ? slot.getEndTime().withSecond(0).withNano(0) : null;
                    rowKey = "CUSTOM_" + (slot.getLessonNumber() != null ? slot.getLessonNumber() : 0)
                            + "_" + (st != null ? st : "none")
                            + "_" + (et != null ? et : "none");
                    rowsByKey.putIfAbsent(rowKey, new ScheduleMatrixRow(
                            rowKey,
                            slot.getLessonNumber(),
                            slot.getStartTime(),
                            slot.getEndTime(),
                            slot.getShiftNumber(),
                            slot.getShiftName(),
                            false
                    ));
                }
                rowsByKey.get(rowKey).addSlot(dow, slot);
            }
        }

        List<ScheduleMatrixRow> rows = new ArrayList<>(rowsByKey.values());
        rows.sort(Comparator
                .comparing(ScheduleMatrixRow::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ScheduleMatrixRow::getShiftNumber, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ScheduleMatrixRow::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder())));

        return rows;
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

    // =========================================================================
    // VIEW DTO ДЛЯ РОЗКЛАДУ ВЧИТЕЛЯ ТА МАТРИЦІ
    // =========================================================================

    public static class WeeklyScheduleBuildResult {
        private final List<ScheduleDayView> days;
        private final int hiddenFirstGradeSlotsCount;

        public WeeklyScheduleBuildResult(List<ScheduleDayView> days, int hiddenFirstGradeSlotsCount) {
            this.days = days;
            this.hiddenFirstGradeSlotsCount = hiddenFirstGradeSlotsCount;
        }

        public List<ScheduleDayView> getDays() { return days; }
        public int getHiddenFirstGradeSlotsCount() { return hiddenFirstGradeSlotsCount; }
    }

    public static class TeacherScheduleView {
        private final boolean hideEntireGrid;
        private final String bannerReason;
        private final int hiddenFirstGradeSlotsCount;
        private final List<Integer> lessonNumbers;
        private final Map<Integer, SchoolBell> bellsByNumber;
        private final Map<Integer, Map<DayOfWeek, List<ScheduleSlotView>>> itemsGrid;

        public TeacherScheduleView(boolean hideEntireGrid,
                                   String bannerReason,
                                   int hiddenFirstGradeSlotsCount,
                                   List<Integer> lessonNumbers,
                                   Map<Integer, SchoolBell> bellsByNumber,
                                   Map<Integer, Map<DayOfWeek, List<ScheduleSlotView>>> itemsGrid) {
            this.hideEntireGrid = hideEntireGrid;
            this.bannerReason = bannerReason;
            this.hiddenFirstGradeSlotsCount = hiddenFirstGradeSlotsCount;
            this.lessonNumbers = lessonNumbers;
            this.bellsByNumber = bellsByNumber;
            this.itemsGrid = itemsGrid;
        }

        public boolean isHideEntireGrid() { return hideEntireGrid; }
        public String getBannerReason() { return bannerReason; }
        public int getHiddenFirstGradeSlotsCount() { return hiddenFirstGradeSlotsCount; }
        public List<Integer> getLessonNumbers() { return lessonNumbers; }
        public SchoolBell getBell(Integer lessonNum) { return bellsByNumber.get(lessonNum); }
        public List<ScheduleSlotView> getItems(Integer lessonNum, DayOfWeek dayOfWeek) {
            return itemsGrid.getOrDefault(lessonNum, Collections.emptyMap())
                            .getOrDefault(dayOfWeek, Collections.emptyList());
        }
    }

    public static class ScheduleMatrixRow {
        private final String rowKey;
        private final Integer lessonNumber;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final Integer shiftNumber;
        private final String shiftName;
        private final boolean fromBellGrid;
        private final Map<DayOfWeek, List<ScheduleSlotView>> cellsByDay;

        public ScheduleMatrixRow(String rowKey,
                                 Integer lessonNumber,
                                 LocalTime startTime,
                                 LocalTime endTime,
                                 Integer shiftNumber,
                                 String shiftName,
                                 boolean fromBellGrid) {
            this.rowKey = rowKey;
            this.lessonNumber = lessonNumber;
            this.startTime = startTime;
            this.endTime = endTime;
            this.shiftNumber = shiftNumber;
            this.shiftName = shiftName;
            this.fromBellGrid = fromBellGrid;
            this.cellsByDay = new EnumMap<>(DayOfWeek.class);
            for (DayOfWeek dow : DayOfWeek.values()) {
                this.cellsByDay.put(dow, new ArrayList<>());
            }
        }

        public void addSlot(DayOfWeek day, ScheduleSlotView slot) {
            if (day != null && slot != null) {
                this.cellsByDay.computeIfAbsent(day, k -> new ArrayList<>()).add(slot);
            }
        }

        public List<ScheduleSlotView> getSlotsForDay(DayOfWeek day) {
            return this.cellsByDay.getOrDefault(day, Collections.emptyList());
        }

        public boolean isHasAnyLessons() {
            return this.cellsByDay.values().stream().anyMatch(list -> !list.isEmpty());
        }

        public String getRowKey() { return rowKey; }
        public Integer getLessonNumber() { return lessonNumber; }
        public LocalTime getStartTime() { return startTime; }
        public LocalTime getEndTime() { return endTime; }
        public Integer getShiftNumber() { return shiftNumber; }
        public String getShiftName() { return shiftName; }
        public boolean isFromBellGrid() { return fromBellGrid; }
        public Map<DayOfWeek, List<ScheduleSlotView>> getCellsByDay() { return cellsByDay; }
    }

    public static class ScheduleDayView {
        private final DayOfWeek dayOfWeek;
        private final String dayName;
        private final String shortDayName;
        private final LocalDate date;
        private final boolean today;
        private final boolean holiday;
        private final String nonWorkingReason;
        private final List<ScheduleSlotView> slots;

        public ScheduleDayView(DayOfWeek dayOfWeek,
                               String dayName,
                               String shortDayName,
                               LocalDate date,
                               boolean today,
                               List<ScheduleSlotView> slots) {
            this(dayOfWeek, dayName, shortDayName, date, today, false, null, slots);
        }

        public ScheduleDayView(DayOfWeek dayOfWeek,
                               String dayName,
                               String shortDayName,
                               LocalDate date,
                               boolean today,
                               boolean holiday,
                               List<ScheduleSlotView> slots) {
            this(dayOfWeek, dayName, shortDayName, date, today, holiday, holiday ? "Вихідний / святковий день" : null, slots);
        }

        public ScheduleDayView(DayOfWeek dayOfWeek,
                               String dayName,
                               String shortDayName,
                               LocalDate date,
                               boolean today,
                               boolean holiday,
                               String nonWorkingReason,
                               List<ScheduleSlotView> slots) {
            this.dayOfWeek = dayOfWeek;
            this.dayName = dayName;
            this.shortDayName = shortDayName;
            this.date = date;
            this.today = today;
            this.holiday = holiday;
            this.nonWorkingReason = nonWorkingReason;
            this.slots = slots;
        }

        public DayOfWeek getDayOfWeek() { return dayOfWeek; }
        public String getDayName() { return dayName; }
        public String getShortDayName() { return shortDayName; }
        public LocalDate getDate() { return date; }
        public boolean isToday() { return today; }
        public boolean isHoliday() { return holiday; }
        public boolean isWorking() { return !holiday; }
        public String getNonWorkingReason() { return nonWorkingReason; }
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
        private final String category;
        private final String categoryLabel;
        private final Integer shiftNumber;
        private final String shiftName;
        private final String weekParity;
        private final String weekParityLabel;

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
            this(slotId, enrollmentId, lessonNumber, startTime, endTime, room, lessonType,
                    subjectName, targetName, groupEnrollment, substituteForOther, replacedByOther,
                    partnerTeacherName, substitutionReason,
                    groupEnrollment ? "WHOLE_CLASS" : "INDIVIDUAL",
                    groupEnrollment ? "Весь клас" : "Індивідуальне",
                    null, null, "NUMERATOR", "Чисельник");
        }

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
                                String substitutionReason,
                                String category,
                                String categoryLabel,
                                Integer shiftNumber,
                                String shiftName,
                                String weekParity,
                                String weekParityLabel) {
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
            this.category = category;
            this.categoryLabel = categoryLabel;
            this.shiftNumber = shiftNumber;
            this.shiftName = shiftName;
            this.weekParity = weekParity;
            this.weekParityLabel = weekParityLabel;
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
        public String getCategory() { return category; }
        public String getCategoryLabel() { return categoryLabel; }
        public Integer getShiftNumber() { return shiftNumber; }
        public String getShiftName() { return shiftName; }
        public String getWeekParity() { return weekParity; }
        public String getWeekParityLabel() { return weekParityLabel; }
    }
}