package com.musicschool.diary.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.entity.StudentReportCard;
import com.musicschool.diary.entity.StudentReportCardItem;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.StudyGroupStudent;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;
import com.musicschool.diary.repository.StudentReportCardRepository;
import com.musicschool.diary.repository.StudyGroupRepository;

@Service
public class ReportCardService {

    private static final Set<String> NUS_GRADES = Set.of("В", "Д", "С", "П");
    private static final Set<String> SUMMARY_STATUSES = Set.of("Н/А", "ЗВ", "ЗАР");

    private final StudentReportCardRepository reportCardRepo;
    private final StudyGroupRepository groupRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final LessonSessionRepository sessionRepo;
    private final SchoolLessonTypeRepository lessonTypeRepo;
    private final ClassManagementService classManagementService;

    public ReportCardService(
            StudentReportCardRepository reportCardRepo,
            StudyGroupRepository groupRepo,
            EnrollmentRepository enrollmentRepo,
            LessonSessionRepository sessionRepo,
            SchoolLessonTypeRepository lessonTypeRepo,
            ClassManagementService classManagementService) {
        this.reportCardRepo = reportCardRepo;
        this.groupRepo = groupRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.sessionRepo = sessionRepo;
        this.lessonTypeRepo = lessonTypeRepo;
        this.classManagementService = classManagementService;
    }

    public static class SubjectColumn {
        private final Integer subjectId;
        private final String subjectName;
        private final int journalOrder;
        private final String teachersLabel;
        private final Integer primaryEnrollmentId;

        public SubjectColumn(Integer subjectId, String subjectName, int journalOrder, String teachersLabel, Integer primaryEnrollmentId) {
            this.subjectId = subjectId;
            this.subjectName = subjectName;
            this.journalOrder = journalOrder;
            this.teachersLabel = teachersLabel;
            this.primaryEnrollmentId = primaryEnrollmentId;
        }

        public Integer getSubjectId() { return subjectId; }
        public String getSubjectName() { return subjectName; }
        public int getJournalOrder() { return journalOrder; }
        public String getTeachersLabel() { return teachersLabel; }
        public String getTeacherName() { return teachersLabel; }
        public Integer getPrimaryEnrollmentId() { return primaryEnrollmentId; }
        public Integer getEnrollmentId() { return primaryEnrollmentId; }
    }

    public static class MatrixCell {
        private final String grade;
        private final boolean enrolled;
        private final boolean missing;
        private final String teacherName;
        private final Integer enrollmentId;

        public MatrixCell(String grade, boolean enrolled, boolean missing, String teacherName, Integer enrollmentId) {
            this.grade = grade;
            this.enrolled = enrolled;
            this.missing = missing;
            this.teacherName = teacherName;
            this.enrollmentId = enrollmentId;
        }

        public String getGrade() { return grade; }
        public boolean isEnrolled() { return enrolled; }
        public boolean isMissing() { return missing; }
        public String getTeacherName() { return teacherName; }
        public Integer getEnrollmentId() { return enrollmentId; }
    }

    public static class StudentSummaryRow {
        private final User student;
        private final String studyMode;
        private final StudentReportCard reportCard;
        private final Map<Integer, MatrixCell> cellsBySubjectId;
        private final int missingCount;
        private final String averageGrade;
        private final Double averageScore;

        public StudentSummaryRow(
                User student,
                String studyMode,
                StudentReportCard reportCard,
                Map<Integer, MatrixCell> cellsBySubjectId,
                int missingCount,
                String averageGrade,
                Double averageScore) {
            this.student = student;
            this.studyMode = studyMode;
            this.reportCard = reportCard;
            this.cellsBySubjectId = cellsBySubjectId;
            this.missingCount = missingCount;
            this.averageGrade = averageGrade;
            this.averageScore = averageScore;
        }

        public User getStudent() { return student; }
        public Integer getStudentId() { return student != null ? student.getId() : null; }
        public String getStudentName() { return student != null ? student.getFullName() : ""; }
        public String getStudyMode() { return studyMode; }
        public boolean isIndividualStudy() { return "INDIVIDUAL".equalsIgnoreCase(studyMode); }
        public StudentReportCard getReportCard() { return reportCard; }
        public Integer getReportCardId() { return reportCard != null ? reportCard.getId() : null; }
        public String getReportCardStatus() { return reportCard != null ? reportCard.getStatus() : null; }
        public int getMissedTotal() { return reportCard != null ? reportCard.getMissedTotal() : 0; }
        public int getMissedIllness() { return reportCard != null ? reportCard.getMissedIllness() : 0; }
        public String getCouncilDecision() { return reportCard != null ? reportCard.getCouncilDecision() : null; }
        public String getProtocolNumber() { return reportCard != null ? reportCard.getProtocolNumber() : null; }
        public LocalDate getProtocolDate() { return reportCard != null ? reportCard.getProtocolDate() : null; }
        public Map<Integer, MatrixCell> getCellsBySubjectId() { return cellsBySubjectId; }

        public Map<Integer, String> getGradesBySubject() {
            if (cellsBySubjectId == null || cellsBySubjectId.isEmpty()) {
                return Collections.emptyMap();
            }
            Map<Integer, String> grades = new LinkedHashMap<>();
            for (Map.Entry<Integer, MatrixCell> entry : cellsBySubjectId.entrySet()) {
                MatrixCell cell = entry.getValue();
                if (cell != null && cell.getGrade() != null && !cell.getGrade().isBlank()) {
                    grades.put(entry.getKey(), cell.getGrade());
                }
            }
            return grades;
        }

        public Set<Integer> getEnrolledSubjectIds() {
            if (cellsBySubjectId == null || cellsBySubjectId.isEmpty()) {
                return Collections.emptySet();
            }
            Set<Integer> enrolledIds = new LinkedHashSet<>();
            for (Map.Entry<Integer, MatrixCell> entry : cellsBySubjectId.entrySet()) {
                MatrixCell cell = entry.getValue();
                if (cell != null && cell.isEnrolled()) {
                    enrolledIds.add(entry.getKey());
                }
            }
            return enrolledIds;
        }

        public int getMissingCount() { return missingCount; }
        public String getAverageGrade() { return averageGrade; }
        public Double getAverageScore() { return averageScore; }
    }

    public static class ClassSummaryOverview {
        private final List<SubjectColumn> subjectColumns;
        private final List<StudentSummaryRow> studentRows;
        private final int totalMissingGrades;
        private final int publishedCardsCount;

        public ClassSummaryOverview(
                List<SubjectColumn> subjectColumns,
                List<StudentSummaryRow> studentRows,
                int totalMissingGrades,
                int publishedCardsCount) {
            this.subjectColumns = subjectColumns;
            this.studentRows = studentRows;
            this.totalMissingGrades = totalMissingGrades;
            this.publishedCardsCount = publishedCardsCount;
        }

        public List<SubjectColumn> getSubjectColumns() { return subjectColumns; }
        public List<StudentSummaryRow> getStudentRows() { return studentRows; }
        public int getTotalMissingGrades() { return totalMissingGrades; }
        public int getPublishedCardsCount() { return publishedCardsCount; }
    }

    private static class ExtractedGrades {
        String term1Grade;
        String term2Grade;
        String annualGrade;
        String adjustedGrade;

        String resolveFinal(String periodType) {
            if (adjustedGrade != null && !adjustedGrade.isBlank()) {
                return adjustedGrade;
            }
            if ("TERM_1".equalsIgnoreCase(periodType)) {
                return term1Grade;
            }
            if ("TERM_2".equalsIgnoreCase(periodType)) {
                return term2Grade;
            }
            return annualGrade;
        }
    }

    @Transactional
    public List<StudentReportCard> syncReportCardsForGroup(StudyGroup group, AcademicYear year, String periodType) {
        if (group == null || year == null) {
            return Collections.emptyList();
        }
        String normalizedPeriod = normalizePeriodType(periodType);
        School school = group.getSchool();
        Map<String, SchoolLessonType> lessonTypeMap = buildLessonTypeMap(school);

        List<StudyGroupStudent> roster = getSortedRoster(group);
        List<StudentReportCard> existingCards = reportCardRepo.findByGroupYearAndPeriodWithDetails(
                group.getId(), year.getId(), normalizedPeriod);
        Map<Integer, StudentReportCard> existingByStudentId = existingCards.stream()
                .collect(Collectors.toMap(rc -> rc.getStudent().getId(), rc -> rc, (a, b) -> a));

        List<StudentReportCard> savedCards = new ArrayList<>();

        for (StudyGroupStudent sgs : roster) {
            User student = sgs.getStudent();
            if (student == null) {
                continue;
            }

            StudentReportCard card = existingByStudentId.get(student.getId());
            if (card == null) {
                card = new StudentReportCard();
                card.setSchool(school);
                card.setStudyGroup(group);
                card.setStudent(student);
                card.setAcademicYear(year);
                card.setPeriodType(normalizedPeriod);
                card.setStatus("DRAFT");
            }

            List<Enrollment> enrollments = classManagementService.getStudentReportCardEnrollments(
                    student.getId(), group.getId());

            int missedTotal = 0;
            int missedIllness = 0;

            Map<Integer, StudentReportCardItem> existingItemsBySubject = card.getItems().stream()
                    .collect(Collectors.toMap(item -> item.getSubject().getId(), item -> item, (a, b) -> a));

            List<StudentReportCardItem> updatedItems = new ArrayList<>();
            Set<Integer> processedSubjectIds = new LinkedHashSet<>();

            for (Enrollment enr : enrollments) {
                Subject subj = enr.getSubject();
                if (subj == null || !processedSubjectIds.add(subj.getId())) {
                    continue;
                }

                List<LessonSession> sessions = sessionRepo.findByEnrollmentIdWithRecordsAsc(enr.getId());
                ExtractedGrades extracted = extractSummaryGradesForStudent(
                        sessions, student.getId(), year, lessonTypeMap);

                int[] absences = countStudentAbsences(sessions, student.getId(), year, normalizedPeriod, lessonTypeMap);
                missedTotal += absences[0];
                missedIllness += absences[1];

                StudentReportCardItem item = existingItemsBySubject.get(subj.getId());
                if (item == null) {
                    item = new StudentReportCardItem();
                    item.setReportCard(card);
                    item.setSubject(subj);
                }
                item.setSubjectName(subj.getName());
                item.setTeacherName(enr.getTeacherDisplayName());
                item.setJournalOrder(enr.getJournalOrder());
                item.setTerm1Grade(extracted.term1Grade);
                item.setTerm2Grade(extracted.term2Grade);
                item.setAnnualGrade(extracted.annualGrade);
                item.setAdjustedGrade(extracted.adjustedGrade);
                item.setFinalGrade(extracted.resolveFinal(normalizedPeriod));
                updatedItems.add(item);
            }

            card.getItems().clear();
            card.getItems().addAll(updatedItems);
            card.setMissedTotal(missedTotal);
            card.setMissedIllness(missedIllness);

            savedCards.add(reportCardRepo.save(card));
        }

        return savedCards;
    }

    @Transactional(readOnly = true)
    public ClassSummaryOverview buildClassSummaryOverview(StudyGroup group, AcademicYear year, String periodType) {
        if (group == null || year == null) {
            return new ClassSummaryOverview(Collections.emptyList(), Collections.emptyList(), 0, 0);
        }
        String normalizedPeriod = normalizePeriodType(periodType);
        School school = group.getSchool();
        Map<String, SchoolLessonType> lessonTypeMap = buildLessonTypeMap(school);

        List<StudyGroupStudent> roster = getSortedRoster(group);
        List<StudentReportCard> cards = reportCardRepo.findByGroupYearAndPeriodWithDetails(
                group.getId(), year.getId(), normalizedPeriod);
        Map<Integer, StudentReportCard> cardByStudentId = cards.stream()
                .collect(Collectors.toMap(rc -> rc.getStudent().getId(), rc -> rc, (a, b) -> a));

        Map<Integer, List<Enrollment>> studentEnrollmentsMap = new LinkedHashMap<>();
        Map<Integer, Subject> subjectById = new LinkedHashMap<>();
        Map<Integer, Integer> minOrderBySubject = new LinkedHashMap<>();
        Map<Integer, Set<String>> teachersBySubject = new LinkedHashMap<>();
        Map<Integer, Integer> primaryEnrollmentBySubject = new LinkedHashMap<>();

        List<Enrollment> groupEnrollments = new ArrayList<>(enrollmentRepo.findByStudyGroupIdOrderByJournalOrderAscIdAsc(group.getId()));
        List<StudyGroup> subgroups = groupRepo.findByParentGroupIdOrderByNameAsc(group.getId());
        for (StudyGroup sub : subgroups) {
            groupEnrollments.addAll(enrollmentRepo.findByStudyGroupIdOrderByJournalOrderAscIdAsc(sub.getId()));
        }
        for (Enrollment enr : groupEnrollments) {
            registerSubjectMetadata(enr, subjectById, minOrderBySubject, teachersBySubject, primaryEnrollmentBySubject);
        }

        for (StudyGroupStudent sgs : roster) {
            User student = sgs.getStudent();
            if (student == null) {
                continue;
            }
            List<Enrollment> enrs = classManagementService.getStudentReportCardEnrollments(student.getId(), group.getId());
            studentEnrollmentsMap.put(student.getId(), enrs);
            for (Enrollment enr : enrs) {
                registerSubjectMetadata(enr, subjectById, minOrderBySubject, teachersBySubject, primaryEnrollmentBySubject);
            }
        }

        List<SubjectColumn> subjectColumns = subjectById.values().stream()
                .sorted(Comparator
                        .comparingInt((Subject s) -> minOrderBySubject.getOrDefault(s.getId(), 100))
                        .thenComparing(Subject::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(s -> new SubjectColumn(
                        s.getId(),
                        s.getName(),
                        minOrderBySubject.getOrDefault(s.getId(), 100),
                        String.join(", ", teachersBySubject.getOrDefault(s.getId(), Collections.emptySet())),
                        primaryEnrollmentBySubject.get(s.getId())
                ))
                .collect(Collectors.toList());

        List<StudentSummaryRow> studentRows = new ArrayList<>();
        int totalMissingGrades = 0;
        int publishedCardsCount = 0;

        for (StudyGroupStudent sgs : roster) {
            User student = sgs.getStudent();
            if (student == null) {
                continue;
            }
            StudentReportCard card = cardByStudentId.get(student.getId());
            if (card != null && card.isPublished()) {
                publishedCardsCount++;
            }

            List<Enrollment> enrs = studentEnrollmentsMap.getOrDefault(student.getId(), Collections.emptyList());
            Map<Integer, Enrollment> enrollmentBySubjectId = new LinkedHashMap<>();
            for (Enrollment e : enrs) {
                if (e.getSubject() != null && !enrollmentBySubjectId.containsKey(e.getSubject().getId())) {
                    enrollmentBySubjectId.put(e.getSubject().getId(), e);
                }
            }

            Map<Integer, StudentReportCardItem> itemBySubjectId = (card != null)
                    ? card.getItems().stream().collect(Collectors.toMap(i -> i.getSubject().getId(), i -> i, (a, b) -> a))
                    : Collections.emptyMap();

            Map<Integer, MatrixCell> cells = new LinkedHashMap<>();
            int studentMissing = 0;
            double numericSum = 0.0;
            int numericCount = 0;

            for (SubjectColumn col : subjectColumns) {
                Enrollment enr = enrollmentBySubjectId.get(col.getSubjectId());
                if (enr == null) {
                    cells.put(col.getSubjectId(), new MatrixCell(null, false, false, null, null));
                    continue;
                }

                String gradeVal = null;
                StudentReportCardItem savedItem = itemBySubjectId.get(col.getSubjectId());
                if (savedItem != null) {
                    gradeVal = savedItem.getEffectiveDisplayGrade(normalizedPeriod);
                } else {
                    List<LessonSession> sessions = sessionRepo.findByEnrollmentIdWithRecordsAsc(enr.getId());
                    ExtractedGrades extracted = extractSummaryGradesForStudent(
                            sessions, student.getId(), year, lessonTypeMap);
                    gradeVal = extracted.resolveFinal(normalizedPeriod);
                }

                boolean isMissing = (gradeVal == null || gradeVal.isBlank());
                if (isMissing) {
                    studentMissing++;
                    totalMissingGrades++;
                } else {
                    try {
                        int g = Integer.parseInt(gradeVal.trim());
                        if (g > 0) {
                            numericSum += g;
                            numericCount++;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }

                cells.put(col.getSubjectId(), new MatrixCell(
                        gradeVal,
                        true,
                        isMissing,
                        enr.getTeacherDisplayName(),
                        enr.getId()
                ));
            }

            Double avgScore = numericCount > 0 ? (numericSum / numericCount) : null;
            String avgDisplay = avgScore != null
                    ? String.format(Locale.US, "%.1f", avgScore)
                    : "—";

            studentRows.add(new StudentSummaryRow(
                    student,
                    sgs.getStudyMode() != null ? sgs.getStudyMode().name() : "ONSITE",
                    card,
                    cells,
                    studentMissing,
                    avgDisplay,
                    avgScore
            ));
        }

        return new ClassSummaryOverview(subjectColumns, studentRows, totalMissingGrades, publishedCardsCount);
    }

    private void registerSubjectMetadata(
            Enrollment enr,
            Map<Integer, Subject> subjectById,
            Map<Integer, Integer> minOrderBySubject,
            Map<Integer, Set<String>> teachersBySubject,
            Map<Integer, Integer> primaryEnrollmentBySubject) {
        if (enr == null || enr.getSubject() == null) {
            return;
        }
        Subject subj = enr.getSubject();
        subjectById.putIfAbsent(subj.getId(), subj);
        int order = enr.getJournalOrder();
        minOrderBySubject.merge(subj.getId(), order, Math::min);
        primaryEnrollmentBySubject.putIfAbsent(subj.getId(), enr.getId());
        if (enr.getTeacherDisplayName() != null && !enr.getTeacherDisplayName().isBlank()) {
            teachersBySubject.computeIfAbsent(subj.getId(), k -> new LinkedHashSet<>())
                    .add(enr.getTeacherDisplayName());
        }
    }

    private ExtractedGrades extractSummaryGradesForStudent(
            List<LessonSession> sessions,
            Integer studentId,
            AcademicYear year,
            Map<String, SchoolLessonType> lessonTypeMap) {

        ExtractedGrades result = new ExtractedGrades();
        List<AcademicTerm> sortedTerms = getSortedTerms(year);
        AcademicTerm term1 = !sortedTerms.isEmpty() ? sortedTerms.get(0) : null;
        AcademicTerm term2 = sortedTerms.size() > 1 ? sortedTerms.get(1) : null;

        for (LessonSession session : sessions) {
            if (session.getLessonDate() == null) {
                continue;
            }
            LocalDate lessonDate = session.getLessonDate().toLocalDate();
            if (!isDateInAcademicYear(lessonDate, year)) {
                continue;
            }

            SchoolLessonType lt = session.getLessonType() != null
                    ? lessonTypeMap.get(session.getLessonType())
                    : null;
            if (lt == null || !Boolean.TRUE.equals(lt.getIsSummary())) {
                continue;
            }

            String val = findStudentValueInSession(session, studentId);
            if (val == null || val.isBlank()) {
                continue;
            }

            String codeUpper = lt.getCode() != null ? lt.getCode().toUpperCase(Locale.ROOT) : "";
            String nameLower = lt.getName() != null ? lt.getName().toLowerCase(Locale.ROOT) : "";

            if (codeUpper.contains("ADJUST") || nameLower.contains("скориг")) {
                result.adjustedGrade = val;
            } else if (codeUpper.contains("ANNUAL") || nameLower.contains("річн")) {
                result.annualGrade = val;
            } else if (codeUpper.contains("SEMEST") || nameLower.contains("семестр")) {
                if (isDateInTerm(lessonDate, term1)) {
                    result.term1Grade = val;
                } else if (isDateInTerm(lessonDate, term2)) {
                    result.term2Grade = val;
                } else if (term2 != null && term2.getStartDate() != null && !lessonDate.isBefore(term2.getStartDate())) {
                    result.term2Grade = val;
                } else {
                    result.term1Grade = val;
                }
            }
        }
        return result;
    }

    private int[] countStudentAbsences(
            List<LessonSession> sessions,
            Integer studentId,
            AcademicYear year,
            String periodType,
            Map<String, SchoolLessonType> lessonTypeMap) {

        int totalMissed = 0;
        int illnessMissed = 0;
        List<AcademicTerm> sortedTerms = getSortedTerms(year);
        AcademicTerm targetTerm = null;
        if ("TERM_1".equalsIgnoreCase(periodType) && !sortedTerms.isEmpty()) {
            targetTerm = sortedTerms.get(0);
        } else if ("TERM_2".equalsIgnoreCase(periodType) && sortedTerms.size() > 1) {
            targetTerm = sortedTerms.get(1);
        }

        for (LessonSession session : sessions) {
            if (session.getLessonDate() == null) {
                continue;
            }
            SchoolLessonType lt = session.getLessonType() != null
                    ? lessonTypeMap.get(session.getLessonType())
                    : null;
            if (lt != null && Boolean.TRUE.equals(lt.getIsSummary())) {
                continue;
            }

            LocalDate lessonDate = session.getLessonDate().toLocalDate();
            if (!isDateInAcademicYear(lessonDate, year)) {
                continue;
            }
            if (targetTerm != null && !isDateInTerm(lessonDate, targetTerm)) {
                continue;
            }

            if (session.getRecords() == null) {
                continue;
            }
            for (LessonRecord rec : session.getRecords()) {
                if (rec.getStudent() != null && studentId.equals(rec.getStudent().getId())) {
                    if (Boolean.FALSE.equals(rec.getIsPresent())) {
                        totalMissed++;
                        String comment = rec.getTeacherComment() != null
                                ? rec.getTeacherComment().trim().toUpperCase(Locale.ROOT)
                                : "";
                        if ("ХВ".equals(comment)) {
                            illnessMissed++;
                        }
                    }
                    break;
                }
            }
        }

        return new int[]{totalMissed, illnessMissed};
    }

    private String findStudentValueInSession(LessonSession session, Integer studentId) {
        if (session.getRecords() == null) {
            return null;
        }
        for (LessonRecord rec : session.getRecords()) {
            if (rec.getStudent() != null && studentId.equals(rec.getStudent().getId())) {
                if (rec.getGrade() != null && rec.getGrade() > 0) {
                    return String.valueOf(rec.getGrade());
                }
                if (rec.getTeacherComment() != null) {
                    String comment = rec.getTeacherComment().trim().toUpperCase(Locale.ROOT);
                    if (NUS_GRADES.contains(comment) || SUMMARY_STATUSES.contains(comment)) {
                        return comment;
                    }
                }
                return null;
            }
        }
        return null;
    }

    private List<StudyGroupStudent> getSortedRoster(StudyGroup group) {
        if (group.getGroupStudents() == null) {
            return Collections.emptyList();
        }
        return group.getGroupStudents().stream()
                .filter(sgs -> sgs.getStudent() != null)
                .sorted(Comparator.comparing(
                        sgs -> sgs.getStudent().getFullName(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .collect(Collectors.toList());
    }

    private Map<String, SchoolLessonType> buildLessonTypeMap(School school) {
        if (school == null || school.getId() == null) {
            return Collections.emptyMap();
        }
        Map<String, SchoolLessonType> map = new LinkedHashMap<>();
        for (SchoolLessonType lt : lessonTypeRepo.findBySchoolIdOrderBySortOrderAscIdAsc(school.getId())) {
            if (lt.getCode() != null) {
                map.put(lt.getCode(), lt);
            }
        }
        return map;
    }

    private List<AcademicTerm> getSortedTerms(AcademicYear year) {
        if (year == null || year.getTerms() == null) {
            return Collections.emptyList();
        }
        return year.getTerms().stream()
                .sorted(Comparator.comparing(
                        AcademicTerm::getTermNumber,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    private boolean isDateInAcademicYear(LocalDate date, AcademicYear year) {
        if (year == null) {
            return true;
        }
        if (year.getStartDate() != null && date.isBefore(year.getStartDate())) {
            return false;
        }
        if (year.getEndDate() != null && date.isAfter(year.getEndDate())) {
            return false;
        }
        return true;
    }

    private boolean isDateInTerm(LocalDate date, AcademicTerm term) {
        if (term == null) {
            return false;
        }
        if (term.getStartDate() != null && date.isBefore(term.getStartDate())) {
            return false;
        }
        if (term.getEndDate() != null && date.isAfter(term.getEndDate())) {
            return false;
        }
        return true;
    }

    public String normalizePeriodType(String periodType) {
        if (periodType == null || periodType.isBlank()) {
            return "TERM_1";
        }
        String upper = periodType.trim().toUpperCase(Locale.ROOT);
        if ("TERM_1".equals(upper) || "TERM_2".equals(upper) || "ANNUAL".equals(upper)) {
            return upper;
        }
        return "TERM_1";
    }
}