package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.CurriculumPlanItemRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.CuratorGradebookService;

import jakarta.servlet.http.HttpSession;

@Controller
public class AdminGradebookController {

    private static final Set<String> ABSENCE_CODES = Set.of("Н", "ХВ", "ПП");
    private static final Set<String> NUS_LEVELS = Set.of("В", "Д", "С", "П");
    private static final Set<String> SUMMARY_STATUS_CODES = Set.of("Н/А", "ЗВ", "ЗАР");

    private static final Comparator<Enrollment> ENROLLMENT_COMPARATOR = Comparator
            .comparingInt(Enrollment::getJournalOrder)
            .thenComparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null
                    ? en.getSubject().getName()
                    : "", String.CASE_INSENSITIVE_ORDER);

    private final EnrollmentRepository enrollmentRepo;
    private final LessonSessionRepository sessionRepo;
    private final StudyGroupRepository groupRepo;
    private final UserRepository userRepo;
    private final AcademicYearRepository academicYearRepo;
    private final SchoolLessonTypeRepository lessonTypeRepo;
    private final CurriculumPlanItemRepository planRepo;
    private final CuratorGradebookService curatorGradebookService;
    private final RabbitTemplate rabbitTemplate;

    public AdminGradebookController(EnrollmentRepository enrollmentRepo,
                                    LessonSessionRepository sessionRepo,
                                    StudyGroupRepository groupRepo,
                                    UserRepository userRepo,
                                    AcademicYearRepository academicYearRepo,
                                    SchoolLessonTypeRepository lessonTypeRepo,
                                    CurriculumPlanItemRepository planRepo,
                                    CuratorGradebookService curatorGradebookService,
                                    RabbitTemplate rabbitTemplate) {
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.groupRepo = groupRepo;
        this.userRepo = userRepo;
        this.academicYearRepo = academicYearRepo;
        this.lessonTypeRepo = lessonTypeRepo;
        this.planRepo = planRepo;
        this.curatorGradebookService = curatorGradebookService;
        this.rabbitTemplate = rabbitTemplate;
    }

    private boolean isAdmin(User user) {
        return user != null && ("ADMIN".equals(user.getRole()) || "SUPER_ADMIN".equals(user.getRole()));
    }

    private boolean canViewOrPrint(User user, Enrollment enrollment) {
        if (user == null || enrollment == null) {
            return false;
        }
        if (isAdmin(user)) {
            if (user.getSchool() != null && user.getSchool().getId() != null && enrollment.getSchool() != null) {
                return Objects.equals(user.getSchool().getId(), enrollment.getSchool().getId());
            }
            return true;
        }
        if ("TEACHER".equals(user.getRole())) {
            if (enrollment.getTeacher() != null && Objects.equals(enrollment.getTeacher().getId(), user.getId())) {
                return true;
            }
            return curatorGradebookService.canCuratorAccessEnrollment(user, enrollment);
        }
        return false;
    }

    private School resolveSchool(User user, List<Enrollment> enrollments) {
        if (user != null && user.getSchool() != null) {
            return user.getSchool();
        }
        for (Enrollment en : enrollments) {
            if (en != null && en.getSchool() != null) {
                return en.getSchool();
            }
        }
        return null;
    }

    private List<SchoolLessonType> getSchoolLessonTypes(School school) {
        if (school == null || school.getId() == null) {
            return Collections.emptyList();
        }
        return lessonTypeRepo.findAll().stream()
                .filter(lt -> lt.getSchool() != null && Objects.equals(lt.getSchool().getId(), school.getId()))
                .sorted(Comparator.comparing(SchoolLessonType::getId))
                .collect(Collectors.toList());
    }

    private boolean isSummaryLessonType(School school, String lessonTypeCode) {
        if (school == null || lessonTypeCode == null || lessonTypeCode.isBlank()) {
            return false;
        }
        return getSchoolLessonTypes(school).stream()
                .anyMatch(lt -> lessonTypeCode.equalsIgnoreCase(lt.getCode())
                        && Boolean.TRUE.equals(lt.getIsSummary()));
    }

    private AcademicTerm resolveSelectedTerm(AcademicYear activeYear, Integer termId) {
        if (activeYear == null || activeYear.getTerms() == null || activeYear.getTerms().isEmpty()) {
            return null;
        }
        List<AcademicTerm> terms = activeYear.getTerms().stream()
                .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

        if (termId != null) {
            return terms.stream()
                    .filter(t -> Objects.equals(t.getId(), termId))
                    .findFirst()
                    .orElse(terms.get(0));
        }

        LocalDate today = LocalDate.now();
        return terms.stream()
                .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                        && !today.isBefore(t.getStartDate()) && !today.isAfter(t.getEndDate()))
                .findFirst()
                .orElse(terms.get(0));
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

    // =========================================================================
    // 1. REST API ДЛЯ ВКЛАДКИ МОНІТОРИНГУ В ADMIN-DASHBOARD
    // =========================================================================

    @GetMapping("/admin/api/gradebooks")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getGradebooksMonitoringData(
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false) Integer teacherId,
            @RequestParam(required = false) Integer groupId,
            @RequestParam(required = false) String status,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (!isAdmin(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false));
        }

        Integer schoolIdFilter = (user.getSchool() != null) ? user.getSchool().getId() : null;
        List<Enrollment> schoolEnrollments = enrollmentRepo.findAll().stream()
                .filter(en -> schoolIdFilter == null
                        || (en.getSchool() != null && Objects.equals(en.getSchool().getId(), schoolIdFilter)))
                .sorted(ENROLLMENT_COMPARATOR)
                .collect(Collectors.toList());

        School school = resolveSchool(user, schoolEnrollments);
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        List<AcademicTerm> terms = (activeYear != null && activeYear.getTerms() != null)
                ? activeYear.getTerms().stream()
                    .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                    .collect(Collectors.toList())
                : Collections.emptyList();

        AcademicTerm selectedTerm = resolveSelectedTerm(activeYear, termId);

        Map<String, SchoolLessonType> lessonTypeByCode = new HashMap<>();
        for (SchoolLessonType lt : getSchoolLessonTypes(school)) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }

        List<Map<String, Object>> termDtos = new ArrayList<>();
        for (AcademicTerm t : terms) {
            termDtos.add(Map.of("id", t.getId(), "name", t.getName()));
        }

        Map<Integer, String> teacherMap = new LinkedHashMap<>();
        Map<Integer, String> groupMap = new LinkedHashMap<>();
        for (Enrollment en : schoolEnrollments) {
            if (en.getTeacher() != null && en.getTeacher().getId() != null) {
                teacherMap.putIfAbsent(en.getTeacher().getId(), en.getTeacherDisplayName());
            }
            if (en.isGroupEnrollment() && en.getStudyGroup() != null && en.getStudyGroup().getId() != null) {
                groupMap.putIfAbsent(en.getStudyGroup().getId(), en.getStudyGroup().getName());
            }
        }

        List<Map<String, Object>> teachersDto = teacherMap.entrySet().stream()
                .map(e -> Map.<String, Object>of("id", e.getKey(), "name", e.getValue()))
                .collect(Collectors.toList());
        List<Map<String, Object>> groupsDto = groupMap.entrySet().stream()
                .map(e -> Map.<String, Object>of("id", e.getKey(), "name", e.getValue()))
                .collect(Collectors.toList());

        List<Map<String, Object>> rows = new ArrayList<>();
        int totalJournals = 0;
        int okJournals = 0;
        int attentionJournals = 0;
        int emptyJournals = 0;
        long totalConductedLessons = 0;

        DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy");

        for (Enrollment en : schoolEnrollments) {
            if (teacherId != null && (en.getTeacher() == null || !Objects.equals(en.getTeacher().getId(), teacherId))) {
                continue;
            }
            if (groupId != null && (!en.isGroupEnrollment() || en.getStudyGroup() == null
                    || !Objects.equals(en.getStudyGroup().getId(), groupId))) {
                continue;
            }

            final AcademicTerm filterTerm = selectedTerm;
            List<LessonSession> allTermSessions = sessionRepo.findSessionsWithFilters(
                            en.getId(), null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"))
                    .stream()
                    .filter(s -> {
                        if (filterTerm == null || s.getLessonDate() == null) {
                            return true;
                        }
                        LocalDate d = s.getLessonDate().toLocalDate();
                        return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                    })
                    .collect(Collectors.toList());

            List<LessonSession> conductedSessions = allTermSessions.stream()
                    .filter(LessonSession::isConducted)
                    .collect(Collectors.toList());
            long plannedSessionsCount = allTermSessions.stream()
                    .filter(LessonSession::isPlanned)
                    .count();

            int sessionsCount = conductedSessions.size();
            int topicsFilled = 0;
            int summaryCols = 0;
            long gradesCount = 0;
            LocalDate lastLessonDate = null;

            for (LessonSession ls : conductedSessions) {
                if (ls.getTopic() != null && !ls.getTopic().isBlank()) {
                    topicsFilled++;
                }
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                if (lt != null && Boolean.TRUE.equals(lt.getIsSummary())) {
                    summaryCols++;
                }
                if (ls.getRecords() != null) {
                    for (LessonRecord rec : ls.getRecords()) {
                        if ((rec.getGrade() != null && rec.getGrade() > 0)
                                || Boolean.FALSE.equals(rec.getIsPresent())
                                || (rec.getTeacherComment() != null && !rec.getTeacherComment().isBlank())) {
                            gradesCount++;
                        }
                    }
                }
                if (ls.getLessonDate() != null) {
                    LocalDate d = ls.getLessonDate().toLocalDate();
                    if (lastLessonDate == null || d.isAfter(lastLessonDate)) {
                        lastLessonDate = d;
                    }
                }
            }

            int planItemsCount = (selectedTerm != null && selectedTerm.getId() != null)
                    ? planRepo.findByEnrollmentIdAndAcademicTermIdOrderByLessonOrderAscIdAsc(en.getId(), selectedTerm.getId()).size()
                    : planRepo.findByEnrollmentIdOrderByLessonOrderAscIdAsc(en.getId()).size();

            int topicPct = (sessionsCount > 0) ? (int) Math.round((topicsFilled * 100.0) / sessionsCount) : 0;
            String rowStatus = (sessionsCount == 0) ? "EMPTY" : (topicPct >= 80 ? "OK" : "WARNING");

            totalJournals++;
            totalConductedLessons += sessionsCount;
            if ("OK".equals(rowStatus)) okJournals++;
            else if ("WARNING".equals(rowStatus)) attentionJournals++;
            else emptyJournals++;

            if (status != null && !status.isBlank() && !status.equalsIgnoreCase(rowStatus)) {
                continue;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("enrollmentId", en.getId());
            row.put("targetName", en.getTargetDisplayName());
            row.put("subjectName", en.getSubject() != null ? en.getSubject().getName() : "");
            row.put("teacherName", en.getTeacherDisplayName());
            row.put("planItemsCount", planItemsCount);
            row.put("sessionsCount", sessionsCount);
            row.put("plannedSessionsCount", plannedSessionsCount);
            row.put("topicsFilled", topicsFilled);
            row.put("topicPct", topicPct);
            row.put("gradesCount", gradesCount);
            row.put("summaryCols", summaryCols);
            row.put("lastLessonDate", lastLessonDate != null ? lastLessonDate.format(dateFmt) : "—");
            row.put("status", rowStatus);
            rows.add(row);
        }

        int overallCompletionPct = (totalJournals > 0)
                ? (int) Math.round((okJournals * 100.0) / totalJournals)
                : 0;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("ok", true);
        response.put("selectedTermId", selectedTerm != null ? selectedTerm.getId() : null);
        response.put("terms", termDtos);
        response.put("teachers", teachersDto);
        response.put("groups", groupsDto);
        response.put("stats", Map.of(
                "totalJournals", totalJournals,
                "okJournals", okJournals,
                "attentionJournals", attentionJournals,
                "emptyJournals", emptyJournals,
                "totalConductedLessons", totalConductedLessons,
                "overallCompletionPct", overallCompletionPct
        ));
        response.put("rows", rows);

        return ResponseEntity.ok(response);
    }

    // =========================================================================
    // 2. REST API ДЕТАЛЕЙ ЖУРНАЛУ ДЛЯ МОДАЛЬНОГО ВІКНА ПЕРЕВІРКИ
    // =========================================================================

    @GetMapping("/admin/api/gradebooks/{enrollmentId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getGradebookDetailsJson(
            @PathVariable Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (!isAdmin(user)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("ok", false));
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (enrollment == null || !canViewOrPrint(user, enrollment)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("ok", false));
        }

        School school = enrollment.getSchool();
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;
        AcademicTerm selectedTerm = resolveSelectedTerm(activeYear, termId);

        Map<String, SchoolLessonType> lessonTypeByCode = new HashMap<>();
        for (SchoolLessonType lt : getSchoolLessonTypes(school)) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }

        List<User> roster = resolveRosterForEnrollment(enrollment);
        final AcademicTerm filterTerm = selectedTerm;
        List<LessonSession> sessions = sessionRepo.findSessionsWithFilters(
                        enrollment.getId(), null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"))
                .stream()
                .filter(s -> {
                    if (filterTerm == null || s.getLessonDate() == null) {
                        return true;
                    }
                    LocalDate d = s.getLessonDate().toLocalDate();
                    return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                })
                .collect(Collectors.toList());

        DateTimeFormatter shortFmt = DateTimeFormatter.ofPattern("dd.MM");
        DateTimeFormatter fullFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy");

        List<Map<String, Object>> sessionDtos = new ArrayList<>();
        Map<String, String> cells = new HashMap<>();

        for (LessonSession ls : sessions) {
            SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
            boolean isSummary = lt != null && Boolean.TRUE.equals(lt.getIsSummary());

            Map<String, Object> sDto = new LinkedHashMap<>();
            sDto.put("id", ls.getId());
            sDto.put("shortDate", ls.getLessonDate() != null ? ls.getLessonDate().format(shortFmt) : "");
            sDto.put("fullDate", ls.getLessonDate() != null ? ls.getLessonDate().format(fullFmt) : "");
            sDto.put("typeShort", lt != null ? lt.getShortName() : ls.getLessonType());
            sDto.put("typeName", lt != null ? lt.getName() : ls.getLessonType());
            sDto.put("badgeColor", lt != null ? lt.getBadgeColor() : "secondary");
            sDto.put("isSummary", isSummary);
            sDto.put("status", ls.getStatus());
            sDto.put("isPlanned", ls.isPlanned());
            sDto.put("topic", ls.getTopic() != null ? ls.getTopic() : "");
            sDto.put("homework", ls.getHomework() != null ? ls.getHomework() : "");
            sDto.put("conductedBy", enrollment.getTeacherDisplayName());
            sessionDtos.add(sDto);

            if (ls.getRecords() != null) {
                for (LessonRecord rec : ls.getRecords()) {
                    if (rec.getStudent() != null && rec.getStudent().getId() != null) {
                        cells.put(rec.getStudent().getId() + "_" + ls.getId(), formatRecordDisplayValue(rec));
                    }
                }
            }
        }

        List<Map<String, Object>> studentDtos = new ArrayList<>();
        for (User st : roster) {
            double weightedSum = 0.0;
            double totalWeight = 0.0;
            int totalMarked = 0;
            int presentCount = 0;

            for (LessonSession ls : sessions) {
                if (ls.isPlanned()) {
                    continue;
                }
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                boolean isSummary = lt != null && Boolean.TRUE.equals(lt.getIsSummary());
                double weight = (lt != null && lt.getWeight() != null && lt.getWeight() > 0) ? lt.getWeight() : 1.0;

                LessonRecord rec = (ls.getRecords() != null)
                        ? ls.getRecords().stream()
                            .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getId(), st.getId()))
                            .findFirst()
                            .orElse(null)
                        : null;

                if (rec != null && !isSummary) {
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

            String avg = totalWeight > 0 ? String.format(Locale.US, "%.1f", weightedSum / totalWeight) : "—";
            int att = totalMarked > 0 ? (int) Math.round((presentCount * 100.0) / totalMarked) : 100;

            studentDtos.add(Map.of(
                    "id", st.getId(),
                    "fullName", st.getFullName(),
                    "avg", avg,
                    "attPct", att
            ));
        }

        long conductedSessionsCount = sessions.stream().filter(LessonSession::isConducted).count();
        long plannedSessionsCount = sessions.stream().filter(LessonSession::isPlanned).count();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("ok", true);
        res.put("enrollmentId", enrollment.getId());
        res.put("selectedTermId", selectedTerm != null ? selectedTerm.getId() : null);
        res.put("title", enrollment.getTargetDisplayName() + " — " + (enrollment.getSubject() != null ? enrollment.getSubject().getName() : ""));
        res.put("subtitle", "Вчитель: " + enrollment.getTeacherDisplayName() + (selectedTerm != null ? " | " + selectedTerm.getName() : ""));
        res.put("conductedSessionsCount", conductedSessionsCount);
        res.put("plannedSessionsCount", plannedSessionsCount);
        res.put("students", studentDtos);
        res.put("sessions", sessionDtos);
        res.put("cells", cells);

        return ResponseEntity.ok(res);
    }

    // =========================================================================
    // 3. АДМІНІСТРАТИВНЕ КОРИГУВАННЯ ОЦІНКИ З ЗАПИСОМ У АУДИТ
    // =========================================================================

    @PostMapping("/admin/api/gradebooks/record/override")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> overrideGradeCellAjax(
            @RequestBody Map<String, Object> payload,
            HttpSession session) {

        User admin = (User) session.getAttribute("user");
        if (!isAdmin(admin)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("ok", false, "error", "Потрібні права адміністратора"));
        }

        Integer sessionId = parseInteger(payload.get("sessionId"));
        Integer studentId = parseInteger(payload.get("studentId"));
        String rawValue = payload.get("value") != null
                ? String.valueOf(payload.get("value")).trim().toUpperCase(Locale.ROOT)
                : "";
        String reason = payload.get("reason") != null
                ? String.valueOf(payload.get("reason")).trim()
                : "";

        if (sessionId == null || studentId == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("ok", false, "error", "Некоректні параметри комірки"));
        }
        if (reason.length() < 5) {
            return ResponseEntity.badRequest()
                    .body(Map.of("ok", false, "error", "Вкажіть офіційну підставу для виправлення запису (мінімум 5 символів)"));
        }

        LessonSession lessonSession = sessionRepo.findByIdWithRecords(sessionId).orElse(null);
        if (lessonSession == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("ok", false, "error", "Колонку заняття не знайдено"));
        }

        Enrollment enrollment = lessonSession.getEnrollment();
        if (!canViewOrPrint(admin, enrollment)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("ok", false, "error", "Немає доступу до журналу іншого закладу"));
        }

        User student = userRepo.findById(studentId).orElse(null);
        if (student == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("ok", false, "error", "Учня не знайдено"));
        }

        boolean isSummaryCol = isSummaryLessonType(enrollment.getSchool(), lessonSession.getLessonType());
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
        sessionRepo.save(lessonSession);

        String newDisplay = formatRecordDisplayValue(record);
        String dateStr = lessonSession.getLessonDate() != null
                ? lessonSession.getLessonDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                : "без дати";

        String auditMsg = String.format(
                "[АДМІН-КОРИГУВАННЯ ЖУРНАЛУ] Адміністратор %s змінив запис у журналі [%s — %s, дата %s] для учня %s: «%s» -> «%s». Підстава: %s.",
                admin.getFullName(),
                enrollment.getTargetDisplayName(),
                enrollment.getSubject().getName(),
                dateStr,
                student.getFullName(),
                oldDisplay.isEmpty() ? "порожньо" : oldDisplay,
                newDisplay.isEmpty() ? "порожньо" : newDisplay,
                reason);

        rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);

        if (!Objects.equals(oldDisplay, newDisplay)) {
            String studentMsg = String.format(
                    "Адміністрацією закладу оновлено запис у журналі з предмету «%s» (%s): %s (Підстава: %s).",
                    enrollment.getSubject().getName(),
                    dateStr,
                    newDisplay.isEmpty() ? "запис знято" : newDisplay,
                    reason);
            rabbitTemplate.convertAndSend("student-notifications-queue", student.getId() + ":" + studentMsg);
        }

        return ResponseEntity.ok(Map.of(
                "ok", true,
                "displayValue", newDisplay,
                "status", lessonSession.getStatus(),
                "isPlanned", lessonSession.isPlanned()
        ));
    }

    // =========================================================================
    // 4. ОФІЦІЙНА ДРУКОВАНА ФОРМА ЖУРНАЛУ (А4 ДЛЯ PDF / ДРУКУ)
    // =========================================================================

    @GetMapping("/admin/gradebooks/{enrollmentId}/print")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public String printGradebook(
            @PathVariable Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (enrollment == null || !canViewOrPrint(user, enrollment)) {
            return "redirect:/login";
        }

        School school = enrollment.getSchool();
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;
        AcademicTerm selectedTerm = resolveSelectedTerm(activeYear, termId);

        List<SchoolLessonType> schoolLessonTypes = getSchoolLessonTypes(school);
        Map<String, SchoolLessonType> lessonTypeByCode = new LinkedHashMap<>();
        for (SchoolLessonType lt : schoolLessonTypes) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }

        List<User> rosterStudents = resolveRosterForEnrollment(enrollment);
        final AcademicTerm filterTerm = selectedTerm;
        List<LessonSession> journalSessions = sessionRepo.findSessionsWithFilters(
                        enrollment.getId(), null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"))
                .stream()
                .filter(LessonSession::isConducted)
                .filter(s -> {
                    if (filterTerm == null || s.getLessonDate() == null) {
                        return true;
                    }
                    LocalDate d = s.getLessonDate().toLocalDate();
                    return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                })
                .collect(Collectors.toList());

        Map<String, String> cellDisplayMap = new HashMap<>();
        for (LessonSession ls : journalSessions) {
            if (ls.getRecords() != null && ls.getId() != null) {
                for (LessonRecord rec : ls.getRecords()) {
                    if (rec.getStudent() != null && rec.getStudent().getId() != null) {
                        cellDisplayMap.put(rec.getStudent().getId() + "_" + ls.getId(), formatRecordDisplayValue(rec));
                    }
                }
            }
        }

        Map<Integer, String> studentWeightedAvgMap = new HashMap<>();
        Map<Integer, Integer> studentAttendancePctMap = new HashMap<>();
        Map<Integer, Integer> studentAbsentCountMap = new HashMap<>();

        for (User st : rosterStudents) {
            double weightedSum = 0.0;
            double totalWeight = 0.0;
            int totalMarked = 0;
            int presentCount = 0;
            int absentCount = 0;

            for (LessonSession ls : journalSessions) {
                if (ls.isPlanned()) {
                    continue;
                }
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                boolean isSummaryCol = (lt != null && Boolean.TRUE.equals(lt.getIsSummary()));
                double weight = (lt != null && lt.getWeight() != null && lt.getWeight() > 0) ? lt.getWeight() : 1.0;

                LessonRecord rec = (ls.getRecords() != null)
                        ? ls.getRecords().stream()
                            .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getId(), st.getId()))
                            .findFirst()
                            .orElse(null)
                        : null;

                if (rec != null && !isSummaryCol) {
                    totalMarked++;
                    if (Boolean.TRUE.equals(rec.getIsPresent())) {
                        presentCount++;
                    } else {
                        absentCount++;
                    }
                    if (rec.getGrade() != null && rec.getGrade() > 0) {
                        weightedSum += rec.getGrade() * weight;
                        totalWeight += weight;
                    }
                }
            }

            studentWeightedAvgMap.put(st.getId(), totalWeight > 0 ? String.format(Locale.US, "%.1f", weightedSum / totalWeight) : "—");
            studentAttendancePctMap.put(st.getId(), totalMarked > 0 ? (int) Math.round((presentCount * 100.0) / totalMarked) : 100);
            studentAbsentCountMap.put(st.getId(), absentCount);
        }

        String curatorName = null;
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup sg = groupRepo.findByIdWithStudents(enrollment.getStudyGroup().getId())
                    .orElse(enrollment.getStudyGroup());
            if (sg.getCurator() != null) {
                curatorName = sg.getCurator().getFullName();
            }
        }

        model.addAttribute("school", school);
        model.addAttribute("enrollment", enrollment);
        model.addAttribute("curatorName", curatorName);
        model.addAttribute("activeYear", activeYear);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("lessonTypeByCode", lessonTypeByCode);
        model.addAttribute("rosterStudents", rosterStudents);
        model.addAttribute("journalSessions", journalSessions);
        model.addAttribute("cellDisplayMap", cellDisplayMap);
        model.addAttribute("studentWeightedAvgMap", studentWeightedAvgMap);
        model.addAttribute("studentAttendancePctMap", studentAttendancePctMap);
        model.addAttribute("studentAbsentCountMap", studentAbsentCountMap);
        model.addAttribute("generatedAt", LocalDateTime.now());

        return "gradebook-print";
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
}