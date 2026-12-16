package com.musicschool.diary.service;

import java.time.LocalDate;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.dto.CuratorGradebookViewDto;
import com.musicschool.diary.dto.EffectiveLessonTypeDto;
import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.StudyMode;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.StudyGroupRepository;

@Service
public class CuratorGradebookService {

    private static final Set<String> ABSENCE_CODES = Set.of("Н", "ХВ", "ПП");
    private static final Set<String> NUS_LEVELS = Set.of("В", "Д", "С", "П");
    private static final Set<String> SUMMARY_STATUS_CODES = Set.of("Н/А", "ЗВ", "ЗАР");
    private static final Pattern TRAILING_PARENS_PATTERN = Pattern.compile("\\(([^()]+)\\)\\s*$");

    private static final Comparator<Enrollment> ENROLLMENT_COMPARATOR = Comparator
            .comparingInt(Enrollment::getJournalOrder)
            .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null
                    ? en.getSubject().getName()
                    : "", String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(en -> en.getId() != null ? en.getId() : 0);

    private final StudyGroupRepository groupRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final LessonSessionRepository sessionRepo;
    private final AcademicYearRepository academicYearRepo;
    private final LessonTypeResolverService lessonTypeResolver;

    public CuratorGradebookService(
            StudyGroupRepository groupRepo,
            EnrollmentRepository enrollmentRepo,
            LessonSessionRepository sessionRepo,
            AcademicYearRepository academicYearRepo,
            LessonTypeResolverService lessonTypeResolver) {
        this.groupRepo = groupRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.academicYearRepo = academicYearRepo;
        this.lessonTypeResolver = lessonTypeResolver;
    }

    /**
     * Перевіряє, чи належить журнал (Enrollment) до класу куратора
     * (загальнокласний предмет, підгрупа цього класу або індивідуальний учень класу).
     */
    @Transactional(readOnly = true)
    public boolean isEnrollmentBelongsToGroup(StudyGroup group, Enrollment enrollment) {
        if (group == null || group.getId() == null || enrollment == null) {
            return false;
        }
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup targetGroup = enrollment.getStudyGroup();
            if (Objects.equals(targetGroup.getId(), group.getId())) {
                return true;
            }
            if (targetGroup.getParentGroup() != null
                    && Objects.equals(targetGroup.getParentGroup().getId(), group.getId())) {
                return true;
            }
            return false;
        }
        if (enrollment.getStudent() != null && enrollment.getStudent().getId() != null) {
            StudyGroup loadedGroup = groupRepo.findByIdWithStudents(group.getId()).orElse(group);
            return loadedGroup.getStudentStudyMode(enrollment.getStudent().getId()) == StudyMode.INDIVIDUAL
                    && loadedGroup.getIndividualStudents().stream()
                            .anyMatch(st -> Objects.equals(st.getId(), enrollment.getStudent().getId()));
        }
        return false;
    }

    /**
     * Перевіряє, чи має вчитель право переглядати або друкувати журнал як класний керівник.
     */
    @Transactional(readOnly = true)
    public boolean canCuratorAccessEnrollment(User teacher, Enrollment enrollment) {
        if (teacher == null || teacher.getId() == null || enrollment == null) {
            return false;
        }
        List<StudyGroup> curatedGroups = groupRepo.findByCuratorIdAndIsActiveTrue(teacher.getId());
        for (StudyGroup group : curatedGroups) {
            if (isEnrollmentBelongsToGroup(group, enrollment)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Формує повну модель даних для сторінки перегляду журналів класу.
     */
    @Transactional(readOnly = true)
    public CuratorGradebookViewDto buildClassGradebookView(
            User curator,
            StudyGroup group,
            Integer requestedEnrollmentId,
            Integer requestedTermId) {

        StudyGroup loadedGroup = groupRepo.findByIdWithStudents(group.getId()).orElse(group);
        School school = loadedGroup.getSchool() != null ? loadedGroup.getSchool() : curator.getSchool();

        // 1. Загальнокласні журнали
        List<Enrollment> wholeClassEnrollments = new ArrayList<>(
                enrollmentRepo.findByStudyGroupIdOrderByJournalOrderAscIdAsc(loadedGroup.getId()));
        wholeClassEnrollments.sort(ENROLLMENT_COMPARATOR);

        // 2. Журнали підгруп класу
        List<StudyGroup> subgroups = groupRepo.findByParentGroupIdOrderByNameAsc(loadedGroup.getId()).stream()
                .filter(sg -> !Boolean.FALSE.equals(sg.getIsActive()))
                .toList();

        List<Enrollment> subgroupEnrollments = new ArrayList<>();
        if (!subgroups.isEmpty()) {
            List<Integer> subgroupIds = subgroups.stream()
                    .map(StudyGroup::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!subgroupIds.isEmpty()) {
                subgroupEnrollments.addAll(enrollmentRepo.findByStudyGroupIdsWithDetails(subgroupIds));
            }
        }
        subgroupEnrollments.sort(ENROLLMENT_COMPARATOR);

        Map<Integer, String> subgroupShortLabelMap = new LinkedHashMap<>();
        for (Enrollment en : subgroupEnrollments) {
            if (en.getId() != null) {
                subgroupShortLabelMap.put(en.getId(), extractSubgroupShortLabel(en, loadedGroup.getName()));
            }
        }

        // 3. Індивідуальні журнали учнів класу (StudyMode.INDIVIDUAL)
        List<User> individualStudents = loadedGroup.getIndividualStudents();
        List<Enrollment> individualEnrollments = new ArrayList<>();
        if (!individualStudents.isEmpty()) {
            List<Integer> indStudentIds = individualStudents.stream()
                    .map(User::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!indStudentIds.isEmpty()) {
                individualEnrollments.addAll(enrollmentRepo.findByStudentIdsWithDetails(indStudentIds));
            }
        }
        individualEnrollments.sort(ENROLLMENT_COMPARATOR);

        // Об'єднаний список у порядку відображення в селекторі
        Map<Integer, Enrollment> uniqueOrdered = new LinkedHashMap<>();
        for (Enrollment en : wholeClassEnrollments) {
            if (en.getId() != null) uniqueOrdered.putIfAbsent(en.getId(), en);
        }
        for (Enrollment en : subgroupEnrollments) {
            if (en.getId() != null) uniqueOrdered.putIfAbsent(en.getId(), en);
        }
        for (Enrollment en : individualEnrollments) {
            if (en.getId() != null) uniqueOrdered.putIfAbsent(en.getId(), en);
        }
        List<Enrollment> allEnrollments = new ArrayList<>(uniqueOrdered.values());

        // Визначення обраного журналу та сусідніх (для кнопок навігації)
        Enrollment selectedEnrollment = null;
        if (requestedEnrollmentId != null && uniqueOrdered.containsKey(requestedEnrollmentId)) {
            selectedEnrollment = uniqueOrdered.get(requestedEnrollmentId);
        } else if (!allEnrollments.isEmpty()) {
            selectedEnrollment = allEnrollments.get(0);
        }

        Enrollment previousEnrollment = null;
        Enrollment nextEnrollment = null;
        if (selectedEnrollment != null && allEnrollments.size() > 1) {
            int currentIdx = allEnrollments.indexOf(selectedEnrollment);
            if (currentIdx > 0) {
                previousEnrollment = allEnrollments.get(currentIdx - 1);
            }
            if (currentIdx >= 0 && currentIdx < allEnrollments.size() - 1) {
                nextEnrollment = allEnrollments.get(currentIdx + 1);
            }
        }

        boolean ownSubject = selectedEnrollment != null
                && selectedEnrollment.getTeacher() != null
                && curator != null
                && Objects.equals(selectedEnrollment.getTeacher().getId(), curator.getId());

        // Навчальний рік та семестри
        AcademicYear activeYear = (school != null && school.getId() != null)
                ? academicYearRepo.findActiveWithTerms(school.getId()).orElse(null)
                : null;

        List<AcademicTerm> terms = (activeYear != null && activeYear.getTerms() != null)
                ? activeYear.getTerms().stream()
                    .sorted(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList()
                : Collections.emptyList();

        AcademicTerm selectedTerm = resolveSelectedTerm(terms, requestedTermId);

        if (selectedEnrollment == null) {
            Map<String, EffectiveLessonTypeDto> schoolMap = lessonTypeResolver.getSchoolMapByCode(school);
            return new CuratorGradebookViewDto(
                    wholeClassEnrollments,
                    subgroupEnrollments,
                    individualEnrollments,
                    allEnrollments,
                    subgroupShortLabelMap,
                    null,
                    null,
                    null,
                    false,
                    activeYear,
                    terms,
                    selectedTerm,
                    schoolMap,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyMap(),
                    Collections.emptyMap(),
                    Collections.emptyMap(),
                    0L,
                    0L,
                    false,
                    individualStudents.size()
            );
        }

        Map<String, EffectiveLessonTypeDto> lessonTypeByCode =
                lessonTypeResolver.getEffectiveMapByCode(selectedEnrollment);

        Integer gradeLevel = loadedGroup.getGradeLevel();
        boolean isElementaryNus = (gradeLevel != null && gradeLevel >= 1 && gradeLevel <= 4);

        List<User> rosterStudents = resolveRosterForEnrollment(selectedEnrollment, loadedGroup);

        final AcademicTerm filterTerm = selectedTerm;
        List<LessonSession> journalSessions = sessionRepo.findSessionsWithFilters(
                        selectedEnrollment.getId(),
                        null,
                        null,
                        null,
                        Sort.by(Sort.Direction.ASC, "lessonDate", "id"))
                .stream()
                .filter(s -> {
                    if (filterTerm == null || s.getLessonDate() == null) {
                        return true;
                    }
                    LocalDate d = s.getLessonDate().toLocalDate();
                    return !d.isBefore(filterTerm.getStartDate()) && !d.isAfter(filterTerm.getEndDate());
                })
                .toList();

        Map<String, String> cellDisplayMap = new HashMap<>();
        Map<Integer, Map<Integer, LessonRecord>> recordsBySessionAndStudent = new HashMap<>();

        for (LessonSession ls : journalSessions) {
            Integer lsId = ls.getId();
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

                if (rec != null && !isSummaryCol) {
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

            String avgFormatted = totalWeight > 0
                    ? String.format(Locale.US, "%.1f", weightedSum / totalWeight)
                    : "—";
            int attPct = totalMarked > 0
                    ? (int) Math.round((presentCount * 100.0) / totalMarked)
                    : 100;

            studentWeightedAvgMap.put(stId, avgFormatted);
            studentAttendancePctMap.put(stId, attPct);
        }

        long conductedCount = journalSessions.stream().filter(LessonSession::isConducted).count();
        long plannedCount = journalSessions.stream().filter(LessonSession::isPlanned).count();

        int visibleIndividualNoticeCount = (selectedEnrollment.isGroupEnrollment()
                && selectedEnrollment.getStudyGroup() != null
                && Objects.equals(selectedEnrollment.getStudyGroup().getId(), loadedGroup.getId()))
                ? individualStudents.size()
                : 0;

        return new CuratorGradebookViewDto(
                wholeClassEnrollments,
                subgroupEnrollments,
                individualEnrollments,
                allEnrollments,
                subgroupShortLabelMap,
                selectedEnrollment,
                previousEnrollment,
                nextEnrollment,
                ownSubject,
                activeYear,
                terms,
                selectedTerm,
                lessonTypeByCode,
                rosterStudents,
                journalSessions,
                cellDisplayMap,
                studentWeightedAvgMap,
                studentAttendancePctMap,
                conductedCount,
                plannedCount,
                isElementaryNus,
                visibleIndividualNoticeCount
        );
    }

    /**
     * Виділяє стислу назву підгрупи без дублювання назви класу та назви предмета
     * (наприклад, із "7-А — Англійська мова (Підгрупа 1)" повертає "Підгрупа 1").
     */
    private String extractSubgroupShortLabel(Enrollment enrollment, String mainGroupName) {
        if (enrollment == null || enrollment.getStudyGroup() == null || enrollment.getStudyGroup().getName() == null) {
            return "Підгрупа";
        }
        String raw = enrollment.getStudyGroup().getName().trim();
        String cleaned = raw;

        if (mainGroupName != null && !mainGroupName.isBlank()) {
            String prefixRegex = "^" + Pattern.quote(mainGroupName.trim()) + "\\s*[—–\\-:]?\\s*";
            cleaned = cleaned.replaceFirst(prefixRegex, "").trim();
        }

        Matcher parenMatcher = TRAILING_PARENS_PATTERN.matcher(cleaned);
        if (parenMatcher.find()) {
            String insideParens = parenMatcher.group(1).trim();
            if (!insideParens.isEmpty()) {
                return insideParens;
            }
        }

        String subjectName = (enrollment.getSubject() != null && enrollment.getSubject().getName() != null)
                ? enrollment.getSubject().getName().trim()
                : "";
        if (!subjectName.isEmpty()) {
            String subjectPrefixRegex = "(?iu)^" + Pattern.quote(subjectName) + "\\s*[—–\\-:]?\\s*";
            String withoutSubject = cleaned.replaceFirst(subjectPrefixRegex, "").trim();
            if (!withoutSubject.isEmpty()) {
                return withoutSubject;
            }
        }

        return !cleaned.isEmpty() ? cleaned : raw;
    }

    private AcademicTerm resolveSelectedTerm(List<AcademicTerm> terms, Integer requestedTermId) {
        if (terms == null || terms.isEmpty()) {
            return null;
        }
        if (requestedTermId != null) {
            return terms.stream()
                    .filter(t -> Objects.equals(t.getId(), requestedTermId))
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

    private List<User> resolveRosterForEnrollment(Enrollment enrollment, StudyGroup loadedMainGroup) {
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup targetGroup = Objects.equals(enrollment.getStudyGroup().getId(), loadedMainGroup.getId())
                    ? loadedMainGroup
                    : groupRepo.findByIdWithStudents(enrollment.getStudyGroup().getId())
                            .orElse(enrollment.getStudyGroup());
            List<User> onsite = new ArrayList<>(targetGroup.getOnsiteStudents());
            onsite.sort(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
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
        String comment = rec.getTeacherComment() != null
                ? rec.getTeacherComment().trim().toUpperCase(Locale.ROOT)
                : "";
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
}