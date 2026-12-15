package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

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

import com.musicschool.diary.dto.CuratorGradebookViewDto;
import com.musicschool.diary.dto.CuratorWeeklyScheduleView;
import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.StudentReportCard;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.StudentReportCardRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.service.CuratorGradebookService;
import com.musicschool.diary.service.CuratorScheduleService;
import com.musicschool.diary.service.ReportCardService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher/curator")
public class TeacherCuratorController {

    private final StudyGroupRepository groupRepo;
    private final AcademicYearRepository academicYearRepo;
    private final StudentReportCardRepository reportCardRepo;
    private final LessonRecordRepository recordRepo;
    private final ReportCardService reportCardService;
    private final CuratorScheduleService curatorScheduleService;
    private final CuratorGradebookService curatorGradebookService;
    private final RabbitTemplate rabbitTemplate;

    public TeacherCuratorController(
            StudyGroupRepository groupRepo,
            AcademicYearRepository academicYearRepo,
            StudentReportCardRepository reportCardRepo,
            LessonRecordRepository recordRepo,
            ReportCardService reportCardService,
            CuratorScheduleService curatorScheduleService,
            CuratorGradebookService curatorGradebookService,
            RabbitTemplate rabbitTemplate) {
        this.groupRepo = groupRepo;
        this.academicYearRepo = academicYearRepo;
        this.reportCardRepo = reportCardRepo;
        this.recordRepo = recordRepo;
        this.reportCardService = reportCardService;
        this.curatorScheduleService = curatorScheduleService;
        this.curatorGradebookService = curatorGradebookService;
        this.rabbitTemplate = rabbitTemplate;
    }

    private StudyGroup resolveCuratedGroup(User teacher, Integer groupId) {
        List<StudyGroup> curated = curatorScheduleService.getCuratedGroups(teacher.getId());
        if (curated.isEmpty()) {
            return null;
        }
        if (groupId != null) {
            StudyGroup authorized = curatorScheduleService.resolveAuthorizedGroup(teacher.getId(), groupId);
            if (authorized != null) {
                return authorized;
            }
        }
        StudyGroup first = curated.get(0);
        return groupRepo.findByIdWithStudents(first.getId()).orElse(first);
    }

    private String resolveDefaultPeriod(String periodType) {
        if (periodType != null && !periodType.isBlank()) {
            return reportCardService.normalizePeriodType(periodType);
        }
        int month = LocalDate.now().getMonthValue();
        if (month == 6 || month == 7 || month == 8) {
            return "ANNUAL";
        }
        if (month >= 1 && month <= 5) {
            return "TERM_2";
        }
        return "TERM_1";
    }

    private String normalizeTab(String tab) {
        if (tab == null || tab.isBlank()) {
            return "summary";
        }
        return switch (tab.trim().toLowerCase(Locale.ROOT)) {
            case "cards" -> "cards";
            case "attendance" -> "attendance";
            case "schedule" -> "schedule";
            default -> "summary";
        };
    }

    @GetMapping
    @Transactional(readOnly = true)
    public String viewCuratorDashboard(
            @RequestParam(required = false) Integer groupId,
            @RequestParam(required = false) String periodType,
            @RequestParam(defaultValue = "summary") String tab,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attTo,
            @RequestParam(required = false) Integer attStudentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session,
            Model model) {

        return renderCuratorWorkspace(
                groupId,
                periodType,
                tab,
                termId,
                attFrom,
                attTo,
                attStudentId,
                date,
                session,
                model
        );
    }

    @GetMapping("/schedule")
    @Transactional(readOnly = true)
    public String viewCuratorSchedule(
            @RequestParam(required = false) Integer groupId,
            @RequestParam(required = false) String periodType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session,
            Model model) {

        return renderCuratorWorkspace(
                groupId,
                periodType,
                "schedule",
                null,
                null,
                null,
                null,
                date,
                session,
                model
        );
    }

    @GetMapping("/gradebooks")
    @Transactional(readOnly = true)
    public String viewCuratorGradebooks(
            @RequestParam(required = false) Integer groupId,
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false) String periodType,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        List<StudyGroup> curatedGroups = curatorScheduleService.getCuratedGroups(user.getId());
        if (curatedGroups.isEmpty()) {
            return "redirect:/teacher/dashboard?error=no_curated_group";
        }

        StudyGroup selectedGroup = resolveCuratedGroup(user, groupId);
        School school = selectedGroup.getSchool() != null ? selectedGroup.getSchool() : user.getSchool();

        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        Integer effectiveTermId = termId;
        if (effectiveTermId == null && periodType != null && activeYear != null && activeYear.getTerms() != null) {
            String normalizedReq = reportCardService.normalizePeriodType(periodType);
            Integer targetTermNumber = "TERM_1".equals(normalizedReq) ? 1 : ("TERM_2".equals(normalizedReq) ? 2 : null);
            if (targetTermNumber != null) {
                effectiveTermId = activeYear.getTerms().stream()
                        .filter(t -> Objects.equals(t.getTermNumber(), targetTermNumber))
                        .map(AcademicTerm::getId)
                        .findFirst()
                        .orElse(null);
            }
        }

        CuratorGradebookViewDto gradebookView =
                curatorGradebookService.buildClassGradebookView(user, selectedGroup, enrollmentId, effectiveTermId);

        String activePeriod = resolveDefaultPeriod(periodType);
        if (gradebookView.getSelectedTermId() != null && gradebookView.getTerms() != null) {
            Integer selectedTermNum = gradebookView.getTerms().stream()
                    .filter(t -> Objects.equals(t.getId(), gradebookView.getSelectedTermId()))
                    .map(AcademicTerm::getTermNumber)
                    .findFirst()
                    .orElse(null);
            if (Objects.equals(selectedTermNum, 1)) {
                activePeriod = "TERM_1";
            } else if (Objects.equals(selectedTermNum, 2)) {
                activePeriod = "TERM_2";
            }
        }

        ReportCardService.ClassSummaryOverview overview = (activeYear != null)
                ? reportCardService.buildClassSummaryOverview(selectedGroup, activeYear, activePeriod)
                : new ReportCardService.ClassSummaryOverview(List.of(), List.of(), 0, 0);

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("school", school);
        model.addAttribute("curatedGroups", curatedGroups);
        model.addAttribute("selectedGroup", selectedGroup);
        model.addAttribute("activeYear", activeYear);
        model.addAttribute("periodType", activePeriod);
        model.addAttribute("overview", overview);
        model.addAttribute("activeTab", "gradebooks");
        model.addAttribute("gradebookView", gradebookView);

        return "teacher-curator-gradebook";
    }

    private String renderCuratorWorkspace(
            Integer groupId,
            String periodType,
            String tab,
            Integer termId,
            LocalDate attFrom,
            LocalDate attTo,
            Integer attStudentId,
            LocalDate scheduleDate,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        List<StudyGroup> curatedGroups = curatorScheduleService.getCuratedGroups(user.getId());
        if (curatedGroups.isEmpty()) {
            return "redirect:/teacher/dashboard?error=no_curated_group";
        }

        StudyGroup selectedGroup = resolveCuratedGroup(user, groupId);
        School school = selectedGroup.getSchool() != null ? selectedGroup.getSchool() : user.getSchool();
        String activePeriod = resolveDefaultPeriod(periodType);
        String activeTab = normalizeTab(tab);

        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        ReportCardService.ClassSummaryOverview overview = (activeYear != null)
                ? reportCardService.buildClassSummaryOverview(selectedGroup, activeYear, activePeriod)
                : new ReportCardService.ClassSummaryOverview(List.of(), List.of(), 0, 0);

        List<AcademicTerm> terms = (activeYear != null && activeYear.getTerms() != null)
                ? activeYear.getTerms().stream()
                    .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList()
                : List.of();

        AcademicTerm selectedTerm = null;
        if (!terms.isEmpty()) {
            if (termId != null) {
                selectedTerm = terms.stream()
                        .filter(t -> Objects.equals(t.getId(), termId))
                        .findFirst()
                        .orElse(null);
            } else {
                LocalDate today = LocalDate.now();
                selectedTerm = terms.stream()
                        .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                                && !today.isBefore(t.getStartDate()) && !today.isAfter(t.getEndDate()))
                        .findFirst()
                        .orElse(terms.get(0));
            }
        }

        LocalDate effectiveFrom = attFrom != null ? attFrom : (selectedTerm != null ? selectedTerm.getStartDate() : null);
        LocalDate effectiveTo = attTo != null ? attTo : (selectedTerm != null ? selectedTerm.getEndDate() : null);

        List<User> classStudents = new ArrayList<>();
        classStudents.addAll(selectedGroup.getOnsiteStudents());
        classStudents.addAll(selectedGroup.getIndividualStudents());
        classStudents.sort(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        List<LessonRecord> absenceRecords = new ArrayList<>();
        int countIllness = 0;
        int countValid = 0;
        int countUnexcused = 0;

        if ("attendance".equals(activeTab)) {
            LocalDateTime fromDt = effectiveFrom != null ? effectiveFrom.atStartOfDay() : null;
            LocalDateTime toDt = effectiveTo != null ? effectiveTo.atTime(23, 59, 59) : null;

            for (User st : classStudents) {
                if (attStudentId != null && !Objects.equals(st.getId(), attStudentId)) {
                    continue;
                }
                List<LessonRecord> studentRecs = recordRepo.findStudentRecordsWithFilters(
                        st.getId(),
                        null,
                        null,
                        fromDt,
                        toDt,
                        Sort.by(Sort.Direction.DESC, "session.lessonDate"));

                for (LessonRecord r : studentRecs) {
                    if (Boolean.FALSE.equals(r.getIsPresent())) {
                        absenceRecords.add(r);
                        String code = r.getTeacherComment() != null
                                ? r.getTeacherComment().trim().toUpperCase(Locale.ROOT)
                                : "Н";
                        if ("ХВ".equals(code)) {
                            countIllness++;
                        } else if ("ПП".equals(code)) {
                            countValid++;
                        } else {
                            countUnexcused++;
                        }
                    }
                }
            }
            absenceRecords.sort(Comparator.comparing(
                    (LessonRecord r) -> r.getSession() != null ? r.getSession().getLessonDate() : null,
                    Comparator.nullsLast(Comparator.reverseOrder())));
        }

        CuratorWeeklyScheduleView classSchedule = null;
        if ("schedule".equals(activeTab)) {
            classSchedule = curatorScheduleService.buildWeeklySchedule(selectedGroup, scheduleDate);
        }

        Map<String, Integer> scheduleCounts = (classSchedule != null)
                ? Map.of(
                        "total", classSchedule.getTotalCount(),
                        "wholeClass", classSchedule.getWholeClassCount(),
                        "subgroup", classSchedule.getSubgroupCount(),
                        "individual", classSchedule.getIndividualCount(),
                        "substituted", classSchedule.getSubstitutedCount())
                : Map.of(
                        "total", 0,
                        "wholeClass", 0,
                        "subgroup", 0,
                        "individual", 0,
                        "substituted", 0);

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("school", school);
        model.addAttribute("curatedGroups", curatedGroups);
        model.addAttribute("selectedGroup", selectedGroup);
        model.addAttribute("activeYear", activeYear);
        model.addAttribute("terms", terms);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("periodType", activePeriod);
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("overview", overview);

        model.addAttribute("classStudents", classStudents);
        model.addAttribute("attStudentId", attStudentId);
        model.addAttribute("attFrom", effectiveFrom);
        model.addAttribute("attTo", effectiveTo);
        model.addAttribute("absenceRecords", absenceRecords);
        model.addAttribute("countIllness", countIllness);
        model.addAttribute("countValid", countValid);
        model.addAttribute("countUnexcused", countUnexcused);

        model.addAttribute("classSchedule", classSchedule);
        model.addAttribute("scheduleDate", classSchedule != null ? classSchedule.getReferenceDate() : (scheduleDate != null ? scheduleDate : LocalDate.now()));
        model.addAttribute("scheduleGrid", classSchedule != null ? classSchedule.getScheduleGrid() : Map.of());
        model.addAttribute("shiftSlots", classSchedule != null ? new ArrayList<>(classSchedule.getBellsByLesson().values()) : List.of());
        model.addAttribute("subgroups", classSchedule != null ? classSchedule.getSubgroups() : List.of());
        model.addAttribute("individualStudents", classSchedule != null ? classSchedule.getIndividualStudents() : selectedGroup.getIndividualStudents());
        model.addAttribute("scheduleCounts", scheduleCounts);

        return "teacher-curator";
    }

    @PostMapping("/sync")
    @Transactional
    public String syncFromGradebooks(
            @RequestParam Integer groupId,
            @RequestParam String periodType,
            @RequestParam(defaultValue = "cards") String tab,
            @RequestParam(required = false) Integer enrollmentId,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        if (group == null) {
            return "redirect:/teacher/dashboard?error=no_curated_group";
        }

        School school = group.getSchool() != null ? group.getSchool() : user.getSchool();
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        if (activeYear == null) {
            return "redirect:/teacher/curator?groupId=" + group.getId() + "&periodType=" + periodType + "&error=no_academic_year";
        }

        String normalizedPeriod = reportCardService.normalizePeriodType(periodType);
        List<StudentReportCard> synced = reportCardService.syncReportCardsForGroup(group, activeYear, normalizedPeriod);

        sendAudit("Синхронізація табелів класу " + group.getName() + " (" + normalizedPeriod + ") куратором " + user.getFullName() + ". Оновлено: " + synced.size());

        if ("gradebooks".equals(tab)) {
            String enrollmentQuery = (enrollmentId != null) ? "&enrollmentId=" + enrollmentId : "";
            return "redirect:/teacher/curator/gradebooks?groupId=" + group.getId()
                    + "&periodType=" + normalizedPeriod
                    + enrollmentQuery
                    + "&msg=synced&count=" + synced.size();
        }

        return "redirect:/teacher/curator?groupId=" + group.getId()
                + "&periodType=" + normalizedPeriod
                + "&tab=" + tab
                + "&msg=synced&count=" + synced.size();
    }

    @PostMapping("/card/save")
    @Transactional
    public String saveStudentReportCard(
            @RequestParam Integer reportCardId,
            @RequestParam Integer groupId,
            @RequestParam String periodType,
            @RequestParam(defaultValue = "0") Integer missedTotal,
            @RequestParam(defaultValue = "0") Integer missedIllness,
            @RequestParam(required = false) String councilDecision,
            @RequestParam(required = false) String protocolNumber,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate protocolDate,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        StudentReportCard card = reportCardRepo.findById(reportCardId).orElse(null);
        if (group == null || card == null || !Objects.equals(card.getStudyGroup().getId(), group.getId())) {
            return "redirect:/teacher/curator?error=access_denied";
        }

        int safeTotal = Math.max(0, missedTotal != null ? missedTotal : 0);
        int safeIllness = Math.max(0, Math.min(safeTotal, missedIllness != null ? missedIllness : 0));

        card.setMissedTotal(safeTotal);
        card.setMissedIllness(safeIllness);
        card.setCouncilDecision(councilDecision != null && !councilDecision.isBlank() ? councilDecision.trim() : null);
        card.setProtocolNumber(protocolNumber != null && !protocolNumber.isBlank() ? protocolNumber.trim() : null);
        card.setProtocolDate(protocolDate);
        reportCardRepo.save(card);

        return "redirect:/teacher/curator?groupId=" + group.getId()
                + "&periodType=" + reportCardService.normalizePeriodType(periodType)
                + "&tab=cards&msg=card_saved";
    }

    @PostMapping("/bulk-decision")
    @Transactional
    public String applyBulkDecision(
            @RequestParam Integer groupId,
            @RequestParam String periodType,
            @RequestParam(required = false) List<Integer> reportCardIds,
            @RequestParam String councilDecision,
            @RequestParam(required = false) String protocolNumber,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate protocolDate,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        if (group == null) {
            return "redirect:/teacher/curator?error=access_denied";
        }
        if (reportCardIds == null || reportCardIds.isEmpty()) {
            return "redirect:/teacher/curator?groupId=" + group.getId() + "&periodType=" + periodType + "&tab=cards&error=none_selected";
        }

        int updated = 0;
        for (Integer id : reportCardIds) {
            StudentReportCard card = reportCardRepo.findById(id).orElse(null);
            if (card != null && Objects.equals(card.getStudyGroup().getId(), group.getId())) {
                card.setCouncilDecision(councilDecision != null && !councilDecision.isBlank() ? councilDecision.trim() : null);
                card.setProtocolNumber(protocolNumber != null && !protocolNumber.isBlank() ? protocolNumber.trim() : null);
                card.setProtocolDate(protocolDate);
                reportCardRepo.save(card);
                updated++;
            }
        }

        sendAudit("Масове рішення педради для класу " + group.getName() + " (оновлено табелів: " + updated + ")");

        return "redirect:/teacher/curator?groupId=" + group.getId()
                + "&periodType=" + reportCardService.normalizePeriodType(periodType)
                + "&tab=cards&msg=bulk_saved&count=" + updated;
    }

    @PostMapping("/publish")
    @Transactional
    public String publishReportCards(
            @RequestParam Integer groupId,
            @RequestParam String periodType,
            @RequestParam(required = false) List<Integer> reportCardIds,
            @RequestParam(defaultValue = "false") boolean publishAll,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        if (group == null) {
            return "redirect:/teacher/curator?error=access_denied";
        }

        School school = group.getSchool() != null ? group.getSchool() : user.getSchool();
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;
        if (activeYear == null) {
            return "redirect:/teacher/curator?groupId=" + group.getId() + "&periodType=" + periodType + "&error=no_academic_year";
        }

        String normalizedPeriod = reportCardService.normalizePeriodType(periodType);
        final List<StudentReportCard> targets = new ArrayList<>();

        if (publishAll) {
            List<StudentReportCard> existing = reportCardRepo.findByGroupYearAndPeriodWithDetails(
                    group.getId(), activeYear.getId(), normalizedPeriod);
            if (existing.isEmpty()) {
                existing = reportCardService.syncReportCardsForGroup(group, activeYear, normalizedPeriod);
            }
            targets.addAll(existing);
        } else if (reportCardIds != null && !reportCardIds.isEmpty()) {
            for (Integer id : reportCardIds) {
                reportCardRepo.findByIdWithFullDetails(id).ifPresent(rc -> {
                    if (Objects.equals(rc.getStudyGroup().getId(), group.getId())) {
                        targets.add(rc);
                    }
                });
            }
        } else {
            return "redirect:/teacher/curator?groupId=" + group.getId() + "&periodType=" + normalizedPeriod + "&tab=cards&error=none_selected";
        }

        LocalDateTime now = LocalDateTime.now();
        int publishedCount = 0;

        for (StudentReportCard card : targets) {
            card.setStatus("PUBLISHED");
            card.setPublishedAt(now);
            reportCardRepo.save(card);
            publishedCount++;

            try {
                String msg = "Опубліковано офіційний табель (" + card.getPeriodDisplayName() + ") для учня: "
                        + card.getStudent().getFullName() + " (" + group.getName() + ")";
                rabbitTemplate.convertAndSend("student-notifications-queue", msg);
            } catch (Exception ignored) {
            }
        }

        sendAudit("Опубліковано табелі класу " + group.getName() + " (" + normalizedPeriod + "): " + publishedCount + " шт.");

        return "redirect:/teacher/curator?groupId=" + group.getId()
                + "&periodType=" + normalizedPeriod
                + "&tab=cards&msg=published&count=" + publishedCount;
    }

    @PostMapping("/unpublish")
    @Transactional
    public String unpublishReportCard(
            @RequestParam Integer reportCardId,
            @RequestParam Integer groupId,
            @RequestParam String periodType,
            HttpSession session) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        StudentReportCard card = reportCardRepo.findById(reportCardId).orElse(null);
        if (group == null || card == null || !Objects.equals(card.getStudyGroup().getId(), group.getId())) {
            return "redirect:/teacher/curator?error=access_denied";
        }

        card.setStatus("DRAFT");
        reportCardRepo.save(card);

        return "redirect:/teacher/curator?groupId=" + group.getId()
                + "&periodType=" + reportCardService.normalizePeriodType(periodType)
                + "&tab=cards&msg=unpublished";
    }

    @GetMapping("/print")
    @Transactional(readOnly = true)
    public String printReportCards(
            @RequestParam Integer groupId,
            @RequestParam(required = false) String periodType,
            @RequestParam(required = false) Integer studentId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudyGroup group = resolveCuratedGroup(user, groupId);
        if (group == null) {
            return "redirect:/teacher/dashboard?error=no_curated_group";
        }

        School school = group.getSchool() != null ? group.getSchool() : user.getSchool();
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;
        if (activeYear == null) {
            return "redirect:/teacher/curator?groupId=" + group.getId() + "&error=no_academic_year";
        }

        String normalizedPeriod = resolveDefaultPeriod(periodType);
        List<StudentReportCard> existing = reportCardRepo.findByGroupYearAndPeriodWithDetails(
                group.getId(), activeYear.getId(), normalizedPeriod);
        if (existing.isEmpty()) {
            existing = reportCardService.syncReportCardsForGroup(group, activeYear, normalizedPeriod);
        }

        List<StudentReportCard> cardsToPrint;
        if (studentId != null) {
            cardsToPrint = existing.stream()
                    .filter(rc -> rc.getStudent() != null && Objects.equals(rc.getStudent().getId(), studentId))
                    .toList();
        } else {
            cardsToPrint = existing;
        }

        model.addAttribute("school", school);
        model.addAttribute("studyGroup", group);
        model.addAttribute("academicYear", activeYear);
        model.addAttribute("periodType", normalizedPeriod);
        model.addAttribute("curatorName", user.getFullName());
        model.addAttribute("reportCards", cardsToPrint);
        model.addAttribute("backUrl", "/teacher/curator?groupId=" + group.getId() + "&periodType=" + normalizedPeriod + "&tab=cards");

        return "report-card-print";
    }

    private void sendAudit(String message) {
        try {
            rabbitTemplate.convertAndSend("admin-audit-queue", message);
        } catch (Exception ignored) {
        }
    }
}