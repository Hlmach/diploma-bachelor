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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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

import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.AcademicCalendarService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/teacher")
public class TeacherController {

    private static final Set<String> ABSENCE_CODES = Set.of("Н", "ХВ", "ПП");
    private static final Set<String> NUS_LEVELS = Set.of("В", "Д", "С", "П");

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
    private final SchoolLessonTypeRepository lessonTypeRepo;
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
                             SchoolLessonTypeRepository lessonTypeRepo,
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
        this.lessonTypeRepo = lessonTypeRepo;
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

    private List<StudyGroup> getCuratedGroupsSorted(Integer teacherId) {
        if (teacherId == null) {
            return Collections.emptyList();
        }
        List<StudyGroup> groups = new ArrayList<>(groupRepo.findByCuratorIdAndIsActiveTrue(teacherId));
        groups.sort(Comparator.comparing(StudyGroup::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return groups;
    }

    // =========================================================================
    // КАБІНЕТ КЛАСНОГО КЕРІВНИКА (СКЛАД, РОЗКЛАД, ЖУРНАЛИ, ВІДВІДУВАНІСТЬ)
    // =========================================================================

    @GetMapping("/curator")
    public String curatorDashboard(
            @RequestParam(required = false) Integer groupId,
            @RequestParam(defaultValue = "roster") String tab,
            @RequestParam(required = false) Integer termId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate attTo,
            @RequestParam(required = false) Integer attStudentId,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"TEACHER".equals(user.getRole())) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now();
        List<Enrollment> ownEnrollments = new ArrayList<>(enrollmentRepo.findByTeacherId(user.getId()));
        ownEnrollments.sort(ENROLLMENT_JOURNAL_COMPARATOR);

        List<TeacherSubstitution> todaySubstitutions =
                substitutionRepo.findActiveForSubstituteTeacher(user.getId(), today);

        List<StudyGroup> curatedGroups = getCuratedGroupsSorted(user.getId());

        model.addAttribute("teacherName", user.getFullName());
        model.addAttribute("currentTeacherId", user.getId());
        model.addAttribute("curatedGroups", curatedGroups);
        model.addAttribute("activeSubstitutions", todaySubstitutions);
        model.addAttribute("activeTab", tab);

        if (curatedGroups.isEmpty()) {
            model.addAttribute("school", resolveTeacherSchool(user, ownEnrollments, Collections.emptyList(), null));
            model.addAttribute("selectedGroup", null);
            return "teacher-curator";
        }

        StudyGroup selectedGroup = null;
        if (groupId != null) {
            selectedGroup = curatedGroups.stream()
                    .filter(g -> Objects.equals(g.getId(), groupId))
                    .findFirst()
                    .orElse(null);
            if (selectedGroup == null) {
                return "redirect:/teacher/curator?error=access_denied";
            }
        } else {
            selectedGroup = curatedGroups.get(0);
        }

        StudyGroup loadedGroup = groupRepo.findByIdWithStudents(selectedGroup.getId())
                .orElse(selectedGroup);

        School school = resolveTeacherSchool(user, ownEnrollments, Collections.emptyList(), null);
        model.addAttribute("school", school);
        model.addAttribute("selectedGroup", loadedGroup);
        model.addAttribute("selectedGroupId", loadedGroup.getId());

        // Підгрупи закріпленого класу
        List<StudyGroup> rawSubgroups = groupRepo.findAll().stream()
                .filter(g -> Boolean.TRUE.equals(g.getIsActive()))
                .filter(g -> g.getParentGroup() != null && Objects.equals(g.getParentGroup().getId(), loadedGroup.getId()))
                .sorted(Comparator.comparing(StudyGroup::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .collect(Collectors.toList());

        List<StudyGroup> loadedSubgroups = new ArrayList<>();
        Map<Integer, List<String>> studentSubgroupNamesMap = new HashMap<>();
        for (StudyGroup sg : rawSubgroups) {
            StudyGroup loadedSg = groupRepo.findByIdWithStudents(sg.getId()).orElse(sg);
            loadedSubgroups.add(loadedSg);
            for (User st : loadedSg.getOnsiteStudents()) {
                if (st.getId() != null) {
                    studentSubgroupNamesMap
                            .computeIfAbsent(st.getId(), k -> new ArrayList<>())
                            .add(loadedSg.getName());
                }
            }
        }
        model.addAttribute("classSubgroups", loadedSubgroups);

        // Учні класу: очні та індивідуальні
        List<User> onsiteStudents = new ArrayList<>(loadedGroup.getOnsiteStudents());
        onsiteStudents.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));

        List<User> individualStudents = new ArrayList<>(loadedGroup.getIndividualStudents());
        individualStudents.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));

        Set<Integer> onsiteIds = onsiteStudents.stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Integer> individualIds = individualStudents.stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<User> allClassStudents = new ArrayList<>();
        allClassStudents.addAll(onsiteStudents);
        for (User ind : individualStudents) {
            if (ind.getId() != null && !onsiteIds.contains(ind.getId())) {
                allClassStudents.add(ind);
            }
        }
        allClassStudents.sort(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER));

        model.addAttribute("onsiteStudents", onsiteStudents);
        model.addAttribute("individualStudents", individualStudents);
        model.addAttribute("allClassStudents", allClassStudents);
        model.addAttribute("totalStudentsCount", allClassStudents.size());
        model.addAttribute("onsiteCount", onsiteStudents.size());
        model.addAttribute("individualCount", individualStudents.size());

        // Навчальний рік і семестри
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
                        .orElse(terms.get(0));
            } else {
                selectedTerm = terms.stream()
                        .filter(t -> t.getStartDate() != null && t.getEndDate() != null
                                && !today.isBefore(t.getStartDate()) && !today.isAfter(t.getEndDate()))
                        .findFirst()
                        .orElse(terms.get(0));
            }
        }
        model.addAttribute("terms", terms);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("selectedTermId", selectedTerm != null ? selectedTerm.getId() : null);

        List<SchoolLessonType> schoolLessonTypes = getSchoolLessonTypes(school);
        Map<String, SchoolLessonType> lessonTypeByCode = new LinkedHashMap<>();
        for (SchoolLessonType lt : schoolLessonTypes) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }
        model.addAttribute("lessonTypeByCode", lessonTypeByCode);

        // Усі курси (enrollments) класу, його підгруп та індивідуальних учнів класу
        Set<Integer> classAndSubgroupIds = new LinkedHashSet<>();
        classAndSubgroupIds.add(loadedGroup.getId());
        for (StudyGroup sg : loadedSubgroups) {
            if (sg.getId() != null) {
                classAndSubgroupIds.add(sg.getId());
            }
        }

        List<Enrollment> allSchoolEnrollments = enrollmentRepo.findAll().stream()
                .filter(en -> school == null || (en.getSchool() != null && Objects.equals(en.getSchool().getId(), school.getId())))
                .collect(Collectors.toList());

        List<Enrollment> classEnrollments = allSchoolEnrollments.stream()
                .filter(en -> en.isGroupEnrollment()
                        && en.getStudyGroup() != null
                        && classAndSubgroupIds.contains(en.getStudyGroup().getId()))
                .sorted(ENROLLMENT_JOURNAL_COMPARATOR)
                .collect(Collectors.toList());

        List<Enrollment> individualEnrollments = allSchoolEnrollments.stream()
                .filter(en -> !en.isGroupEnrollment()
                        && en.getStudent() != null
                        && individualIds.contains(en.getStudent().getId()))
                .sorted(ENROLLMENT_JOURNAL_COMPARATOR)
                .collect(Collectors.toList());

        List<Enrollment> combinedTrackedEnrollments = new ArrayList<>();
        combinedTrackedEnrollments.addAll(classEnrollments);
        combinedTrackedEnrollments.addAll(individualEnrollments);

        // =====================================================================
        // 2. РОЗКЛАД КЛАСУ (НА ТИЖДЕНЬ)
        // =====================================================================
        LocalDate refWeekDate = (weekDate != null) ? weekDate : today;
        LocalDate classWeekStart = refWeekDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate classWeekEnd = classWeekStart.plusDays(6);

        List<Integer> classEnrollmentIds = classEnrollments.stream()
                .map(Enrollment::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        List<ScheduleSlot> classSlots = classEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(classEnrollmentIds);

        List<TeacherSubstitution> classWeekSubstitutions = classEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : substitutionRepo.findActiveForEnrollmentsInRange(classEnrollmentIds, classWeekStart, classWeekEnd);

        List<CuratorScheduleDayView> classWeekDays = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate currentDate = classWeekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();
            List<CuratorScheduleSlotView> daySlots = new ArrayList<>();

            for (ScheduleSlot slot : classSlots) {
                if (!slot.isActiveOnDate(currentDate)) {
                    continue;
                }
                Enrollment en = slot.getEnrollment();
                if (en == null) {
                    continue;
                }
                StudyGroup targetGroup = en.getStudyGroup();
                if (academicCalendarService.isLessonHiddenOnDate(
                        school != null ? school.getId() : null, currentDate, targetGroup)) {
                    continue;
                }

                TeacherSubstitution activeSub = classWeekSubstitutions.stream()
                        .filter(ts -> ts.getEnrollment() != null
                                && Objects.equals(ts.getEnrollment().getId(), en.getId())
                                && ts.getSubstituteTeacher() != null
                                && !currentDate.isBefore(ts.getStartDate())
                                && !currentDate.isAfter(ts.getEndDate()))
                        .findFirst()
                        .orElse(null);

                boolean isSubgroupSlot = targetGroup != null
                        && !Objects.equals(targetGroup.getId(), loadedGroup.getId());

                daySlots.add(new CuratorScheduleSlotView(
                        slot.getId(),
                        en.getId(),
                        slot.getLessonNumber(),
                        slot.getStartTime(),
                        slot.getEndTime(),
                        slot.getRoom(),
                        slot.getLessonType(),
                        en.getSubject() != null ? en.getSubject().getName() : "Предмет",
                        en.getTeacherDisplayName(),
                        targetGroup != null ? targetGroup.getName() : loadedGroup.getName(),
                        isSubgroupSlot,
                        activeSub != null ? activeSub.getSubstituteTeacher().getFullName() : null,
                        activeSub != null ? activeSub.getReason() : null
                ));
            }

            daySlots.sort(Comparator
                    .comparing(CuratorScheduleSlotView::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(CuratorScheduleSlotView::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(CuratorScheduleSlotView::getGroupName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

            classWeekDays.add(new CuratorScheduleDayView(
                    dow,
                    getUkrainianDayName(dow),
                    getUkrainianShortDayName(dow),
                    currentDate,
                    currentDate.equals(today),
                    daySlots
            ));
        }

        boolean classHasSundayLessons = classWeekDays.stream()
                .filter(d -> d.getDayOfWeek() == DayOfWeek.SUNDAY)
                .anyMatch(d -> !d.getSlots().isEmpty());

        model.addAttribute("classWeekStart", classWeekStart);
        model.addAttribute("classWeekEnd", classWeekEnd);
        model.addAttribute("classPrevWeekDate", classWeekStart.minusWeeks(1));
        model.addAttribute("classNextWeekDate", classWeekStart.plusWeeks(1));
        model.addAttribute("classReferenceDate", refWeekDate);
        model.addAttribute("isClassCurrentWeek",
                classWeekStart.equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));
        model.addAttribute("classWeekDays", classWeekDays);
        model.addAttribute("classHasSundayLessons", classHasSundayLessons);

        // =====================================================================
        // 3. ЖУРНАЛИ КЛАСУ, ЗВЕДЕНИЙ ТАБЕЛЬ ТА 4. ОБЛІК ВІДВІДУВАНОСТІ
        // =====================================================================
        LocalDate effectiveAttFrom = attFrom != null
                ? attFrom
                : (selectedTerm != null && selectedTerm.getStartDate() != null
                        ? selectedTerm.getStartDate()
                        : today.withDayOfMonth(1));
        LocalDate effectiveAttTo = attTo != null ? attTo : today;
        if (effectiveAttTo.isBefore(effectiveAttFrom)) {
            effectiveAttTo = effectiveAttFrom;
        }
        model.addAttribute("attFrom", effectiveAttFrom);
        model.addAttribute("attTo", effectiveAttTo);
        model.addAttribute("attStudentId", attStudentId);

        Map<Integer, Subject> orderedSubjectsMap = new LinkedHashMap<>();
        for (Enrollment en : classEnrollments) {
            if (en.getSubject() != null && en.getSubject().getId() != null) {
                orderedSubjectsMap.putIfAbsent(en.getSubject().getId(), en.getSubject());
            }
        }
        for (Enrollment en : individualEnrollments) {
            if (en.getSubject() != null && en.getSubject().getId() != null) {
                orderedSubjectsMap.putIfAbsent(en.getSubject().getId(), en.getSubject());
            }
        }
        List<Subject> classSubjects = new ArrayList<>(orderedSubjectsMap.values());
        model.addAttribute("classSubjects", classSubjects);

        // Агрегація оцінок та пропусків по всіх журналах класу
        Map<Integer, Map<Integer, List<Double>>> studentSubjectWeightedScores = new HashMap<>();
        Map<Integer, Map<Integer, Integer>> studentSubjectSummaryGrade = new HashMap<>();
        Map<Integer, Integer> studentTotalMarkedMap = new HashMap<>();
        Map<Integer, Integer> studentPresentCountMap = new HashMap<>();
        Map<Integer, Integer> studentAbsNMap = new HashMap<>();
        Map<Integer, Integer> studentAbsHvMap = new HashMap<>();
        Map<Integer, Integer> studentAbsPpMap = new HashMap<>();

        // Карта денної відвідуваності: date -> studentId -> List<String> (статуси уроків за день)
        Map<LocalDate, Map<Integer, List<String>>> dailyStudentStatuses = new TreeMapComparatorHelper().createDateMap();
        List<CuratorAbsenceItem> absenceItems = new ArrayList<>();
        List<CuratorJournalSummary> journalSummaries = new ArrayList<>();

        for (Enrollment en : combinedTrackedEnrollments) {
            List<LessonSession> allEnSessions = sessionRepo.findSessionsWithFilters(
                    en.getId(), null, null, null, Sort.by(Sort.Direction.ASC, "lessonDate", "id"));

            final AcademicTerm filterTerm = selectedTerm;
            List<LessonSession> termSessions = allEnSessions.stream()
                    .filter(s -> {
                        if (filterTerm == null || s.getLessonDate() == null) {
                            return true;
                        }
                        LocalDate d = s.getLessonDate().toLocalDate();
                        return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                    })
                    .collect(Collectors.toList());

            double enWeightedSum = 0.0;
            double enTotalWeight = 0.0;
            int enMarked = 0;
            int enPresent = 0;
            LessonSession lastConductedSession = null;

            Integer subjId = en.getSubject() != null ? en.getSubject().getId() : null;
            String subjName = en.getSubject() != null ? en.getSubject().getName() : "Предмет";

            for (LessonSession ls : termSessions) {
                if (ls.getTopic() != null && !ls.getTopic().isBlank()) {
                    lastConductedSession = ls;
                }
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                boolean isSummaryCol = (lt != null && Boolean.TRUE.equals(lt.getIsSummary()));
                double weight = (lt != null && lt.getWeight() != null && lt.getWeight() > 0) ? lt.getWeight() : 1.0;

                LocalDate sessionDate = ls.getLessonDate() != null ? ls.getLessonDate().toLocalDate() : null;
                LocalTime sessionTime = ls.getLessonDate() != null ? ls.getLessonDate().toLocalTime() : null;

                if (ls.getRecords() != null) {
                    for (LessonRecord rec : ls.getRecords()) {
                        if (rec.getStudent() == null || rec.getStudent().getId() == null) {
                            continue;
                        }
                        Integer stId = rec.getStudent().getId();
                        if (!onsiteIds.contains(stId) && !individualIds.contains(stId)) {
                            continue;
                        }

                        if (!isSummaryCol) {
                            enMarked++;
                            studentTotalMarkedMap.merge(stId, 1, Integer::sum);

                            if (Boolean.TRUE.equals(rec.getIsPresent())) {
                                enPresent++;
                                studentPresentCountMap.merge(stId, 1, Integer::sum);
                                if (sessionDate != null
                                        && !sessionDate.isBefore(effectiveAttFrom)
                                        && !sessionDate.isAfter(effectiveAttTo)) {
                                    dailyStudentStatuses
                                            .computeIfAbsent(sessionDate, k -> new HashMap<>())
                                            .computeIfAbsent(stId, k -> new ArrayList<>())
                                            .add("OK");
                                }
                            } else {
                                String rawCode = rec.getTeacherComment() != null
                                        ? rec.getTeacherComment().trim().toUpperCase(Locale.ROOT)
                                        : "Н";
                                String absCode = ABSENCE_CODES.contains(rawCode) ? rawCode : "Н";
                                if ("ХВ".equals(absCode)) {
                                    studentAbsHvMap.merge(stId, 1, Integer::sum);
                                } else if ("ПП".equals(absCode)) {
                                    studentAbsPpMap.merge(stId, 1, Integer::sum);
                                } else {
                                    studentAbsNMap.merge(stId, 1, Integer::sum);
                                }

                                if (sessionDate != null
                                        && !sessionDate.isBefore(effectiveAttFrom)
                                        && !sessionDate.isAfter(effectiveAttTo)) {
                                    dailyStudentStatuses
                                            .computeIfAbsent(sessionDate, k -> new HashMap<>())
                                            .computeIfAbsent(stId, k -> new ArrayList<>())
                                            .add(absCode);

                                    if (attStudentId == null || Objects.equals(attStudentId, stId)) {
                                        absenceItems.add(new CuratorAbsenceItem(
                                                rec.getId(),
                                                sessionDate,
                                                sessionTime,
                                                subjName,
                                                en.getTargetDisplayName(),
                                                en.getTeacherDisplayName(),
                                                stId,
                                                rec.getStudent().getFullName(),
                                                individualIds.contains(stId) ? "Індивідуальна" : "Очна",
                                                absCode,
                                                getAbsenceReasonLabel(absCode)
                                        ));
                                    }
                                }
                            }

                            if (rec.getGrade() != null && rec.getGrade() > 0) {
                                enWeightedSum += rec.getGrade() * weight;
                                enTotalWeight += weight;

                                if (subjId != null) {
                                    studentSubjectWeightedScores
                                            .computeIfAbsent(stId, k -> new HashMap<>())
                                            .computeIfAbsent(subjId, k -> new ArrayList<>())
                                            .add(rec.getGrade() * weight);
                                }
                            }
                        } else if (subjId != null && rec.getGrade() != null && rec.getGrade() > 0) {
                            studentSubjectSummaryGrade
                                    .computeIfAbsent(stId, k -> new HashMap<>())
                                    .put(subjId, rec.getGrade());
                        }
                    }
                }
            }

            boolean isSubgroupEn = en.isGroupEnrollment()
                    && en.getStudyGroup() != null
                    && !Objects.equals(en.getStudyGroup().getId(), loadedGroup.getId());

            String journalCategory = !en.isGroupEnrollment()
                    ? "INDIVIDUAL"
                    : (isSubgroupEn ? "SUBGROUP" : "CLASS");

            String enAvg = enTotalWeight > 0
                    ? String.format(Locale.US, "%.1f", enWeightedSum / enTotalWeight)
                    : "—";
            int enAttPct = enMarked > 0 ? (int) Math.round((enPresent * 100.0) / enMarked) : 100;

            journalSummaries.add(new CuratorJournalSummary(
                    en.getId(),
                    subjName,
                    en.getTargetDisplayName(),
                    journalCategory,
                    en.getTeacherDisplayName(),
                    termSessions.size(),
                    enAvg,
                    enAttPct,
                    lastConductedSession != null && lastConductedSession.getLessonDate() != null
                            ? lastConductedSession.getLessonDate().toLocalDate()
                            : null,
                    lastConductedSession != null ? lastConductedSession.getTopic() : null
            ));
        }

        // Формування зведеного табелю (Учні × Предмети)
        Map<String, String> studentSubjectGradeMatrix = new HashMap<>();
        Map<Integer, String> studentOverallAvgMap = new HashMap<>();
        Map<Integer, List<Double>> subjectGradesCollector = new HashMap<>();
        List<CuratorStudentRow> curatorStudentRows = new ArrayList<>();

        for (User st : allClassStudents) {
            Integer stId = st.getId();
            double allSubjSum = 0.0;
            int allSubjCount = 0;

            for (Subject subj : classSubjects) {
                Integer subjId = subj.getId();
                Integer summaryVal = studentSubjectSummaryGrade
                        .getOrDefault(stId, Collections.emptyMap())
                        .get(subjId);

                String cellGradeStr = "—";
                Double numericForAvg = null;

                if (summaryVal != null && summaryVal > 0) {
                    cellGradeStr = String.valueOf(summaryVal);
                    numericForAvg = summaryVal.doubleValue();
                } else {
                    List<Double> scores = studentSubjectWeightedScores
                            .getOrDefault(stId, Collections.emptyMap())
                            .get(subjId);
                    if (scores != null && !scores.isEmpty()) {
                        double avg = scores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                        cellGradeStr = String.format(Locale.US, "%.1f", avg);
                        numericForAvg = avg;
                    }
                }

                studentSubjectGradeMatrix.put(stId + "_" + subjId, cellGradeStr);
                if (numericForAvg != null) {
                    allSubjSum += numericForAvg;
                    allSubjCount++;
                    subjectGradesCollector
                            .computeIfAbsent(subjId, k -> new ArrayList<>())
                            .add(numericForAvg);
                }
            }

            String overallAvg = allSubjCount > 0
                    ? String.format(Locale.US, "%.1f", allSubjSum / allSubjCount)
                    : "—";
            studentOverallAvgMap.put(stId, overallAvg);

            int marked = studentTotalMarkedMap.getOrDefault(stId, 0);
            int present = studentPresentCountMap.getOrDefault(stId, 0);
            int attPct = marked > 0 ? (int) Math.round((present * 100.0) / marked) : 100;

            int absN = studentAbsNMap.getOrDefault(stId, 0);
            int absHv = studentAbsHvMap.getOrDefault(stId, 0);
            int absPp = studentAbsPpMap.getOrDefault(stId, 0);

            boolean isInd = individualIds.contains(stId) && !onsiteIds.contains(stId);
            curatorStudentRows.add(new CuratorStudentRow(
                    st,
                    isInd ? "INDIVIDUAL" : "ONSITE",
                    isInd ? "Індивідуальна" : "Очна",
                    studentSubgroupNamesMap.getOrDefault(stId, Collections.emptyList()),
                    overallAvg,
                    attPct,
                    absN + absHv + absPp,
                    absN,
                    absHv,
                    absPp
            ));
        }

        Map<Integer, String> subjectAvgMap = new HashMap<>();
        for (Subject subj : classSubjects) {
            List<Double> vals = subjectGradesCollector.get(subj.getId());
            if (vals != null && !vals.isEmpty()) {
                double avg = vals.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                subjectAvgMap.put(subj.getId(), String.format(Locale.US, "%.1f", avg));
            } else {
                subjectAvgMap.put(subj.getId(), "—");
            }
        }

        // Зведення щоденної відвідуваності за обраний період
        List<LocalDate> attendanceDates = new ArrayList<>(dailyStudentStatuses.keySet());
        Map<String, String> dailyAttendanceMatrix = new HashMap<>();
        for (LocalDate d : attendanceDates) {
            Map<Integer, List<String>> dayMap = dailyStudentStatuses.getOrDefault(d, Collections.emptyMap());
            for (User st : allClassStudents) {
                List<String> statuses = dayMap.get(st.getId());
                if (statuses == null || statuses.isEmpty()) {
                    dailyAttendanceMatrix.put(st.getId() + "_" + d, "");
                    continue;
                }
                long absCount = statuses.stream().filter(s -> !"OK".equals(s)).count();
                if (absCount == 0) {
                    dailyAttendanceMatrix.put(st.getId() + "_" + d, "OK");
                } else {
                    String dominantCode = statuses.stream()
                            .filter(s -> !"OK".equals(s))
                            .findFirst()
                            .orElse("Н");
                    dailyAttendanceMatrix.put(st.getId() + "_" + d, dominantCode);
                }
            }
        }

        absenceItems.sort(Comparator
                .comparing(CuratorAbsenceItem::getDate, Comparator.reverseOrder())
                .thenComparing(CuratorAbsenceItem::getStudentName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(CuratorAbsenceItem::getTime, Comparator.nullsLast(Comparator.naturalOrder())));

        int totalN = studentAbsNMap.values().stream().mapToInt(Integer::intValue).sum();
        int totalHv = studentAbsHvMap.values().stream().mapToInt(Integer::intValue).sum();
        int totalPp = studentAbsPpMap.values().stream().mapToInt(Integer::intValue).sum();
        int totalClassMarked = studentTotalMarkedMap.values().stream().mapToInt(Integer::intValue).sum();
        int totalClassPresent = studentPresentCountMap.values().stream().mapToInt(Integer::intValue).sum();
        int classAttendancePct = totalClassMarked > 0
                ? (int) Math.round((totalClassPresent * 100.0) / totalClassMarked)
                : 100;

        model.addAttribute("curatorStudentRows", curatorStudentRows);
        model.addAttribute("journalSummaries", journalSummaries);
        model.addAttribute("studentSubjectGradeMatrix", studentSubjectGradeMatrix);
        model.addAttribute("studentOverallAvgMap", studentOverallAvgMap);
        model.addAttribute("subjectAvgMap", subjectAvgMap);

        model.addAttribute("attendanceDates", attendanceDates);
        model.addAttribute("dailyAttendanceMatrix", dailyAttendanceMatrix);
        model.addAttribute("absenceItems", absenceItems);
        model.addAttribute("classAttendancePct", classAttendancePct);
        model.addAttribute("totalAbsenceLessons", totalN + totalHv + totalPp);
        model.addAttribute("totalAbsenceN", totalN);
        model.addAttribute("totalAbsenceHv", totalHv);
        model.addAttribute("totalAbsencePp", totalPp);

        return "teacher-curator";
    }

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

        List<SchoolLessonType> schoolLessonTypes = getSchoolLessonTypes(school);
        Map<String, SchoolLessonType> lessonTypeByCode = new LinkedHashMap<>();
        for (SchoolLessonType lt : schoolLessonTypes) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }
        model.addAttribute("gradebookLessonTypes", schoolLessonTypes);
        model.addAttribute("lessonTypeByCode", lessonTypeByCode);

        if (selectedEnrollment == null) {
            model.addAttribute("rosterStudents", Collections.emptyList());
            model.addAttribute("journalSessions", Collections.emptyList());
            model.addAttribute("editableSessionIds", Collections.emptySet());
            model.addAttribute("cellDisplayMap", Collections.emptyMap());
            model.addAttribute("studentWeightedAvgMap", Collections.emptyMap());
            model.addAttribute("studentAttendancePctMap", Collections.emptyMap());
            model.addAttribute("isElementaryNus", false);
            model.addAttribute("individualStudentsCount", 0);
            model.addAttribute("hasScheduleSlots", false);
            return "teacher-gradebook";
        }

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

        for (LessonSession ls : journalSessions) {
            LocalDate d = ls.getLessonDate() != null ? ls.getLessonDate().toLocalDate() : today;
            boolean canEditCol = isOriginal || enrollmentSubstitutions.stream()
                    .anyMatch(sub -> sub.getStartDate() != null && sub.getEndDate() != null
                            && !d.isBefore(sub.getStartDate()) && !d.isAfter(sub.getEndDate()));
            if (canEditCol && ls.getId() != null) {
                editableSessionIds.add(ls.getId());
            }

            if (ls.getRecords() != null) {
                for (LessonRecord rec : ls.getRecords()) {
                    if (rec.getStudent() == null || rec.getStudent().getId() == null || ls.getId() == null) {
                        continue;
                    }
                    String key = rec.getStudent().getId() + "_" + ls.getId();
                    cellDisplayMap.put(key, formatRecordDisplayValue(rec));
                }
            }
        }

        Map<Integer, String> studentWeightedAvgMap = new HashMap<>();
        Map<Integer, Integer> studentAttendancePctMap = new HashMap<>();

        for (User st : rosterStudents) {
            double weightedSum = 0.0;
            double totalWeight = 0.0;
            int totalMarked = 0;
            int presentCount = 0;

            for (LessonSession ls : journalSessions) {
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                boolean isSummaryCol = (lt != null && Boolean.TRUE.equals(lt.getIsSummary()));
                double weight = (lt != null && lt.getWeight() != null && lt.getWeight() > 0) ? lt.getWeight() : 1.0;

                LessonRecord rec = (ls.getRecords() != null)
                        ? ls.getRecords().stream()
                            .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getId(), st.getId()))
                            .findFirst()
                            .orElse(null)
                        : null;

                if (rec != null) {
                    if (!isSummaryCol) {
                        totalMarked++;
                        if (Boolean.TRUE.equals(rec.getIsPresent())) {
                            presentCount++;
                        }
                    }
                    if (!isSummaryCol && rec.getGrade() != null && rec.getGrade() > 0) {
                        weightedSum += rec.getGrade() * weight;
                        totalWeight += weight;
                    }
                }
            }

            String avgStr = (totalWeight > 0)
                    ? String.format(Locale.US, "%.1f", weightedSum / totalWeight)
                    : "—";
            int attPct = (totalMarked > 0) ? (int) Math.round((presentCount * 100.0) / totalMarked) : 100;

            studentWeightedAvgMap.put(st.getId(), avgStr);
            studentAttendancePctMap.put(st.getId(), attPct);
        }

        model.addAttribute("journalSessions", journalSessions);
        model.addAttribute("editableSessionIds", editableSessionIds);
        model.addAttribute("cellDisplayMap", cellDisplayMap);
        model.addAttribute("studentWeightedAvgMap", studentWeightedAvgMap);
        model.addAttribute("studentAttendancePctMap", studentAttendancePctMap);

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
        if (NUS_LEVELS.contains(comment)) {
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

        LessonSession ls = new LessonSession();
        ls.setEnrollment(enrollment);
        ls.setConductedByTeacher(teacher);
        ls.setLessonDate(LocalDateTime.of(sessionDate, parsedTime));
        ls.setLessonType(lessonType);
        ls.setTopic(topic != null ? topic.trim() : "");
        ls.setHomework(homework != null ? homework.trim() : "");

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
        } else {
            int numericGrade;
            try {
                numericGrade = Integer.parseInt(rawValue);
            } catch (NumberFormatException ex) {
                return ResponseEntity.badRequest().body(Map.of(
                        "ok", false,
                        "error", "Допустимі значення: 1–" + maxGrade + (isSummaryCol ? "" : ", Н, ХВ, ПП") + " або В, Д, С, П"));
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
                "grade", record.getGrade() != null ? record.getGrade() : 0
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
        if (payload.containsKey("lessonDate") && payload.get("lessonDate") != null) {
            String dateStr = String.valueOf(payload.get("lessonDate")).trim();
            if (!dateStr.isEmpty()) {
                LocalDate newDate = LocalDate.parse(dateStr);
                if (!canAccessEnrollmentOnDate(enrollment, teacher, newDate)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(Map.of("ok", false, "error", "Нова дата виходить за межі доступу"));
                }
                LocalTime oldTime = lessonSession.getLessonDate() != null
                        ? lessonSession.getLessonDate().toLocalTime()
                        : LocalTime.of(8, 30);
                lessonSession.setLessonDate(LocalDateTime.of(newDate, oldTime));
            }
        }

        if (lessonSession.getConductedByTeacher() == null) {
            lessonSession.setConductedByTeacher(teacher);
        }
        sessionRepo.save(lessonSession);

        return ResponseEntity.ok(Map.of("ok", true));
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

        Map<String, SchoolLessonType> lessonTypeByCode = new HashMap<>();
        for (SchoolLessonType lt : getSchoolLessonTypes(school)) {
            if (lt.getCode() != null) {
                lessonTypeByCode.put(lt.getCode(), lt);
            }
        }

        SchoolLessonType targetLt = lessonTypeByCode.get(targetSession.getLessonType());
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

        List<LessonSession> priorSessions = (targetIndex >= 0)
                ? scopeSessions.subList(0, targetIndex)
                : scopeSessions.stream()
                    .filter(s -> !Objects.equals(s.getId(), targetSession.getId()))
                    .collect(Collectors.toList());

        List<LessonSession> sourceSessions;
        if (isAnnualTarget) {
            sourceSessions = priorSessions.stream()
                    .filter(s -> {
                        SchoolLessonType lt = lessonTypeByCode.get(s.getLessonType());
                        if (lt == null || !Boolean.TRUE.equals(lt.getIsSummary())) return false;
                        String c = s.getLessonType() != null ? s.getLessonType().toLowerCase(Locale.ROOT) : "";
                        String n = lt.getName() != null ? lt.getName().toLowerCase(Locale.ROOT) : "";
                        return c.contains("semest") || n.contains("семестр") || c.contains("adjust") || n.contains("скориг");
                    })
                    .collect(Collectors.toList());
        } else if (isSemesterTarget) {
            List<LessonSession> thematicSessions = priorSessions.stream()
                    .filter(s -> {
                        SchoolLessonType lt = lessonTypeByCode.get(s.getLessonType());
                        if (lt == null || !Boolean.TRUE.equals(lt.getIsSummary())) return false;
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
                            SchoolLessonType lt = lessonTypeByCode.get(s.getLessonType());
                            return lt == null || !Boolean.TRUE.equals(lt.getIsSummary());
                        })
                        .collect(Collectors.toList());
            }
        } else {
            int prevSummaryIdx = -1;
            for (int i = priorSessions.size() - 1; i >= 0; i--) {
                SchoolLessonType lt = lessonTypeByCode.get(priorSessions.get(i).getLessonType());
                if (lt != null && Boolean.TRUE.equals(lt.getIsSummary())) {
                    prevSummaryIdx = i;
                    break;
                }
            }
            sourceSessions = priorSessions.subList(prevSummaryIdx + 1, priorSessions.size()).stream()
                    .filter(s -> {
                        SchoolLessonType lt = lessonTypeByCode.get(s.getLessonType());
                        return lt == null || !Boolean.TRUE.equals(lt.getIsSummary());
                    })
                    .collect(Collectors.toList());
        }

        List<User> roster = resolveRosterForEnrollment(enrollment);
        Map<Integer, Integer> computedGrades = new HashMap<>();

        for (User st : roster) {
            LessonRecord targetRec = targetSession.getRecords().stream()
                    .filter(r -> r.getStudent() != null && Objects.equals(r.getStudent().getId(), st.getId()))
                    .findFirst()
                    .orElseGet(() -> {
                        LessonRecord created = new LessonRecord();
                        created.setStudent(st);
                        created.setIsPresent(true);
                        targetSession.addRecord(created);
                        return created;
                    });

            if (targetRec.getGrade() != null && targetRec.getGrade() > 0) {
                computedGrades.put(st.getId(), targetRec.getGrade());
                continue;
            }

            double weightedSum = 0.0;
            double totalWeight = 0.0;

            for (LessonSession ls : sourceSessions) {
                SchoolLessonType lt = lessonTypeByCode.get(ls.getLessonType());
                double w = (!isSemesterTarget && !isAnnualTarget && lt != null && lt.getWeight() != null && lt.getWeight() > 0)
                        ? lt.getWeight()
                        : 1.0;

                LessonRecord r = ls.getRecords().stream()
                        .filter(rec -> rec.getStudent() != null && Objects.equals(rec.getStudent().getId(), st.getId()))
                        .findFirst()
                        .orElse(null);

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
                computedGrades.put(st.getId(), clamped);
            }
        }

        sessionRepo.save(targetSession);
        return ResponseEntity.ok(Map.of("ok", true, "grades", computedGrades));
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
        model.addAttribute("curatedGroups", getCuratedGroupsSorted(user.getId()));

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

    private static class TreeMapComparatorHelper {
        Map<LocalDate, Map<Integer, List<String>>> createDateMap() {
            return new java.util.TreeMap<>();
        }
    }

    // =========================================================================
    // VIEW DTO ДЛЯ РОЗКЛАДУ ВЧИТЕЛЯ ТА КАБІНЕТУ КЛАСНОГО КЕРІВНИКА
    // =========================================================================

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

    public static class CuratorStudentRow {
        private final User student;
        private final String studyForm;
        private final String studyFormLabel;
        private final List<String> subgroups;
        private final String overallAverage;
        private final int attendancePct;
        private final int totalAbsences;
        private final int unexcusedAbsences;
        private final int sickAbsences;
        private final int excusedAbsences;

        public CuratorStudentRow(User student,
                                 String studyForm,
                                 String studyFormLabel,
                                 List<String> subgroups,
                                 String overallAverage,
                                 int attendancePct,
                                 int totalAbsences,
                                 int unexcusedAbsences,
                                 int sickAbsences,
                                 int excusedAbsences) {
            this.student = student;
            this.studyForm = studyForm;
            this.studyFormLabel = studyFormLabel;
            this.subgroups = subgroups;
            this.overallAverage = overallAverage;
            this.attendancePct = attendancePct;
            this.totalAbsences = totalAbsences;
            this.unexcusedAbsences = unexcusedAbsences;
            this.sickAbsences = sickAbsences;
            this.excusedAbsences = excusedAbsences;
        }

        public User getStudent() { return student; }
        public String getStudyForm() { return studyForm; }
        public String getStudyFormLabel() { return studyFormLabel; }
        public List<String> getSubgroups() { return subgroups; }
        public String getOverallAverage() { return overallAverage; }
        public int getAttendancePct() { return attendancePct; }
        public int getTotalAbsences() { return totalAbsences; }
        public int getUnexcusedAbsences() { return unexcusedAbsences; }
        public int getSickAbsences() { return sickAbsences; }
        public int getExcusedAbsences() { return excusedAbsences; }
    }

    public static class CuratorScheduleDayView {
        private final DayOfWeek dayOfWeek;
        private final String dayName;
        private final String shortDayName;
        private final LocalDate date;
        private final boolean today;
        private final List<CuratorScheduleSlotView> slots;

        public CuratorScheduleDayView(DayOfWeek dayOfWeek,
                                      String dayName,
                                      String shortDayName,
                                      LocalDate date,
                                      boolean today,
                                      List<CuratorScheduleSlotView> slots) {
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
        public List<CuratorScheduleSlotView> getSlots() { return slots; }
    }

    public static class CuratorScheduleSlotView {
        private final Integer slotId;
        private final Integer enrollmentId;
        private final Integer lessonNumber;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final String room;
        private final String lessonType;
        private final String subjectName;
        private final String teacherName;
        private final String groupName;
        private final boolean subgroup;
        private final String substituteTeacherName;
        private final String substitutionReason;

        public CuratorScheduleSlotView(Integer slotId,
                                       Integer enrollmentId,
                                       Integer lessonNumber,
                                       LocalTime startTime,
                                       LocalTime endTime,
                                       String room,
                                       String lessonType,
                                       String subjectName,
                                       String teacherName,
                                       String groupName,
                                       boolean subgroup,
                                       String substituteTeacherName,
                                       String substitutionReason) {
            this.slotId = slotId;
            this.enrollmentId = enrollmentId;
            this.lessonNumber = lessonNumber;
            this.startTime = startTime;
            this.endTime = endTime;
            this.room = room;
            this.lessonType = lessonType;
            this.subjectName = subjectName;
            this.teacherName = teacherName;
            this.groupName = groupName;
            this.subgroup = subgroup;
            this.substituteTeacherName = substituteTeacherName;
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
        public String getTeacherName() { return teacherName; }
        public String getGroupName() { return groupName; }
        public boolean isSubgroup() { return subgroup; }
        public String getSubstituteTeacherName() { return substituteTeacherName; }
        public String getSubstitutionReason() { return substitutionReason; }
    }

    public static class CuratorJournalSummary {
        private final Integer enrollmentId;
        private final String subjectName;
        private final String targetName;
        private final String category;
        private final String teacherName;
        private final int sessionsCount;
        private final String averageGrade;
        private final int attendancePct;
        private final LocalDate lastLessonDate;
        private final String lastLessonTopic;

        public CuratorJournalSummary(Integer enrollmentId,
                                     String subjectName,
                                     String targetName,
                                     String category,
                                     String teacherName,
                                     int sessionsCount,
                                     String averageGrade,
                                     int attendancePct,
                                     LocalDate lastLessonDate,
                                     String lastLessonTopic) {
            this.enrollmentId = enrollmentId;
            this.subjectName = subjectName;
            this.targetName = targetName;
            this.category = category;
            this.teacherName = teacherName;
            this.sessionsCount = sessionsCount;
            this.averageGrade = averageGrade;
            this.attendancePct = attendancePct;
            this.lastLessonDate = lastLessonDate;
            this.lastLessonTopic = lastLessonTopic;
        }

        public Integer getEnrollmentId() { return enrollmentId; }
        public String getSubjectName() { return subjectName; }
        public String getTargetName() { return targetName; }
        public String getCategory() { return category; }
        public String getTeacherName() { return teacherName; }
        public int getSessionsCount() { return sessionsCount; }
        public String getAverageGrade() { return averageGrade; }
        public int getAttendancePct() { return attendancePct; }
        public LocalDate getLastLessonDate() { return lastLessonDate; }
        public String getLastLessonTopic() { return lastLessonTopic; }
    }

    public static class CuratorAbsenceItem {
        private final Integer recordId;
        private final LocalDate date;
        private final LocalTime time;
        private final String subjectName;
        private final String targetName;
        private final String teacherName;
        private final Integer studentId;
        private final String studentName;
        private final String studyFormLabel;
        private final String absenceCode;
        private final String absenceLabel;

        public CuratorAbsenceItem(Integer recordId,
                                  LocalDate date,
                                  LocalTime time,
                                  String subjectName,
                                  String targetName,
                                  String teacherName,
                                  Integer studentId,
                                  String studentName,
                                  String studyFormLabel,
                                  String absenceCode,
                                  String absenceLabel) {
            this.recordId = recordId;
            this.date = date;
            this.time = time;
            this.subjectName = subjectName;
            this.targetName = targetName;
            this.teacherName = teacherName;
            this.studentId = studentId;
            this.studentName = studentName;
            this.studyFormLabel = studyFormLabel;
            this.absenceCode = absenceCode;
            this.absenceLabel = absenceLabel;
        }

        public Integer getRecordId() { return recordId; }
        public LocalDate getDate() { return date; }
        public LocalTime getTime() { return time; }
        public String getSubjectName() { return subjectName; }
        public String getTargetName() { return targetName; }
        public String getTeacherName() { return teacherName; }
        public Integer getStudentId() { return studentId; }
        public String getStudentName() { return studentName; }
        public String getStudyFormLabel() { return studyFormLabel; }
        public String getAbsenceCode() { return absenceCode; }
        public String getAbsenceLabel() { return absenceLabel; }
    }
}