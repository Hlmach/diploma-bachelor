package com.musicschool.diary.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.musicschool.diary.dto.EffectiveLessonTypeDto;
import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.CurriculumPlanItem;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.CurriculumPlanItemRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.service.AcademicCalendarService;
import com.musicschool.diary.service.LessonTypeResolverService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher/curriculum")
public class TeacherCurriculumController {

    private static final Comparator<Enrollment> ENROLLMENT_COMPARATOR = Comparator
            .comparingInt(Enrollment::getJournalOrder)
            .thenComparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null
                    ? en.getSubject().getName()
                    : "", String.CASE_INSENSITIVE_ORDER);

    private static final Comparator<StudyGroup> GROUP_COMPARATOR = Comparator
            .comparing(StudyGroup::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    private static final DateTimeFormatter EXPORT_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final EnrollmentRepository enrollmentRepo;
    private final AcademicYearRepository academicYearRepo;
    private final CurriculumPlanItemRepository planRepo;
    private final LessonSessionRepository sessionRepo;
    private final StudyGroupRepository groupRepo;
    private final ScheduleSlotRepository scheduleSlotRepo;
    private final AcademicCalendarService academicCalendarService;
    private final LessonTypeResolverService lessonTypeResolver;
    private final RabbitTemplate rabbitTemplate;

    public TeacherCurriculumController(EnrollmentRepository enrollmentRepo,
                                       AcademicYearRepository academicYearRepo,
                                       CurriculumPlanItemRepository planRepo,
                                       LessonSessionRepository sessionRepo,
                                       StudyGroupRepository groupRepo,
                                       ScheduleSlotRepository scheduleSlotRepo,
                                       AcademicCalendarService academicCalendarService,
                                       LessonTypeResolverService lessonTypeResolver,
                                       RabbitTemplate rabbitTemplate) {
        this.enrollmentRepo = enrollmentRepo;
        this.academicYearRepo = academicYearRepo;
        this.planRepo = planRepo;
        this.sessionRepo = sessionRepo;
        this.groupRepo = groupRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.academicCalendarService = academicCalendarService;
        this.lessonTypeResolver = lessonTypeResolver;
        this.rabbitTemplate = rabbitTemplate;
    }

    private boolean isOwner(Enrollment enrollment, User teacher) {
        return enrollment != null
                && enrollment.getTeacher() != null
                && teacher != null
                && Objects.equals(enrollment.getTeacher().getId(), teacher.getId());
    }

    private List<StudyGroup> getCuratedGroups(User teacher) {
        if (teacher == null || teacher.getId() == null) {
            return Collections.emptyList();
        }
        List<StudyGroup> groups = new ArrayList<>(groupRepo.findByCuratorIdAndIsActiveTrue(teacher.getId()));
        groups.sort(GROUP_COMPARATOR);
        return groups;
    }

    private List<User> resolveRosterForEnrollment(Enrollment enrollment) {
        if (enrollment == null) {
            return Collections.emptyList();
        }
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup groupWithStudents = groupRepo.findByIdWithStudents(enrollment.getStudyGroup().getId())
                    .orElse(enrollment.getStudyGroup());
            List<User> onsite = new ArrayList<>(groupWithStudents.getOnsiteStudents());
            onsite.sort(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
            return onsite;
        }
        if (enrollment.getStudent() != null) {
            return List.of(enrollment.getStudent());
        }
        return Collections.emptyList();
    }

    private List<EffectiveLessonTypeDto> getEffectiveLessonTypes(Enrollment enrollment, School fallbackSchool) {
        if (enrollment != null) {
            return lessonTypeResolver.resolveAllForEnrollment(enrollment);
        }
        if (fallbackSchool != null) {
            return new ArrayList<>(lessonTypeResolver.getSchoolMapByCode(fallbackSchool).values());
        }
        return Collections.emptyList();
    }

    private AcademicTerm resolveSelectedTerm(School school, Integer termId) {
        if (school == null || school.getId() == null) {
            return null;
        }
        AcademicYear activeYear = academicYearRepo.findActiveWithTerms(school.getId()).orElse(null);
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

    private List<CurriculumPlanItem> loadPlanItems(Integer enrollmentId, AcademicTerm term) {
        if (enrollmentId == null) {
            return Collections.emptyList();
        }
        if (term != null && term.getId() != null) {
            return planRepo.findByEnrollmentIdAndAcademicTermIdOrderByLessonOrderAscIdAsc(enrollmentId, term.getId());
        }
        return planRepo.findByEnrollmentIdOrderByLessonOrderAscIdAsc(enrollmentId);
    }

    private List<LessonSession> findTermSessions(Integer enrollmentId, AcademicTerm term) {
        if (enrollmentId == null) {
            return Collections.emptyList();
        }
        return sessionRepo.findSessionsWithFilters(
                        enrollmentId, null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"))
                .stream()
                .filter(s -> {
                    if (term == null || s.getLessonDate() == null) {
                        return true;
                    }
                    LocalDate d = s.getLessonDate().toLocalDate();
                    return (term.getStartDate() == null || !d.isBefore(term.getStartDate()))
                            && (term.getEndDate() == null || !d.isAfter(term.getEndDate()));
                })
                .collect(Collectors.toList());
    }

    private List<LessonSession> generatePlannedSessionsForTerm(
            Enrollment enrollment,
            User teacher,
            AcademicTerm term,
            List<CurriculumPlanItem> planItems,
            List<EffectiveLessonTypeDto> lessonTypes) {

        School school = enrollment.getSchool();
        LocalDate startDate = null;
        LocalDate endDate = null;

        if (term != null && term.getStartDate() != null && term.getEndDate() != null) {
            startDate = term.getStartDate();
            endDate = term.getEndDate();
        } else if (school != null && school.getSemesterStartDate() != null && school.getSemesterEndDate() != null) {
            startDate = school.getSemesterStartDate();
            endDate = school.getSemesterEndDate();
        }

        List<ScheduleSlot> slots = scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(List.of(enrollment.getId()));
        List<User> roster = resolveRosterForEnrollment(enrollment);
        StudyGroup group = enrollment.getStudyGroup();
        List<LessonSession> createdSessions = new ArrayList<>();

        if (!slots.isEmpty() && startDate != null && endDate != null) {
            Set<String> existingKeys = sessionRepo.findByEnrollmentIdOrderByLessonDateDesc(enrollment.getId()).stream()
                    .filter(s -> s.getLessonDate() != null)
                    .map(s -> s.getLessonDate().toLocalDate() + "_" + s.getLessonDate().toLocalTime().withSecond(0).withNano(0))
                    .collect(Collectors.toSet());

            for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
                if (school != null && school.getId() != null
                        && academicCalendarService.isLessonHiddenOnDate(school.getId(), d, group)) {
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
                    if (existingKeys.contains(key)) {
                        continue;
                    }

                    LessonSession ls = new LessonSession();
                    ls.setEnrollment(enrollment);
                    ls.setConductedByTeacher(teacher);
                    ls.setLessonDate(LocalDateTime.of(d, time));
                    ls.setLessonType(resolveLessonTypeCode(slot.getLessonType(), lessonTypes));
                    ls.setTopic("");
                    ls.setHomework("");
                    ls.setStatus(LessonSession.STATUS_PLANNED);

                    for (User student : roster) {
                        LessonRecord rec = new LessonRecord();
                        rec.setStudent(student);
                        rec.setIsPresent(true);
                        rec.setGrade(null);
                        ls.addRecord(rec);
                    }

                    createdSessions.add(sessionRepo.save(ls));
                    existingKeys.add(key);
                }
            }
        } else {
            Set<LocalDateTime> usedDateTimes = new HashSet<>();
            for (CurriculumPlanItem item : planItems) {
                if (item.getPlannedDate() == null) {
                    continue;
                }
                LocalDate d = item.getPlannedDate();
                if (startDate != null && d.isBefore(startDate)) {
                    continue;
                }
                if (endDate != null && d.isAfter(endDate)) {
                    continue;
                }

                LocalDateTime dt = d.atTime(8, 30);
                while (usedDateTimes.contains(dt)) {
                    dt = dt.plusMinutes(45);
                }
                usedDateTimes.add(dt);

                LessonSession ls = new LessonSession();
                ls.setEnrollment(enrollment);
                ls.setConductedByTeacher(teacher);
                ls.setLessonDate(dt);
                ls.setLessonType(resolveLessonTypeCode(item.getLessonType(), lessonTypes));
                ls.setTopic("");
                ls.setHomework("");
                ls.setStatus(LessonSession.STATUS_PLANNED);

                for (User student : roster) {
                    LessonRecord rec = new LessonRecord();
                    rec.setStudent(student);
                    rec.setIsPresent(true);
                    rec.setGrade(null);
                    ls.addRecord(rec);
                }

                createdSessions.add(sessionRepo.save(ls));
            }
        }

        createdSessions.sort(Comparator
                .comparing(LessonSession::getLessonDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(LessonSession::getId, Comparator.nullsLast(Comparator.naturalOrder())));

        return createdSessions;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public String viewCurriculum(
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        List<StudyGroup> curatedGroups = getCuratedGroups(user);
        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("curatedGroups", curatedGroups);

        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_COMPARATOR);

        if (enrollmentId == null && !ownEnrollments.isEmpty()) {
            enrollmentId = ownEnrollments.get(0).getId();
        }

        Enrollment selectedEnrollment = (enrollmentId != null)
                ? enrollmentRepo.findById(enrollmentId).orElse(null)
                : null;

        if (selectedEnrollment != null && !isOwner(selectedEnrollment, user)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        School school = (selectedEnrollment != null && selectedEnrollment.getSchool() != null)
                ? selectedEnrollment.getSchool()
                : (!ownEnrollments.isEmpty() && ownEnrollments.get(0).getSchool() != null
                        ? ownEnrollments.get(0).getSchool()
                        : (!curatedGroups.isEmpty() && curatedGroups.get(0).getSchool() != null
                                ? curatedGroups.get(0).getSchool()
                                : user.getSchool()));

        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        List<AcademicTerm> terms = (activeYear != null && activeYear.getTerms() != null)
                ? activeYear.getTerms().stream()
                    .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                    .collect(Collectors.toList())
                : Collections.emptyList();

        AcademicTerm selectedTerm = resolveSelectedTerm(school, termId);

        List<EffectiveLessonTypeDto> enabledLessonTypes = (selectedEnrollment != null)
                ? lessonTypeResolver.getEnabledForEnrollment(selectedEnrollment)
                : getEffectiveLessonTypes(null, school).stream()
                        .filter(EffectiveLessonTypeDto::isEnabled)
                        .toList();

        Map<String, EffectiveLessonTypeDto> lessonTypeByCode = (selectedEnrollment != null)
                ? lessonTypeResolver.getEffectiveMapByCode(selectedEnrollment)
                : lessonTypeResolver.getSchoolMapByCode(school);

        List<CurriculumPlanItem> planItems = (selectedEnrollment != null)
                ? loadPlanItems(selectedEnrollment.getId(), selectedTerm)
                : Collections.emptyList();

        int totalPlannedHours = planItems.stream()
                .mapToInt(item -> item.getHours() != null ? item.getHours() : 1)
                .sum();

        int nextOrder = planItems.stream()
                .mapToInt(item -> item.getLessonOrder() != null ? item.getLessonOrder() : 0)
                .max()
                .orElse(0) + 1;

        long gradebookSessionsCount = 0;
        long conductedSessionsCount = 0;
        long plannedSessionsCount = 0;
        boolean hasScheduleSlots = false;

        if (selectedEnrollment != null) {
            List<LessonSession> termSessions = findTermSessions(selectedEnrollment.getId(), selectedTerm);
            gradebookSessionsCount = termSessions.size();
            conductedSessionsCount = termSessions.stream().filter(LessonSession::isConducted).count();
            plannedSessionsCount = termSessions.stream().filter(LessonSession::isPlanned).count();
            hasScheduleSlots = !scheduleSlotRepo
                    .findActiveByEnrollmentIdsWithDetails(List.of(selectedEnrollment.getId()))
                    .isEmpty();
        }

        model.addAttribute("school", school);
        model.addAttribute("ownEnrollments", ownEnrollments);
        model.addAttribute("selectedEnrollment", selectedEnrollment);
        model.addAttribute("selectedEnrollmentId", selectedEnrollment != null ? selectedEnrollment.getId() : null);
        model.addAttribute("terms", terms);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("selectedTermId", selectedTerm != null ? selectedTerm.getId() : null);
        model.addAttribute("lessonTypes", enabledLessonTypes);
        model.addAttribute("lessonTypeByCode", lessonTypeByCode);
        model.addAttribute("planItems", planItems);
        model.addAttribute("totalPlannedHours", totalPlannedHours);
        model.addAttribute("nextOrder", nextOrder);
        model.addAttribute("gradebookSessionsCount", gradebookSessionsCount);
        model.addAttribute("conductedSessionsCount", conductedSessionsCount);
        model.addAttribute("plannedSessionsCount", plannedSessionsCount);
        model.addAttribute("hasScheduleSlots", hasScheduleSlots);

        return "teacher-curriculum";
    }

    @PostMapping("/item/save")
    @Transactional
    public String savePlanItem(
            @RequestParam(required = false) Integer id,
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(defaultValue = "1") Integer lessonOrder,
            @RequestParam(defaultValue = "1") Integer hours,
            @RequestParam(defaultValue = "LESSON") String lessonType,
            @RequestParam String topic,
            @RequestParam(required = false) String homework,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedDate,
            @RequestParam(required = false) String notes,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        List<EffectiveLessonTypeDto> lessonTypes = getEffectiveLessonTypes(enrollment, enrollment.getSchool());

        CurriculumPlanItem item = (id != null)
                ? planRepo.findById(id).orElse(new CurriculumPlanItem())
                : new CurriculumPlanItem();

        if (item.getEnrollment() != null && !isOwner(item.getEnrollment(), teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        item.setEnrollment(enrollment);
        item.setAcademicTerm(term);
        item.setLessonOrder(lessonOrder != null && lessonOrder > 0 ? lessonOrder : 1);
        item.setHours(hours != null && hours > 0 ? hours : 1);
        item.setLessonType(resolveLessonTypeCode(lessonType, lessonTypes));
        item.setTopic(topic != null ? topic.trim() : "");
        item.setHomework(homework != null ? homework.trim() : "");
        item.setPlannedDate(plannedDate);
        item.setNotes(notes != null ? notes.trim() : "");

        planRepo.save(item);

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&saved=1";
    }

    @PostMapping("/item/delete")
    @Transactional
    public String deletePlanItem(
            @RequestParam Integer id,
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        CurriculumPlanItem item = planRepo.findById(id).orElse(null);
        if (item != null && isOwner(item.getEnrollment(), teacher)) {
            planRepo.delete(item);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (termId != null ? "&termId=" + termId : "");
    }

    @PostMapping("/clear")
    @Transactional
    public String clearCurriculum(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        if (term != null && term.getId() != null) {
            planRepo.deleteByEnrollmentIdAndAcademicTermId(enrollmentId, term.getId());
        } else {
            planRepo.deleteByEnrollmentId(enrollmentId);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&cleared=1";
    }

    @GetMapping("/template.csv")
    public ResponseEntity<byte[]> downloadCsvTemplate() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Номер уроку;Дата (РРРР-ММ-ДД або ДД.ММ.РРРР);Код виду роботи;Тема уроку;Домашнє завдання;Примітка;Годин\r\n");
        sb.append("1;01.09.2026;LESSON;Вступний інструктаж з БЖД. Повторення вивченого матеріалу;Повторити основні поняття;1 год;1\r\n");
        sb.append("2;04.09.2026;LESSON;Основні теоретичні відомості за темою розділу;Виконати вправи 1-3;;1\r\n");
        sb.append("3;08.09.2026;PRACTICAL;Практична робота №1. Закріплення навичок;Підготуватися до опитування;;1\r\n");
        sb.append("4;11.09.2026;THEMATIC;Тематичне оцінювання №1;Повторити розділ 1;Підсумкова;1\r\n");

        byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ktp_template.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content);
    }

    @GetMapping("/export.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportCurriculumCsv(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header(HttpHeaders.LOCATION, "/login")
                    .build();
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header(HttpHeaders.LOCATION, "/teacher/curriculum?error=access_denied")
                    .build();
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        List<CurriculumPlanItem> planItems = loadPlanItems(enrollmentId, term);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Номер уроку;Дата;Код виду роботи;Тема уроку;Домашнє завдання;Примітка;Годин\r\n");

        for (int i = 0; i < planItems.size(); i++) {
            CurriculumPlanItem item = planItems.get(i);
            int lessonOrder = item.getLessonOrder() != null ? item.getLessonOrder() : (i + 1);
            String dateStr = item.getPlannedDate() != null
                    ? item.getPlannedDate().format(EXPORT_DATE_FORMATTER)
                    : "";
            String lessonType = item.getLessonType() != null ? item.getLessonType() : "LESSON";
            String topic = item.getTopic() != null ? item.getTopic() : "";
            String homework = item.getHomework() != null ? item.getHomework() : "";
            String notes = item.getNotes() != null ? item.getNotes() : "";
            int hours = (item.getHours() != null && item.getHours() > 0) ? item.getHours() : 1;

            sb.append(escapeCsvField(String.valueOf(lessonOrder))).append(';')
                    .append(escapeCsvField(dateStr)).append(';')
                    .append(escapeCsvField(lessonType)).append(';')
                    .append(escapeCsvField(topic)).append(';')
                    .append(escapeCsvField(homework)).append(';')
                    .append(escapeCsvField(notes)).append(';')
                    .append(escapeCsvField(String.valueOf(hours)))
                    .append("\r\n");
        }

        byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
        String fileName = buildExportFileName(enrollment, term);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content);
    }

    @PostMapping("/import-csv")
    @Transactional
    public String importFromCsv(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "APPEND") String importMode,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        if (file == null || file.isEmpty()) {
            return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                    + (termId != null ? "&termId=" + termId : "")
                    + "&error=empty_file";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        List<EffectiveLessonTypeDto> lessonTypes = getEffectiveLessonTypes(enrollment, enrollment.getSchool());

        if ("REPLACE".equalsIgnoreCase(importMode)) {
            if (term != null && term.getId() != null) {
                planRepo.deleteByEnrollmentIdAndAcademicTermId(enrollmentId, term.getId());
            } else {
                planRepo.deleteByEnrollmentId(enrollmentId);
            }
        }

        List<CurriculumPlanItem> existing = loadPlanItems(enrollmentId, term);
        int currentOrder = existing.stream()
                .mapToInt(item -> item.getLessonOrder() != null ? item.getLessonOrder() : 0)
                .max()
                .orElse(0);

        int importedCount = 0;
        try {
            String rawContent = new String(file.getBytes(), StandardCharsets.UTF_8);
            if (rawContent.startsWith("\uFEFF")) {
                rawContent = rawContent.substring(1);
            }

            char delimiter = detectDelimiterOutsideQuotes(rawContent);
            List<List<String>> rows = parseCsvRecords(rawContent, delimiter);

            for (List<String> cols : rows) {
                if (cols.isEmpty()) {
                    continue;
                }

                String firstColLower = cols.get(0).trim().toLowerCase(Locale.ROOT);
                if (firstColLower.equals("номер уроку")
                        || firstColLower.equals("номер")
                        || firstColLower.equals("№")
                        || firstColLower.equals("тема")
                        || firstColLower.equals("тема уроку")) {
                    continue;
                }

                CurriculumPlanItem item = parseRowToPlanItem(cols, currentOrder + 1, lessonTypes);
                if (item == null || item.getTopic() == null || item.getTopic().isBlank()) {
                    continue;
                }

                item.setEnrollment(enrollment);
                item.setAcademicTerm(term);
                planRepo.save(item);

                currentOrder = Math.max(currentOrder + 1, item.getLessonOrder());
                importedCount++;
            }
        } catch (Exception ex) {
            return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                    + (term != null ? "&termId=" + term.getId() : "")
                    + "&error=parse_failed";
        }

        if (importedCount > 0) {
            String subjectName = enrollment.getSubject() != null ? enrollment.getSubject().getName() : "";
            String auditMsg = String.format("Вчитель %s імпортував %d тем у КТП для курсу «%s» (%s).",
                    teacher.getFullName(), importedCount, enrollment.getTargetDisplayName(), subjectName);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&imported=" + importedCount;
    }

    @PostMapping("/import-paste")
    @Transactional
    public String importFromPaste(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam String rawText,
            @RequestParam(defaultValue = "APPEND") String importMode,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        List<EffectiveLessonTypeDto> lessonTypes = getEffectiveLessonTypes(enrollment, enrollment.getSchool());

        if ("REPLACE".equalsIgnoreCase(importMode)) {
            if (term != null && term.getId() != null) {
                planRepo.deleteByEnrollmentIdAndAcademicTermId(enrollmentId, term.getId());
            } else {
                planRepo.deleteByEnrollmentId(enrollmentId);
            }
        }

        List<CurriculumPlanItem> existing = loadPlanItems(enrollmentId, term);
        int currentOrder = existing.stream()
                .mapToInt(item -> item.getLessonOrder() != null ? item.getLessonOrder() : 0)
                .max()
                .orElse(0);

        int importedCount = 0;
        if (rawText != null && !rawText.isBlank()) {
            String[] lines = rawText.split("\\r?\\n");
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }

                List<String> cols = trimmed.contains("\t")
                        ? splitLine(trimmed, "\t")
                        : (trimmed.contains(";") ? splitLine(trimmed, ";") : List.of(trimmed));

                CurriculumPlanItem item = parseRowToPlanItem(cols, currentOrder + 1, lessonTypes);
                if (item == null || item.getTopic() == null || item.getTopic().isBlank()) {
                    continue;
                }

                item.setEnrollment(enrollment);
                item.setAcademicTerm(term);
                planRepo.save(item);

                currentOrder = Math.max(currentOrder + 1, item.getLessonOrder());
                importedCount++;
            }
        }

        if (importedCount > 0) {
            String subjectName = enrollment.getSubject() != null ? enrollment.getSubject().getName() : "";
            String auditMsg = String.format("Вчитель %s додав %d тем у КТП для курсу «%s» (%s).",
                    teacher.getFullName(), importedCount, enrollment.getTargetDisplayName(), subjectName);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&imported=" + importedCount;
    }

    @PostMapping("/apply-to-gradebook")
    @Transactional
    public String applyCurriculumToGradebook(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(defaultValue = "EMPTY_ONLY") String fillMode,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);
        List<EffectiveLessonTypeDto> lessonTypes = getEffectiveLessonTypes(enrollment, enrollment.getSchool());
        List<CurriculumPlanItem> planItems = loadPlanItems(enrollmentId, term);
        if (planItems.isEmpty()) {
            return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                    + (term != null ? "&termId=" + term.getId() : "")
                    + "&error=empty_plan";
        }

        List<LessonSession> sessions = findTermSessions(enrollmentId, term);
        int generatedPlannedCount = 0;

        if (sessions.isEmpty()) {
            sessions = generatePlannedSessionsForTerm(enrollment, teacher, term, planItems, lessonTypes);
            generatedPlannedCount = sessions.size();
        }

        if (sessions.isEmpty()) {
            return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                    + (term != null ? "&termId=" + term.getId() : "")
                    + "&error=no_sessions";
        }

        boolean overwrite = "OVERWRITE".equalsIgnoreCase(fillMode);
        int updatedCount = 0;
        int limit = Math.min(planItems.size(), sessions.size());

        for (int i = 0; i < limit; i++) {
            CurriculumPlanItem plan = planItems.get(i);
            LessonSession ls = sessions.get(i);

            boolean topicEmpty = (ls.getTopic() == null || ls.getTopic().isBlank());
            if (overwrite || topicEmpty) {
                ls.setTopic(plan.getTopic());
                if (plan.getLessonType() != null && !plan.getLessonType().isBlank()) {
                    ls.setLessonType(resolveLessonTypeCode(plan.getLessonType(), lessonTypes));
                }
                if (plan.getHomework() != null && !plan.getHomework().isBlank()) {
                    if (overwrite || ls.getHomework() == null || ls.getHomework().isBlank()) {
                        ls.setHomework(plan.getHomework());
                    }
                }
                sessionRepo.save(ls);
                updatedCount++;
            }
        }

        if (updatedCount > 0 || generatedPlannedCount > 0) {
            String subjectName = enrollment.getSubject() != null ? enrollment.getSubject().getName() : "";
            String generatedNote = generatedPlannedCount > 0
                    ? String.format(" (створено %d запланованих колонок)", generatedPlannedCount)
                    : "";
            String auditMsg = String.format("Вчитель %s переніс %d тем із КТП у журнал для «%s» (%s)%s.",
                    teacher.getFullName(), updatedCount, enrollment.getTargetDisplayName(), subjectName, generatedNote);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&applied=" + updatedCount;
    }

    @PostMapping("/sync-from-gradebook")
    @Transactional
    public String syncCurriculumFromGradebook(
            @RequestParam Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            HttpSession session) {

        User teacher = (User) session.getAttribute("user");
        if (teacher == null || !"TEACHER".equals(teacher.getRole())) {
            return "redirect:/login";
        }

        Enrollment enrollment = enrollmentRepo.findById(enrollmentId).orElse(null);
        if (!isOwner(enrollment, teacher)) {
            return "redirect:/teacher/curriculum?error=access_denied";
        }

        AcademicTerm term = resolveSelectedTerm(enrollment.getSchool(), termId);

        List<LessonSession> sessions = findTermSessions(enrollmentId, term).stream()
                .filter(s -> s.getTopic() != null && !s.getTopic().isBlank())
                .collect(Collectors.toList());

        if (term != null && term.getId() != null) {
            planRepo.deleteByEnrollmentIdAndAcademicTermId(enrollmentId, term.getId());
        } else {
            planRepo.deleteByEnrollmentId(enrollmentId);
        }

        int order = 1;
        for (LessonSession ls : sessions) {
            CurriculumPlanItem item = new CurriculumPlanItem();
            item.setEnrollment(enrollment);
            item.setAcademicTerm(term);
            item.setLessonOrder(order++);
            item.setHours(1);
            item.setLessonType(ls.getLessonType() != null ? ls.getLessonType() : "LESSON");
            item.setTopic(ls.getTopic().trim());
            item.setHomework(ls.getHomework() != null ? ls.getHomework().trim() : "");
            item.setPlannedDate(ls.getLessonDate() != null ? ls.getLessonDate().toLocalDate() : null);
            planRepo.save(item);
        }

        if (!sessions.isEmpty()) {
            String subjectName = enrollment.getSubject() != null ? enrollment.getSubject().getName() : "";
            String auditMsg = String.format("Вчитель %s синхронізував КТП із журналу (%d тем) для «%s» (%s).",
                    teacher.getFullName(), sessions.size(), enrollment.getTargetDisplayName(), subjectName);
            rabbitTemplate.convertAndSend("admin-audit-queue", auditMsg);
        }

        return "redirect:/teacher/curriculum?enrollmentId=" + enrollmentId
                + (term != null ? "&termId=" + term.getId() : "")
                + "&synced=" + sessions.size();
    }

    private String escapeCsvField(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(';') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\t') >= 0) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private String buildExportFileName(Enrollment enrollment, AcademicTerm term) {
        List<String> parts = new ArrayList<>();
        parts.add("ktp");
        if (enrollment.getTargetDisplayName() != null && !enrollment.getTargetDisplayName().isBlank()) {
            parts.add(enrollment.getTargetDisplayName());
        }
        if (enrollment.getSubject() != null
                && enrollment.getSubject().getName() != null
                && !enrollment.getSubject().getName().isBlank()) {
            parts.add(enrollment.getSubject().getName());
        }
        if (term != null && term.getName() != null && !term.getName().isBlank()) {
            parts.add(term.getName());
        }
        parts.add(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE));

        String sanitized = sanitizeFileNamePart(String.join("_", parts));
        if (sanitized.isBlank()) {
            sanitized = "ktp_" + enrollment.getId();
        }
        if (sanitized.length() > 140) {
            sanitized = sanitized.substring(0, 140);
        }
        return sanitized + ".csv";
    }

    private String sanitizeFileNamePart(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim()
                .replaceAll("[\\\\/:*?\"<>|;\\p{Cntrl}]+", "_")
                .replaceAll("\\s+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[_.]+|[_.]+$", "");
    }

    private char detectDelimiterOutsideQuotes(String content) {
        if (content == null || content.isEmpty()) {
            return ';';
        }
        int n = content.length();
        boolean inQuotes = false;
        boolean hasTab = false;
        boolean hasSemi = false;
        boolean hasContent = false;

        for (int i = 0; i < n; i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && content.charAt(i + 1) == '"') {
                        i++;
                    } else {
                        inQuotes = false;
                    }
                }
            } else if (c == '"') {
                inQuotes = true;
                hasContent = true;
            } else if (c == '\t') {
                hasTab = true;
                hasContent = true;
            } else if (c == ';') {
                hasSemi = true;
                hasContent = true;
            } else if (c == '\r' || c == '\n') {
                if (hasContent) {
                    break;
                }
            } else if (!Character.isWhitespace(c)) {
                hasContent = true;
            }
        }

        if (hasTab) return '\t';
        if (hasSemi) return ';';
        return ',';
    }

    private List<List<String>> parseCsvRecords(String content, char delimiter) {
        List<List<String>> records = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean atFieldStart = true;
        int n = content.length();

        for (int i = 0; i < n; i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else {
                if (atFieldStart && c == '"') {
                    inQuotes = true;
                    atFieldStart = false;
                } else if (c == delimiter) {
                    currentRow.add(field.toString().trim());
                    field.setLength(0);
                    atFieldStart = true;
                } else if (c == '\r' || c == '\n') {
                    if (c == '\r' && i + 1 < n && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString().trim());
                    field.setLength(0);
                    atFieldStart = true;
                    if (currentRow.stream().anyMatch(col -> !col.isEmpty())) {
                        records.add(currentRow);
                    }
                    currentRow = new ArrayList<>();
                } else if (!atFieldStart || (c != ' ' && c != '\t')) {
                    field.append(c);
                    atFieldStart = false;
                }
            }
        }

        if (field.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(field.toString().trim());
            if (currentRow.stream().anyMatch(col -> !col.isEmpty())) {
                records.add(currentRow);
            }
        }

        return records;
    }

    private List<String> splitLine(String line, String delimiter) {
        String[] parts = line.split(java.util.regex.Pattern.quote(delimiter), -1);
        List<String> result = new ArrayList<>(parts.length);
        for (String p : parts) {
            String cleaned = p.trim();
            if (cleaned.startsWith("\"") && cleaned.endsWith("\"") && cleaned.length() >= 2) {
                cleaned = cleaned.substring(1, cleaned.length() - 1).replace("\"\"", "\"");
            }
            result.add(cleaned);
        }
        return result;
    }

    private String matchLessonTypeByKeywords(String rawType, List<EffectiveLessonTypeDto> lessonTypes) {
        if (rawType == null || rawType.isBlank()) {
            return null;
        }
        String trimmed = rawType.trim();
        for (EffectiveLessonTypeDto lt : lessonTypes) {
            if (lt.getCode() != null && lt.getCode().equalsIgnoreCase(trimmed)) {
                return lt.getCode();
            }
            if (lt.getName() != null && lt.getName().equalsIgnoreCase(trimmed)) {
                return lt.getCode();
            }
        }

        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (EffectiveLessonTypeDto lt : lessonTypes) {
            String codeLower = lt.getCode() != null ? lt.getCode().toLowerCase(Locale.ROOT) : "";
            String nameLower = lt.getName() != null ? lt.getName().toLowerCase(Locale.ROOT) : "";

            if (lower.contains("практич") && (codeLower.contains("pract") || nameLower.contains("практич"))) {
                return lt.getCode();
            }
            if (lower.contains("контрольн") && (codeLower.contains("control") || nameLower.contains("контрольн"))) {
                return lt.getCode();
            }
            if (lower.contains("тематич") && (codeLower.contains("themat") || nameLower.contains("тематич"))) {
                return lt.getCode();
            }
            if (lower.contains("семестр") && (codeLower.contains("semest") || nameLower.contains("семестр"))) {
                return lt.getCode();
            }
            if (lower.contains("річн") && (codeLower.contains("annual") || nameLower.contains("річн"))) {
                return lt.getCode();
            }
            if (lower.contains("скориг") && (codeLower.contains("adjust") || nameLower.contains("скориг"))) {
                return lt.getCode();
            }
        }
        return null;
    }

    private String resolveLessonTypeCode(String rawType, List<EffectiveLessonTypeDto> lessonTypes) {
        String matched = matchLessonTypeByKeywords(rawType, lessonTypes);
        if (matched != null) {
            return matched;
        }
        return lessonTypes.stream()
                .filter(lt -> lt.isEnabled() && !lt.isSummary() && lt.getCode() != null)
                .map(EffectiveLessonTypeDto::getCode)
                .findFirst()
                .orElse("LESSON");
    }

    private boolean isKnownLessonType(String rawType, List<EffectiveLessonTypeDto> lessonTypes) {
        return matchLessonTypeByKeywords(rawType, lessonTypes) != null;
    }

    private CurriculumPlanItem parseRowToPlanItem(List<String> cols, int defaultOrder, List<EffectiveLessonTypeDto> lessonTypes) {
        CurriculumPlanItem item = new CurriculumPlanItem();
        item.setLessonOrder(defaultOrder);
        item.setHours(1);
        item.setLessonType(resolveLessonTypeCode(null, lessonTypes));

        if (cols.size() == 1) {
            String text = cols.get(0).replaceFirst("^\\d+[.)\\s-]+", "").trim();
            if (text.isEmpty()) return null;
            item.setTopic(text);
            return item;
        }

        if (cols.size() == 2) {
            Integer parsedOrder = tryParseInt(cols.get(0));
            if (parsedOrder != null) {
                item.setLessonOrder(parsedOrder);
                item.setTopic(cols.get(1));
            } else {
                item.setTopic(cols.get(0));
                item.setHomework(cols.get(1));
            }
            return item;
        }

        if (cols.size() == 3) {
            Integer parsedOrder = tryParseInt(cols.get(0));
            if (parsedOrder != null) {
                item.setLessonOrder(parsedOrder);
                item.setTopic(cols.get(1));
                item.setHomework(cols.get(2));
            } else {
                item.setTopic(cols.get(0));
                item.setHomework(cols.get(1));
                item.setNotes(cols.get(2));
            }
            return item;
        }

        Integer parsedOrder = tryParseInt(cols.get(0));
        if (parsedOrder != null) {
            item.setLessonOrder(parsedOrder);
        }

        LocalDate date = tryParseDate(cols.get(1));
        boolean isTemplateLayout = cols.size() >= 5
                || date != null
                || cols.get(1).isBlank()
                || isKnownLessonType(cols.get(2), lessonTypes);

        if (isTemplateLayout) {
            item.setPlannedDate(date);
            item.setLessonType(resolveLessonTypeCode(cols.get(2), lessonTypes));
            item.setTopic(cols.get(3));
            if (cols.size() >= 5) item.setHomework(cols.get(4));
            if (cols.size() >= 6) item.setNotes(cols.get(5));
            if (cols.size() >= 7) {
                Integer parsedHours = tryParseInt(cols.get(6));
                if (parsedHours != null && parsedHours > 0) {
                    item.setHours(parsedHours);
                }
            }
        } else {
            item.setTopic(cols.get(1));
            if (cols.size() >= 3) item.setHomework(cols.get(2));
            if (cols.size() >= 4) item.setNotes(cols.get(3));
        }

        return item;
    }

    private Integer tryParseInt(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return Integer.parseInt(val.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private LocalDate tryParseDate(String val) {
        if (val == null || val.isBlank()) return null;
        String s = val.trim();
        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ofPattern("dd.MM.yyyy"),
                DateTimeFormatter.ofPattern("d.M.yyyy")
        );
        for (DateTimeFormatter fmt : formatters) {
            try {
                return LocalDate.parse(s, fmt);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }
}