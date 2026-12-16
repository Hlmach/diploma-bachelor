package com.musicschool.diary.controller;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.musicschool.diary.dto.ClassSaveRequestDTO;
import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.dto.SubgroupSplitRequestDTO;
import com.musicschool.diary.dto.SubjectStatsDTO;
import com.musicschool.diary.entity.AcademicBreak;
import com.musicschool.diary.entity.AcademicTerm;
import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.entity.BreakType;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolGroupType;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.entity.SchoolShift;
import com.musicschool.diary.entity.SchoolType;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AcademicBreakRepository;
import com.musicschool.diary.repository.AcademicYearRepository;
import com.musicschool.diary.repository.AuditLogRepository;
import com.musicschool.diary.repository.EnrollmentLessonTypeRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.SchoolBellRepository;
import com.musicschool.diary.repository.SchoolGroupTypeRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;
import com.musicschool.diary.repository.SchoolRepository;
import com.musicschool.diary.repository.SchoolShiftRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.AcademicCalendarService;
import com.musicschool.diary.service.ClassManagementService;
import com.musicschool.diary.service.ScheduleNotificationPublisher;
import com.musicschool.diary.service.SchoolSettingsService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final Set<String> ALLOWED_TABS = Set.of(
            "analytics", "performance", "gradebooks", "users", "groups",
            "enrollments", "schedule", "substitutions", "subjects", "settings", "audit"
    );

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonSessionRepository lessonSessionRepository;
    private final LessonRecordRepository lessonRecordRepository;
    private final ParentStudentLinkRepository parentLinkRepository;
    private final TeacherSubstitutionRepository substitutionRepository;
    private final ScheduleSlotRepository scheduleSlotRepository;
    private final RabbitTemplate rabbitTemplate;
    private final AuditLogRepository auditLogRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolLessonTypeRepository lessonTypeRepository;
    private final SchoolGroupTypeRepository groupTypeRepository;
    private final EnrollmentLessonTypeRepository enrollmentLessonTypeRepository;
    private final SchoolBellRepository schoolBellRepository;
    private final SchoolShiftRepository schoolShiftRepository;
    private final SchoolSettingsService settingsService;
    private final ClassManagementService classManagementService;
    private final AcademicCalendarService academicCalendarService;
    private final AcademicYearRepository academicYearRepository;
    private final AcademicBreakRepository academicBreakRepository;
    private final ScheduleNotificationPublisher scheduleNotificationPublisher;

    public AdminController(UserRepository userRepository,
                           SubjectRepository subjectRepository,
                           StudyGroupRepository studyGroupRepository,
                           EnrollmentRepository enrollmentRepository,
                           LessonSessionRepository lessonSessionRepository,
                           LessonRecordRepository lessonRecordRepository,
                           ParentStudentLinkRepository parentLinkRepository,
                           TeacherSubstitutionRepository substitutionRepository,
                           ScheduleSlotRepository scheduleSlotRepository,
                           RabbitTemplate rabbitTemplate,
                           AuditLogRepository auditLogRepository,
                           SchoolRepository schoolRepository,
                           SchoolLessonTypeRepository lessonTypeRepository,
                           SchoolGroupTypeRepository groupTypeRepository,
                           EnrollmentLessonTypeRepository enrollmentLessonTypeRepository,
                           SchoolBellRepository schoolBellRepository,
                           SchoolShiftRepository schoolShiftRepository,
                           SchoolSettingsService settingsService,
                           ClassManagementService classManagementService,
                           AcademicCalendarService academicCalendarService,
                           AcademicYearRepository academicYearRepository,
                           AcademicBreakRepository academicBreakRepository,
                           ScheduleNotificationPublisher scheduleNotificationPublisher) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonSessionRepository = lessonSessionRepository;
        this.lessonRecordRepository = lessonRecordRepository;
        this.parentLinkRepository = parentLinkRepository;
        this.substitutionRepository = substitutionRepository;
        this.scheduleSlotRepository = scheduleSlotRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.auditLogRepository = auditLogRepository;
        this.schoolRepository = schoolRepository;
        this.lessonTypeRepository = lessonTypeRepository;
        this.groupTypeRepository = groupTypeRepository;
        this.enrollmentLessonTypeRepository = enrollmentLessonTypeRepository;
        this.schoolBellRepository = schoolBellRepository;
        this.schoolShiftRepository = schoolShiftRepository;
        this.settingsService = settingsService;
        this.classManagementService = classManagementService;
        this.academicCalendarService = academicCalendarService;
        this.academicYearRepository = academicYearRepository;
        this.academicBreakRepository = academicBreakRepository;
        this.scheduleNotificationPublisher = scheduleNotificationPublisher;
    }

    public static class DailyAttendancePoint {
        private final String dayShort;
        private final String dateLabel;
        private final boolean today;
        private final boolean future;
        private final boolean hasData;
        private final int attendancePct;
        private final int sessionsCount;
        private final int presentCount;
        private final int totalCount;

        public DailyAttendancePoint(String dayShort, String dateLabel, boolean today, boolean future,
                                    boolean hasData, int attendancePct, int sessionsCount,
                                    int presentCount, int totalCount) {
            this.dayShort = dayShort;
            this.dateLabel = dateLabel;
            this.today = today;
            this.future = future;
            this.hasData = hasData;
            this.attendancePct = attendancePct;
            this.sessionsCount = sessionsCount;
            this.presentCount = presentCount;
            this.totalCount = totalCount;
        }

        public String getDayShort() { return dayShort; }
        public String getDateLabel() { return dateLabel; }
        public boolean isToday() { return today; }
        public boolean isFuture() { return future; }
        public boolean isHasData() { return hasData; }
        public int getAttendancePct() { return attendancePct; }
        public int getSessionsCount() { return sessionsCount; }
        public int getPresentCount() { return presentCount; }
        public int getTotalCount() { return totalCount; }
    }

    public static class AbsentStudentAlert {
        private final Integer studentId;
        private final String studentName;
        private final String groupLabel;
        private final int missedCount;
        private final int totalCount;
        private final boolean fullDayAbsent;
        private final String missedSubjects;
        private final String contactInfo;

        public AbsentStudentAlert(Integer studentId, String studentName, String groupLabel,
                                  int missedCount, int totalCount, boolean fullDayAbsent,
                                  String missedSubjects, String contactInfo) {
            this.studentId = studentId;
            this.studentName = studentName;
            this.groupLabel = groupLabel;
            this.missedCount = missedCount;
            this.totalCount = totalCount;
            this.fullDayAbsent = fullDayAbsent;
            this.missedSubjects = missedSubjects;
            this.contactInfo = contactInfo;
        }

        public Integer getStudentId() { return studentId; }
        public String getStudentName() { return studentName; }
        public String getGroupLabel() { return groupLabel; }
        public int getMissedCount() { return missedCount; }
        public int getTotalCount() { return totalCount; }
        public boolean isFullDayAbsent() { return fullDayAbsent; }
        public String getMissedSubjects() { return missedSubjects; }
        public String getContactInfo() { return contactInfo; }
    }

    public static class GroupAttendanceStat {
        private final Integer groupId;
        private final String groupName;
        private final String curatorName;
        private final int studentsCount;
        private final int presentCount;
        private final int totalCount;
        private final int attendancePct;
        private final boolean hasData;

        public GroupAttendanceStat(Integer groupId, String groupName, String curatorName,
                                   int studentsCount, int presentCount, int totalCount,
                                   int attendancePct, boolean hasData) {
            this.groupId = groupId;
            this.groupName = groupName;
            this.curatorName = curatorName;
            this.studentsCount = studentsCount;
            this.presentCount = presentCount;
            this.totalCount = totalCount;
            this.attendancePct = attendancePct;
            this.hasData = hasData;
        }

        public Integer getGroupId() { return groupId; }
        public String getGroupName() { return groupName; }
        public String getCuratorName() { return curatorName; }
        public int getStudentsCount() { return studentsCount; }
        public int getPresentCount() { return presentCount; }
        public int getTotalCount() { return totalCount; }
        public int getAttendancePct() { return attendancePct; }
        public boolean isHasData() { return hasData; }
    }

    public static class WeeklyRiskStudent {
        private final String studentName;
        private final String groupLabel;
        private final int missedCount;
        private final int totalCount;
        private final int attendancePct;
        private final String contactInfo;

        public WeeklyRiskStudent(String studentName, String groupLabel, int missedCount,
                                 int totalCount, int attendancePct, String contactInfo) {
            this.studentName = studentName;
            this.groupLabel = groupLabel;
            this.missedCount = missedCount;
            this.totalCount = totalCount;
            this.attendancePct = attendancePct;
            this.contactInfo = contactInfo;
        }

        public String getStudentName() { return studentName; }
        public String getGroupLabel() { return groupLabel; }
        public int getMissedCount() { return missedCount; }
        public int getTotalCount() { return totalCount; }
        public int getAttendancePct() { return attendancePct; }
        public String getContactInfo() { return contactInfo; }
    }

    public static class GradebookAuditRow {
        private final Integer enrollmentId;
        private final Enrollment enrollment;
        private final String targetName;
        private final boolean groupEnrollment;
        private final String subjectName;
        private final String teacherName;
        private final int studentsCount;
        private final int sessionsCount;
        private final int filledTopicsCount;
        private final int filledHomeworkCount;
        private final int topicFillPct;
        private final int recordsCount;
        private final int gradedCount;
        private final String averageGrade;
        private final int attendancePct;
        private final LocalDate lastSessionDate;
        private final String lastSessionDateFormatted;
        private final String statusLabel;
        private final String statusColor;

        public GradebookAuditRow(Integer enrollmentId, Enrollment enrollment, String targetName,
                                 boolean groupEnrollment, String subjectName, String teacherName,
                                 int studentsCount, int sessionsCount, int filledTopicsCount,
                                 int filledHomeworkCount, int topicFillPct, int recordsCount,
                                 int gradedCount, String averageGrade, int attendancePct,
                                 LocalDate lastSessionDate, String lastSessionDateFormatted,
                                 String statusLabel, String statusColor) {
            this.enrollmentId = enrollmentId;
            this.enrollment = enrollment;
            this.targetName = targetName;
            this.groupEnrollment = groupEnrollment;
            this.subjectName = subjectName;
            this.teacherName = teacherName;
            this.studentsCount = studentsCount;
            this.sessionsCount = sessionsCount;
            this.filledTopicsCount = filledTopicsCount;
            this.filledHomeworkCount = filledHomeworkCount;
            this.topicFillPct = topicFillPct;
            this.recordsCount = recordsCount;
            this.gradedCount = gradedCount;
            this.averageGrade = averageGrade;
            this.attendancePct = attendancePct;
            this.lastSessionDate = lastSessionDate;
            this.lastSessionDateFormatted = lastSessionDateFormatted;
            this.statusLabel = statusLabel;
            this.statusColor = statusColor;
        }

        public Integer getEnrollmentId() { return enrollmentId; }
        public Enrollment getEnrollment() { return enrollment; }
        public String getTargetName() { return targetName; }
        public boolean isGroupEnrollment() { return groupEnrollment; }
        public String getSubjectName() { return subjectName; }
        public String getTeacherName() { return teacherName; }
        public int getStudentsCount() { return studentsCount; }
        public int getSessionsCount() { return sessionsCount; }
        public int getFilledTopicsCount() { return filledTopicsCount; }
        public int getFilledHomeworkCount() { return filledHomeworkCount; }
        public int getTopicFillPct() { return topicFillPct; }
        public int getRecordsCount() { return recordsCount; }
        public int getGradedCount() { return gradedCount; }
        public String getAverageGrade() { return averageGrade; }
        public int getAttendancePct() { return attendancePct; }
        public LocalDate getLastSessionDate() { return lastSessionDate; }
        public String getLastSessionDateFormatted() { return lastSessionDateFormatted; }
        public String getStatusLabel() { return statusLabel; }
        public String getStatusColor() { return statusColor; }
    }

    private School resolveSchool(HttpSession session) {
        if (session == null) return null;
        Object obj = session.getAttribute("user");
        if (obj instanceof User u) {
            if (u.getSchool() != null && u.getSchool().getId() != null) {
                return schoolRepository.findById(u.getSchool().getId()).orElse(null);
            }
            if (!settingsService.isMultiTenantMode()) {
                return settingsService.getPrimarySchool();
            }
        }
        return null;
    }

    private boolean isAdminSession(HttpSession session) {
        if (session == null) return false;
        Object obj = session.getAttribute("user");
        return (obj instanceof User u) && "ADMIN".equals(u.getRole());
    }

    private void sendAudit(School school, String message) {
        if (school != null && school.getId() != null) {
            rabbitTemplate.convertAndSend("admin-audit-queue", "SCHOOL:" + school.getId() + ":" + message);
        } else {
            rabbitTemplate.convertAndSend("admin-audit-queue", message);
        }
    }

    private List<SchoolShift> getOrInitSchoolShifts(School school) {
        List<SchoolShift> shifts = schoolShiftRepository.findBySchoolIdOrderBySortOrderAscIdAsc(school.getId());
        if (shifts.isEmpty()) {
            settingsService.getOrCreateDefaultShift(school);
            shifts = schoolShiftRepository.findBySchoolIdOrderBySortOrderAscIdAsc(school.getId());
        }
        return shifts;
    }

    private boolean hasTimeOverlap(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
        if (startA == null || endA == null || startB == null || endB == null) {
            return false;
        }
        return startA.isBefore(endB) && endA.isAfter(startB);
    }

    private boolean hasDateRangeOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
        LocalDate effectiveStartA = (startA != null) ? startA : LocalDate.MIN;
        LocalDate effectiveEndA = (endA != null) ? endA : LocalDate.MAX;
        LocalDate effectiveStartB = (startB != null) ? startB : LocalDate.MIN;
        LocalDate effectiveEndB = (endB != null) ? endB : LocalDate.MAX;
        return !effectiveStartA.isAfter(effectiveEndB) && !effectiveStartB.isAfter(effectiveEndA);
    }

    private Set<Integer> resolveEnrollmentStudentIds(Enrollment enrollment, Integer schoolId) {
        if (enrollment == null) {
            return Collections.emptySet();
        }
        if (enrollment.isGroupEnrollment() && enrollment.getStudyGroup() != null) {
            StudyGroup loadedGroup = studyGroupRepository
                    .findByIdAndSchoolIdWithStudents(enrollment.getStudyGroup().getId(), schoolId)
                    .orElse(enrollment.getStudyGroup());
            List<User> onsite = loadedGroup.getOnsiteStudents();
            if (onsite != null) {
                return onsite.stream()
                        .map(User::getId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
            }
            return Collections.emptySet();
        }
        if (enrollment.getStudent() != null && enrollment.getStudent().getId() != null) {
            return Set.of(enrollment.getStudent().getId());
        }
        return Collections.emptySet();
    }

    private String checkSlotConflict(School school,
                                     Enrollment targetEnrollment,
                                     DayOfWeek dayOfWeek,
                                     LocalTime startTime,
                                     LocalTime endTime,
                                     String normalizedParity,
                                     String normalizedRoom,
                                     LocalDate validFrom,
                                     LocalDate validTo,
                                     Integer excludeSlotId) {
        List<ScheduleSlot> daySlots = scheduleSlotRepository.findActiveSlotsOnDay(school.getId(), dayOfWeek, excludeSlotId);
        Set<Integer> targetStudentIds = resolveEnrollmentStudentIds(targetEnrollment, school.getId());

        for (ScheduleSlot existing : daySlots) {
            if (!hasTimeOverlap(startTime, endTime, existing.getStartTime(), existing.getEndTime())) {
                continue;
            }
            if (!existing.conflictsWithParity(normalizedParity)) {
                continue;
            }
            if (!hasDateRangeOverlap(validFrom, validTo, existing.getValidFrom(), existing.getValidTo())) {
                continue;
            }

            Enrollment otherEn = existing.getEnrollment();
            if (otherEn == null) {
                continue;
            }

            boolean sameTeacher = targetEnrollment.getTeacher() != null
                    && otherEn.getTeacher() != null
                    && Objects.equals(targetEnrollment.getTeacher().getId(), otherEn.getTeacher().getId());
            if (sameTeacher) {
                return "conflict_teacher";
            }

            boolean sameRoom = normalizedRoom != null
                    && existing.getRoom() != null
                    && normalizedRoom.equals(existing.getRoom().trim().toLowerCase());
            if (sameRoom) {
                return "conflict_room";
            }

            boolean sameGroup = targetEnrollment.isGroupEnrollment()
                    && otherEn.isGroupEnrollment()
                    && targetEnrollment.getStudyGroup() != null
                    && otherEn.getStudyGroup() != null
                    && Objects.equals(targetEnrollment.getStudyGroup().getId(), otherEn.getStudyGroup().getId());
            if (sameGroup) {
                return "conflict_group";
            }

            if (!targetStudentIds.isEmpty()) {
                Set<Integer> otherStudentIds = resolveEnrollmentStudentIds(otherEn, school.getId());
                for (Integer stId : targetStudentIds) {
                    if (otherStudentIds.contains(stId)) {
                        return "conflict_student";
                    }
                }
            }
        }

        return null;
    }

    private String resolveStudentContact(Integer studentId, User student,
                                         Map<Integer, Integer> studentParentMap,
                                         Map<Integer, User> userByIdMap) {
        Integer parentId = studentParentMap.get(studentId);
        if (parentId != null) {
            User parent = userByIdMap.get(parentId);
            if (parent != null) {
                if (parent.getPhoneNumber() != null && !parent.getPhoneNumber().isBlank()) {
                    return parent.getPhoneNumber() + " (" + parent.getFullName() + ")";
                }
                return parent.getFullName() + " (телефон не вказано)";
            }
        }
        if (student != null && student.getPhoneNumber() != null && !student.getPhoneNumber().isBlank()) {
            return student.getPhoneNumber() + " (учень)";
        }
        return "Контакт не вказано";
    }

    private List<SchoolLessonType> getSortedLessonTypes(Integer schoolId) {
        return lessonTypeRepository.findAll().stream()
                .filter(lt -> lt.getSchool() != null && schoolId.equals(lt.getSchool().getId()))
                .sorted(Comparator
                        .comparing(SchoolLessonType::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SchoolLessonType::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    private List<SchoolGroupType> getSortedGroupTypes(Integer schoolId) {
        return groupTypeRepository.findAll().stream()
                .filter(gt -> gt.getSchool() != null && schoolId.equals(gt.getSchool().getId()))
                .sorted(Comparator
                        .comparing(SchoolGroupType::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SchoolGroupType::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    // ==================== API КОНСТРУКТОРА КЛАСІВ ТА ПІДГРУП ====================

    @GetMapping("/api/classes/{id}")
    @ResponseBody
    public ResponseEntity<?> getClassDetailsApi(@PathVariable Integer id, HttpSession session) {
        if (!isAdminSession(session)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Сесія завершена"));
        }
        School school = resolveSchool(session);
        if (school == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Заклад не визначено"));
        }
        try {
            return ResponseEntity.ok(classManagementService.getClassDetails(school, id));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/api/classes/save")
    @ResponseBody
    public ResponseEntity<?> saveClassConstructorApi(@RequestBody ClassSaveRequestDTO request, HttpSession session) {
        if (!isAdminSession(session)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Сесія завершена"));
        }
        School school = resolveSchool(session);
        if (school == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Заклад не визначено"));
        }
        boolean isNew = (request != null && request.getGroupId() == null);
        try {
            StudyGroup saved = classManagementService.saveClassWithCurriculumAndStudents(school, request);
            String action = isNew ? "Створено клас/групу через конструктор" : "Оновлено клас/групу через конструктор";
            sendAudit(school, String.format("%s: %s (%s, дисциплін: %d, учнів: %d)",
                    action,
                    saved.getName(),
                    saved.getAcademicYear(),
                    request.getSubjects() != null ? request.getSubjects().size() : 0,
                    request.getStudents() != null ? request.getStudents().size() : 0));

            return ResponseEntity.ok(Map.of(
                    "status", "ok",
                    "groupId", saved.getId(),
                    "name", saved.getName()
            ));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/api/classes/{id}/subgroups")
    @ResponseBody
    public ResponseEntity<?> saveSubgroupsApi(@PathVariable Integer id,
                                              @RequestBody SubgroupSplitRequestDTO request,
                                              HttpSession session) {
        if (!isAdminSession(session)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Сесія завершена"));
        }
        School school = resolveSchool(session);
        if (school == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Заклад не визначено"));
        }
        try {
            request.setParentGroupId(id);
            classManagementService.splitSubjectIntoSubgroups(school, request);
            sendAudit(school, "Налаштовано поділ на підгрупи для класу #" + id + " (дисципліна #" + request.getSubjectId() + ").");
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/api/classes/{id}/subgroups/copy")
    @ResponseBody
    public ResponseEntity<?> copySubgroupsApi(@PathVariable Integer id,
                                              @RequestParam Integer sourceSubjectId,
                                              @RequestParam Integer targetSubjectId,
                                              HttpSession session) {
        if (!isAdminSession(session)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Сесія завершена"));
        }
        School school = resolveSchool(session);
        if (school == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Заклад не визначено"));
        }
        try {
            classManagementService.copySubgroupSplitFromSubject(school, id, sourceSubjectId, targetSubjectId);
            sendAudit(school, "Скопійовано поділ підгруп у класі #" + id + " (з предмета #" + sourceSubjectId + " на #" + targetSubjectId + ").");
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // ==================== ДАШБОРД ТА ВКЛАДКИ ====================

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) String roleFilter,
            @RequestParam(required = false) String userSearch,
            @RequestParam(defaultValue = "id") String sort,
            @RequestParam(defaultValue = "asc") String dir,

            @RequestParam(required = false) String enSearch,
            @RequestParam(required = false) Integer enStudentId,
            @RequestParam(required = false) Integer enGroupId,
            @RequestParam(required = false) Integer enTeacherId,
            @RequestParam(required = false) Integer enSubjectId,
            @RequestParam(defaultValue = "id") String enSort,
            @RequestParam(defaultValue = "desc") String enDir,

            @RequestParam(required = false) String perfSearch,
            @RequestParam(defaultValue = "student") String perfSort,
            @RequestParam(defaultValue = "asc") String perfDir,

            @RequestParam(required = false) String gbSearch,
            @RequestParam(required = false) Integer gbGroupId,
            @RequestParam(required = false) Integer gbTeacherId,
            @RequestParam(required = false) Integer gbSubjectId,
            @RequestParam(required = false) Integer gbTermId,

            @RequestParam(required = false) LocalDate scheduleDate,

            @RequestParam(defaultValue = "analytics") String activeTab,
            HttpServletRequest request,
            HttpSession session,
            Model model) {

        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        String safeTab = ALLOWED_TABS.contains(activeTab) ? activeTab : "analytics";
        LocalDate today = LocalDate.now();

        populateCommonShellData(school, admin, today, safeTab, model);

        switch (safeTab) {
            case "analytics" -> loadAnalyticsTab(school, today, model);
            case "performance" -> loadPerformanceTab(school, perfSearch, perfSort, perfDir, model);
            case "gradebooks" -> loadGradebooksTab(school, gbSearch, gbGroupId, gbTeacherId, gbSubjectId, gbTermId, model);
            case "users" -> loadUsersTab(school.getId(), roleFilter, userSearch, sort, dir, model);
            case "groups" -> loadGroupsTab(school, model);
            case "enrollments" -> loadEnrollmentsTab(school.getId(), enSearch, enStudentId, enGroupId, enTeacherId, enSubjectId, enSort, enDir, model);
            case "schedule" -> loadScheduleTab(school, today, scheduleDate, model);
            case "substitutions" -> loadSubstitutionsTab(school.getId(), model);
            case "subjects" -> model.addAttribute("subjects", subjectRepository.findBySchoolIdOrderByNameAsc(school.getId()));
            case "settings" -> loadSettingsTab(school, today, model);
            case "audit" -> model.addAttribute("auditLogs", auditLogRepository.findBySchoolIdOrderByCreatedAtDesc(school.getId()));
        }

        if ("true".equalsIgnoreCase(request.getHeader("HX-Request"))) {
            return "admin/fragments/tabs/" + safeTab + " :: content";
        }

        return "admin-dashboard";
    }

    private void populateCommonShellData(School school, User admin, LocalDate today, String safeTab, Model model) {
        Integer schoolId = school.getId();
        List<User> allSchoolUsers = userRepository.findBySchoolId(schoolId);
        List<Subject> schoolSubjects = subjectRepository.findBySchoolIdOrderByNameAsc(schoolId);
        List<ScheduleSlot> activeSlots = scheduleSlotRepository.findAllActiveBySchoolIdWithDetails(schoolId);

        long activeSubsToday = substitutionRepository.findAll().stream()
                .filter(sub -> (sub.getSchool() != null && schoolId.equals(sub.getSchool().getId()))
                        || (sub.getEnrollment() != null && sub.getEnrollment().getSchool() != null && schoolId.equals(sub.getEnrollment().getSchool().getId())))
                .filter(sub -> sub.getStartDate() != null && !sub.getStartDate().isAfter(today)
                        && (sub.getEndDate() == null || !sub.getEndDate().isBefore(today)))
                .count();

        model.addAttribute("adminName", admin.getFullName());
        model.addAttribute("school", school);
        model.addAttribute("activeTab", safeTab);
        model.addAttribute("todayIsoDate", today.toString());
        model.addAttribute("todayDateFormatted", today.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")));
        model.addAttribute("isCurrentNumeratorWeek", school.isNumeratorWeek(today));

        model.addAttribute("totalUsers", allSchoolUsers.size());
        model.addAttribute("totalGroups", studyGroupRepository.countBySchoolId(schoolId));
        model.addAttribute("totalSubjects", schoolSubjects.size());
        model.addAttribute("totalEnrollments", enrollmentRepository.countBySchoolId(schoolId));
        model.addAttribute("totalScheduleSlots", activeSlots.size());
        model.addAttribute("activeSubstitutionsTodayCount", activeSubsToday);
    }

    private void loadGradebooksTab(School school, String gbSearch, Integer gbGroupId,
                                   Integer gbTeacherId, Integer gbSubjectId, Integer gbTermId, Model model) {
        Integer schoolId = school.getId();

        List<AcademicTerm> terms = new ArrayList<>();
        academicYearRepository.findActiveWithTerms(schoolId).ifPresent(year -> {
            if (year.getTerms() != null) {
                terms.addAll(year.getTerms());
                terms.sort(Comparator.comparing(AcademicTerm::getTermNumber, Comparator.nullsLast(Comparator.naturalOrder())));
            }
        });

        AcademicTerm selectedTerm = null;
        if (gbTermId != null) {
            for (AcademicTerm t : terms) {
                if (Objects.equals(t.getId(), gbTermId)) {
                    selectedTerm = t;
                    break;
                }
            }
        }

        List<Enrollment> allEnrollments = enrollmentRepository.findBySchoolId(schoolId);
        List<StudyGroup> activeGroups = studyGroupRepository.findBySchoolIdAndIsActiveTrueOrderByNameAsc(schoolId);

        Map<Integer, Integer> groupSizeMap = new HashMap<>();
        for (StudyGroup g : activeGroups) {
            StudyGroup loaded = studyGroupRepository.findByIdAndSchoolIdWithStudents(g.getId(), schoolId).orElse(g);
            int size = (loaded.getOnsiteStudents() != null) ? loaded.getOnsiteStudents().size() : 0;
            groupSizeMap.put(g.getId(), size);
        }

        String lowerSearch = (gbSearch != null && !gbSearch.isBlank()) ? gbSearch.trim().toLowerCase() : null;
        DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy");

        List<GradebookAuditRow> gradebookRows = new ArrayList<>();
        int sumSessions = 0;
        int sumFilledTopics = 0;
        int emptyCount = 0;
        double sumGradesAll = 0.0;
        int countGradesAll = 0;

        for (Enrollment en : allEnrollments) {
            if (gbGroupId != null) {
                if (!en.isGroupEnrollment() || en.getStudyGroup() == null || !Objects.equals(en.getStudyGroup().getId(), gbGroupId)) {
                    continue;
                }
            }
            if (gbTeacherId != null) {
                if (en.getTeacher() == null || !Objects.equals(en.getTeacher().getId(), gbTeacherId)) {
                    continue;
                }
            }
            if (gbSubjectId != null) {
                if (en.getSubject() == null || !Objects.equals(en.getSubject().getId(), gbSubjectId)) {
                    continue;
                }
            }
            if (lowerSearch != null) {
                String target = en.getTargetDisplayName() != null ? en.getTargetDisplayName().toLowerCase() : "";
                String subj = (en.getSubject() != null && en.getSubject().getName() != null) ? en.getSubject().getName().toLowerCase() : "";
                String teach = en.getTeacherDisplayName() != null ? en.getTeacherDisplayName().toLowerCase() : "";
                if (!target.contains(lowerSearch) && !subj.contains(lowerSearch) && !teach.contains(lowerSearch)) {
                    continue;
                }
            }

            List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            List<LessonRecord> records = lessonRecordRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());

            if (selectedTerm != null && selectedTerm.getStartDate() != null && selectedTerm.getEndDate() != null) {
                LocalDate tStart = selectedTerm.getStartDate();
                LocalDate tEnd = selectedTerm.getEndDate();
                sessions = sessions.stream()
                        .filter(s -> s.getLessonDate() != null
                                && !s.getLessonDate().toLocalDate().isBefore(tStart)
                                && !s.getLessonDate().toLocalDate().isAfter(tEnd))
                        .collect(Collectors.toList());
                records = records.stream()
                        .filter(r -> r.getSession() != null && r.getSession().getLessonDate() != null
                                && !r.getSession().getLessonDate().toLocalDate().isBefore(tStart)
                                && !r.getSession().getLessonDate().toLocalDate().isAfter(tEnd))
                        .collect(Collectors.toList());
            }

            int sessionsCount = sessions.size();
            int filledTopicsCount = (int) sessions.stream()
                    .filter(s -> s.getTopic() != null && !s.getTopic().isBlank())
                    .count();
            int filledHomeworkCount = (int) sessions.stream()
                    .filter(s -> s.getHomework() != null && !s.getHomework().isBlank())
                    .count();
            int topicFillPct = sessionsCount > 0 ? (int) Math.round((filledTopicsCount * 100.0) / sessionsCount) : 0;

            int recordsCount = records.size();
            int gradedCount = (int) records.stream().filter(r -> r.getGrade() != null).count();
            double gradeSum = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).sum();
            String avgGradeStr = gradedCount > 0 ? String.format("%.1f", gradeSum / gradedCount) : "—";

            int presentCount = (int) records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = recordsCount > 0 ? (int) Math.round((presentCount * 100.0) / recordsCount) : 0;

            LocalDate lastDate = sessions.stream()
                    .filter(s -> s.getLessonDate() != null)
                    .map(s -> s.getLessonDate().toLocalDate())
                    .max(Comparator.naturalOrder())
                    .orElse(null);
            String lastDateFormatted = lastDate != null ? lastDate.format(dateFmt) : "—";

            int studentsCount = en.isGroupEnrollment() && en.getStudyGroup() != null
                    ? groupSizeMap.getOrDefault(en.getStudyGroup().getId(), 0)
                    : 1;

            String statusLabel;
            String statusColor;
            if (sessionsCount == 0) {
                statusLabel = "Не розпочато";
                statusColor = "secondary";
                emptyCount++;
            } else if (topicFillPct < 50) {
                statusLabel = "Не заповнено теми";
                statusColor = "warning";
            } else {
                statusLabel = "Активний";
                statusColor = "success";
            }

            sumSessions += sessionsCount;
            sumFilledTopics += filledTopicsCount;
            sumGradesAll += gradeSum;
            countGradesAll += gradedCount;

            String targetLabel = en.isGroupEnrollment() && en.getStudyGroup() != null
                    ? en.getStudyGroup().getName()
                    : en.getTargetDisplayName();

            gradebookRows.add(new GradebookAuditRow(
                    en.getId(),
                    en,
                    targetLabel,
                    en.isGroupEnrollment(),
                    en.getSubject() != null ? en.getSubject().getName() : "—",
                    en.getTeacherDisplayName(),
                    studentsCount,
                    sessionsCount,
                    filledTopicsCount,
                    filledHomeworkCount,
                    topicFillPct,
                    recordsCount,
                    gradedCount,
                    avgGradeStr,
                    attendancePct,
                    lastDate,
                    lastDateFormatted,
                    statusLabel,
                    statusColor
            ));
        }

        gradebookRows.sort(Comparator
                .comparing(GradebookAuditRow::getTargetName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(GradebookAuditRow::getSubjectName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        int overallTopicPct = sumSessions > 0 ? (int) Math.round((sumFilledTopics * 100.0) / sumSessions) : 0;
        String overallAvgGrade = countGradesAll > 0 ? String.format("%.1f", sumGradesAll / countGradesAll) : "—";

        model.addAttribute("gradebooks", gradebookRows);
        model.addAttribute("gbSearch", gbSearch);
        model.addAttribute("gbGroupId", gbGroupId);
        model.addAttribute("gbTeacherId", gbTeacherId);
        model.addAttribute("gbSubjectId", gbSubjectId);
        model.addAttribute("gbTermId", gbTermId);
        model.addAttribute("selectedTerm", selectedTerm);
        model.addAttribute("terms", terms);

        model.addAttribute("studyGroups", activeGroups);
        model.addAttribute("allTeachers", userRepository.findBySchoolIdAndRole(schoolId, "TEACHER"));
        model.addAttribute("subjects", subjectRepository.findBySchoolIdOrderByNameAsc(schoolId));

        model.addAttribute("totalGradebooks", gradebookRows.size());
        model.addAttribute("totalGradebookSessions", sumSessions);
        model.addAttribute("filledGradebookTopics", sumFilledTopics);
        model.addAttribute("overallTopicFillPct", overallTopicPct);
        model.addAttribute("emptyGradebooksCount", emptyCount);
        model.addAttribute("overallGradebookAvg", overallAvgGrade);
    }

    private void loadAnalyticsTab(School school, LocalDate today, Model model) {
        Integer schoolId = school.getId();
        List<Enrollment> allEnrollments = enrollmentRepository.findBySchoolId(schoolId);
        List<StudyGroup> activeGroups = studyGroupRepository.findBySchoolIdAndIsActiveTrueOrderByNameAsc(schoolId);
        List<User> allSchoolUsers = userRepository.findBySchoolId(schoolId);

        Map<Integer, User> userByIdMap = allSchoolUsers.stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        Set<Integer> schoolUserIds = userByIdMap.keySet();

        List<ParentStudentLink> allLinks = parentLinkRepository.findAll().stream()
                .filter(l -> schoolUserIds.contains(l.getStudent().getId()) && schoolUserIds.contains(l.getParent().getId()))
                .toList();

        Map<Integer, Integer> studentParentMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) {
            studentParentMap.put(link.getStudent().getId(), link.getParent().getId());
        }

        Map<Integer, List<String>> studentGroupNamesMap = new HashMap<>();
        for (StudyGroup g : activeGroups) {
            if (g.getStudents() != null) {
                for (User st : g.getStudents()) {
                    studentGroupNamesMap.computeIfAbsent(st.getId(), k -> new ArrayList<>()).add(g.getName());
                }
            }
        }

        List<StudentPerformanceDTO> globalGradebook = new ArrayList<>();
        double totalGradeSum = 0;
        int totalGradeCount = 0;
        long totalRecordsAll = 0;
        long totalPresentAll = 0;
        int countHigh = 0, countGood = 0, countMid = 0, countLow = 0;
        int maxGrade = (school.getMaxGrade() != null) ? school.getMaxGrade() : 12;

        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate prevWeekStart = weekStart.minusWeeks(1);
        LocalDate prevWeekSameDay = today.minusWeeks(1);

        Map<LocalDate, List<LessonRecord>> recordsByDate = new HashMap<>();
        Map<LocalDate, Set<Integer>> sessionIdsByDate = new HashMap<>();
        Map<Integer, List<LessonRecord>> enrollmentWeekRecordsMap = new HashMap<>();
        Map<Integer, List<LessonRecord>> studentWeekRecordsMap = new HashMap<>();
        Map<Integer, List<LessonRecord>> studentTodayRecordsMap = new HashMap<>();

        for (Enrollment en : allEnrollments) {
            List<LessonRecord> records = lessonRecordRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());

            for (LessonSession s : sessions) {
                if (s.getLessonDate() != null && s.getId() != null) {
                    LocalDate sessionDate = s.getLessonDate().toLocalDate();
                    sessionIdsByDate.computeIfAbsent(sessionDate, k -> new HashSet<>()).add(s.getId());
                }
            }

            for (LessonRecord r : records) {
                if (r.getSession() != null && r.getSession().getLessonDate() != null) {
                    LocalDate lDate = r.getSession().getLessonDate().toLocalDate();
                    recordsByDate.computeIfAbsent(lDate, k -> new ArrayList<>()).add(r);
                    if (r.getSession().getId() != null) {
                        sessionIdsByDate.computeIfAbsent(lDate, k -> new HashSet<>()).add(r.getSession().getId());
                    }

                    if (!lDate.isBefore(weekStart) && !lDate.isAfter(today)) {
                        enrollmentWeekRecordsMap.computeIfAbsent(en.getId(), k -> new ArrayList<>()).add(r);
                        if (r.getStudent() != null && r.getStudent().getId() != null) {
                            studentWeekRecordsMap.computeIfAbsent(r.getStudent().getId(), k -> new ArrayList<>()).add(r);
                        }
                    }

                    if (lDate.equals(today) && r.getStudent() != null && r.getStudent().getId() != null) {
                        studentTodayRecordsMap.computeIfAbsent(r.getStudent().getId(), k -> new ArrayList<>()).add(r);
                    }
                }
            }

            double sum = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).sum();
            long count = records.stream().filter(r -> r.getGrade() != null).count();
            double avg = count > 0 ? sum / count : 0.0;

            totalGradeSum += sum;
            totalGradeCount += count;
            totalRecordsAll += records.size();
            totalPresentAll += records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();

            for (LessonRecord r : records) {
                if (r.getGrade() != null) {
                    double ratio = (double) r.getGrade() / maxGrade;
                    if (ratio >= 0.80) countHigh++;
                    else if (ratio >= 0.58) countGood++;
                    else if (ratio >= 0.33) countMid++;
                    else countLow++;
                }
            }

            double avgRatio = avg / maxGrade;
            String color = "secondary";
            if (avgRatio >= 0.80) color = "success";
            else if (avgRatio >= 0.58) color = "primary";
            else if (avgRatio >= 0.33) color = "warning";
            else if (avg > 0) color = "danger";

            List<Integer> recentGrades = records.stream()
                    .filter(r -> r.getGrade() != null)
                    .map(LessonRecord::getGrade)
                    .limit(5)
                    .collect(Collectors.toList());

            int attendancePct = (!records.isEmpty())
                    ? (int) ((records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count() * 100) / records.size())
                    : 0;

            String targetLabel = en.isGroupEnrollment()
                    ? "[" + school.getGroupLabel() + "] " + en.getStudyGroup().getName()
                    : en.getTargetDisplayName();

            globalGradebook.add(new StudentPerformanceDTO(
                    en.getId(),
                    targetLabel,
                    en.getSubject().getName() + " (" + en.getTeacherDisplayName() + ")",
                    String.format("%.1f", avg),
                    color,
                    sessions.size(),
                    recentGrades,
                    attendancePct
            ));
        }

        List<LessonRecord> todayRecords = recordsByDate.getOrDefault(today, List.of());
        int todayTotalRecords = todayRecords.size();
        int todayPresentRecords = (int) todayRecords.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
        boolean hasTodayRecords = todayTotalRecords > 0;
        int todayAttendancePct = hasTodayRecords ? (int) Math.round((todayPresentRecords * 100.0) / todayTotalRecords) : 0;
        int todaySessionsCount = sessionIdsByDate.getOrDefault(today, Set.of()).size();
        int todayMarkedStudentsCount = studentTodayRecordsMap.size();

        LocalDate prevSchoolDate = recordsByDate.keySet().stream()
                .filter(d -> d.isBefore(today) && !recordsByDate.get(d).isEmpty())
                .max(Comparator.naturalOrder())
                .orElse(null);

        Integer todayDelta = null;
        if (hasTodayRecords && prevSchoolDate != null) {
            List<LessonRecord> prevRecs = recordsByDate.get(prevSchoolDate);
            int prevPresent = (int) prevRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int prevPct = (int) Math.round((prevPresent * 100.0) / prevRecs.size());
            todayDelta = todayAttendancePct - prevPct;
        }

        List<AbsentStudentAlert> todayAbsentStudents = new ArrayList<>();
        for (Map.Entry<Integer, List<LessonRecord>> entry : studentTodayRecordsMap.entrySet()) {
            Integer stId = entry.getKey();
            List<LessonRecord> stRecs = entry.getValue();
            int totalToday = stRecs.size();
            int presentToday = (int) stRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int missedToday = totalToday - presentToday;

            if (missedToday > 0) {
                User student = stRecs.get(0).getStudent();
                String groupLabel = String.join(", ", studentGroupNamesMap.getOrDefault(stId, List.of("Індивідуальне навчання")));

                Set<String> subjectNames = new LinkedHashSet<>();
                for (LessonRecord r : stRecs) {
                    if (!Boolean.TRUE.equals(r.getIsPresent()) && r.getSession() != null
                            && r.getSession().getEnrollment() != null && r.getSession().getEnrollment().getSubject() != null) {
                        subjectNames.add(r.getSession().getEnrollment().getSubject().getName());
                    }
                }
                String missedSubjects = subjectNames.isEmpty() ? "Заняття" : String.join(", ", subjectNames);

                String contactInfo = resolveStudentContact(stId, student, studentParentMap, userByIdMap);
                todayAbsentStudents.add(new AbsentStudentAlert(
                        stId,
                        student.getFullName(),
                        groupLabel,
                        missedToday,
                        totalToday,
                        presentToday == 0,
                        missedSubjects,
                        contactInfo
                ));
            }
        }
        todayAbsentStudents.sort(Comparator
                .comparing(AbsentStudentAlert::isFullDayAbsent).reversed()
                .thenComparing(Comparator.comparingInt(AbsentStudentAlert::getMissedCount).reversed())
                .thenComparing(AbsentStudentAlert::getStudentName, String.CASE_INSENSITIVE_ORDER));

        model.addAttribute("hasTodayRecords", hasTodayRecords);
        model.addAttribute("todayAttendancePct", todayAttendancePct);
        model.addAttribute("todayPresentRecords", todayPresentRecords);
        model.addAttribute("todayTotalRecords", todayTotalRecords);
        model.addAttribute("todaySessionsCount", todaySessionsCount);
        model.addAttribute("todayMarkedStudentsCount", todayMarkedStudentsCount);
        model.addAttribute("todayDelta", todayDelta);
        model.addAttribute("todayAbsentStudents", todayAbsentStudents);

        int weekTotalRecords = 0;
        int weekPresentRecords = 0;
        for (LocalDate d = weekStart; !d.isAfter(today); d = d.plusDays(1)) {
            List<LessonRecord> dayRecs = recordsByDate.getOrDefault(d, List.of());
            weekTotalRecords += dayRecs.size();
            weekPresentRecords += (int) dayRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
        }
        boolean hasWeekRecords = weekTotalRecords > 0;
        int weekAttendancePct = hasWeekRecords ? (int) Math.round((weekPresentRecords * 100.0) / weekTotalRecords) : 0;

        int prevWeekTotal = 0;
        int prevWeekPresent = 0;
        for (LocalDate d = prevWeekStart; !d.isAfter(prevWeekSameDay); d = d.plusDays(1)) {
            List<LessonRecord> dayRecs = recordsByDate.getOrDefault(d, List.of());
            prevWeekTotal += dayRecs.size();
            prevWeekPresent += (int) dayRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
        }
        Integer weekDelta = null;
        if (hasWeekRecords && prevWeekTotal > 0) {
            int prevWeekPct = (int) Math.round((prevWeekPresent * 100.0) / prevWeekTotal);
            weekDelta = weekAttendancePct - prevWeekPct;
        }

        String[] dayNamesShort = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд"};
        DateTimeFormatter shortDateFmt = DateTimeFormatter.ofPattern("dd.MM");
        List<DailyAttendancePoint> weeklyDays = new ArrayList<>();

        for (int i = 0; i < 7; i++) {
            LocalDate d = weekStart.plusDays(i);
            List<LessonRecord> dayRecs = recordsByDate.getOrDefault(d, List.of());
            int daySessions = sessionIdsByDate.getOrDefault(d, Set.of()).size();

            if (i >= 5 && daySessions == 0 && dayRecs.isEmpty()) {
                continue;
            }

            int dayTotal = dayRecs.size();
            int dayPresent = (int) dayRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            boolean dayHasData = dayTotal > 0;
            int dayPct = dayHasData ? (int) Math.round((dayPresent * 100.0) / dayTotal) : 0;

            weeklyDays.add(new DailyAttendancePoint(
                    dayNamesShort[i],
                    d.format(shortDateFmt),
                    d.equals(today),
                    d.isAfter(today),
                    dayHasData,
                    dayPct,
                    daySessions,
                    dayPresent,
                    dayTotal
            ));
        }

        List<GroupAttendanceStat> weeklyGroupAttendance = new ArrayList<>();
        for (StudyGroup g : activeGroups) {
            Set<Integer> groupStudentIds = g.getStudents() != null
                    ? g.getStudents().stream().map(User::getId).collect(Collectors.toSet())
                    : Set.of();

            Set<Integer> countedRecordIds = new HashSet<>();
            int grpPresent = 0;
            int grpTotal = 0;

            for (Enrollment en : allEnrollments) {
                List<LessonRecord> enWeekRecs = enrollmentWeekRecordsMap.getOrDefault(en.getId(), List.of());
                if (enWeekRecs.isEmpty()) continue;

                boolean isGroupEnForThisGroup = en.isGroupEnrollment()
                        && en.getStudyGroup() != null
                        && Objects.equals(en.getStudyGroup().getId(), g.getId());

                if (isGroupEnForThisGroup) {
                    for (LessonRecord r : enWeekRecs) {
                        if (r.getId() == null || countedRecordIds.add(r.getId())) {
                            grpTotal++;
                            if (Boolean.TRUE.equals(r.getIsPresent())) grpPresent++;
                        }
                    }
                } else if (!en.isGroupEnrollment() && en.getStudent() != null && groupStudentIds.contains(en.getStudent().getId())) {
                    for (LessonRecord r : enWeekRecs) {
                        if (r.getId() == null || countedRecordIds.add(r.getId())) {
                            grpTotal++;
                            if (Boolean.TRUE.equals(r.getIsPresent())) grpPresent++;
                        }
                    }
                }
            }

            boolean grpHasData = grpTotal > 0;
            int grpPct = grpHasData ? (int) Math.round((grpPresent * 100.0) / grpTotal) : 0;
            String curatorName = g.getCurator() != null ? g.getCurator().getFullName() : "Не призначено";

            weeklyGroupAttendance.add(new GroupAttendanceStat(
                    g.getId(),
                    g.getName(),
                    curatorName,
                    groupStudentIds.size(),
                    grpPresent,
                    grpTotal,
                    grpPct,
                    grpHasData
            ));
        }
        weeklyGroupAttendance.sort(Comparator
                .comparing(GroupAttendanceStat::isHasData).reversed()
                .thenComparingInt(GroupAttendanceStat::getAttendancePct)
                .thenComparing(GroupAttendanceStat::getGroupName, String.CASE_INSENSITIVE_ORDER));

        List<WeeklyRiskStudent> weeklyRiskStudents = new ArrayList<>();
        for (Map.Entry<Integer, List<LessonRecord>> entry : studentWeekRecordsMap.entrySet()) {
            Integer stId = entry.getKey();
            List<LessonRecord> stRecs = entry.getValue();
            int stTotal = stRecs.size();
            int stPresent = (int) stRecs.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int stMissed = stTotal - stPresent;
            int stPct = stTotal > 0 ? (int) Math.round((stPresent * 100.0) / stTotal) : 100;

            if ((stTotal >= 2 && stPct < 50) || stMissed >= 3) {
                User student = stRecs.get(0).getStudent();
                String groupLabel = String.join(", ", studentGroupNamesMap.getOrDefault(stId, List.of("Індивідуальне навчання")));
                String contactInfo = resolveStudentContact(stId, student, studentParentMap, userByIdMap);
                weeklyRiskStudents.add(new WeeklyRiskStudent(
                        student.getFullName(),
                        groupLabel,
                        stMissed,
                        stTotal,
                        stPct,
                        contactInfo
                ));
            }
        }
        weeklyRiskStudents.sort(Comparator
                .comparingInt(WeeklyRiskStudent::getAttendancePct)
                .thenComparing(Comparator.comparingInt(WeeklyRiskStudent::getMissedCount).reversed())
                .thenComparing(WeeklyRiskStudent::getStudentName, String.CASE_INSENSITIVE_ORDER));

        model.addAttribute("weekRangeFormatted", weekStart.format(shortDateFmt) + " – " + today.format(shortDateFmt));
        model.addAttribute("hasWeekRecords", hasWeekRecords);
        model.addAttribute("weekAttendancePct", weekAttendancePct);
        model.addAttribute("weekPresentRecords", weekPresentRecords);
        model.addAttribute("weekTotalRecords", weekTotalRecords);
        model.addAttribute("weekDelta", weekDelta);
        model.addAttribute("weeklyDays", weeklyDays);
        model.addAttribute("weeklyGroupAttendance", weeklyGroupAttendance);
        model.addAttribute("weeklyRiskStudents", weeklyRiskStudents);

        List<StudentPerformanceDTO> topStudents = globalGradebook.stream()
                .sorted((s1, s2) -> Double.compare(
                        Double.parseDouble(s2.getAverageGrade().replace(',', '.')),
                        Double.parseDouble(s1.getAverageGrade().replace(',', '.'))))
                .limit(5)
                .collect(Collectors.toList());
        model.addAttribute("topStudents", topStudents);

        long totalEn = allEnrollments.size();
        List<SubjectStatsDTO> subjectStats = new ArrayList<>();
        Map<String, Long> subjMap = allEnrollments.stream()
                .collect(Collectors.groupingBy(e -> e.getSubject().getName(), Collectors.counting()));
        subjMap.forEach((name, count) -> subjectStats.add(new SubjectStatsDTO(name, count, totalEn > 0 ? (int) ((count * 100) / totalEn) : 0)));
        subjectStats.sort((a, b) -> Long.compare(b.getCount(), a.getCount()));
        model.addAttribute("subjectStats", subjectStats);

        double schoolAverage = totalGradeCount > 0 ? totalGradeSum / totalGradeCount : 0.0;
        int schoolAttendance = totalRecordsAll > 0 ? (int) ((totalPresentAll * 100) / totalRecordsAll) : 0;

        int totalGraded = countHigh + countGood + countMid + countLow;
        model.addAttribute("schoolAverage", String.format("%.1f", schoolAverage));
        model.addAttribute("schoolAttendance", schoolAttendance);
        model.addAttribute("pctHigh", totalGraded > 0 ? (countHigh * 100 / totalGraded) : 0);
        model.addAttribute("pctGood", totalGraded > 0 ? (countGood * 100 / totalGraded) : 0);
        model.addAttribute("pctMid", totalGraded > 0 ? (countMid * 100 / totalGraded) : 0);
        model.addAttribute("pctLow", totalGraded > 0 ? (countLow * 100 / totalGraded) : 0);

        long studentsCount = allSchoolUsers.stream().filter(u -> "STUDENT".equals(u.getRole())).count();
        long teachersCount = allSchoolUsers.stream().filter(u -> "TEACHER".equals(u.getRole())).count();
        model.addAttribute("totalStudents", studentsCount);
        model.addAttribute("totalTeachers", teachersCount);
    }

    private void loadPerformanceTab(School school, String perfSearch, String perfSort, String perfDir, Model model) {
        Integer schoolId = school.getId();
        List<Enrollment> allEnrollments = enrollmentRepository.findBySchoolId(schoolId);
        int maxGrade = (school.getMaxGrade() != null) ? school.getMaxGrade() : 12;

        List<StudentPerformanceDTO> globalGradebook = new ArrayList<>();
        for (Enrollment en : allEnrollments) {
            List<LessonRecord> records = lessonRecordRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());

            double sum = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).sum();
            long count = records.stream().filter(r -> r.getGrade() != null).count();
            double avg = count > 0 ? sum / count : 0.0;

            double avgRatio = avg / maxGrade;
            String color = "secondary";
            if (avgRatio >= 0.80) color = "success";
            else if (avgRatio >= 0.58) color = "primary";
            else if (avgRatio >= 0.33) color = "warning";
            else if (avg > 0) color = "danger";

            List<Integer> recentGrades = records.stream()
                    .filter(r -> r.getGrade() != null)
                    .map(LessonRecord::getGrade)
                    .limit(5)
                    .collect(Collectors.toList());

            int attendancePct = (!records.isEmpty())
                    ? (int) ((records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count() * 100) / records.size())
                    : 0;

            String targetLabel = en.isGroupEnrollment()
                    ? "[" + school.getGroupLabel() + "] " + en.getStudyGroup().getName()
                    : en.getTargetDisplayName();

            globalGradebook.add(new StudentPerformanceDTO(
                    en.getId(),
                    targetLabel,
                    en.getSubject().getName() + " (" + en.getTeacherDisplayName() + ")",
                    String.format("%.1f", avg),
                    color,
                    sessions.size(),
                    recentGrades,
                    attendancePct
            ));
        }

        if (perfSearch != null && !perfSearch.isEmpty()) {
            String lower = perfSearch.toLowerCase();
            globalGradebook = globalGradebook.stream()
                    .filter(d -> d.getStudentName().toLowerCase().contains(lower) || d.getSubject().toLowerCase().contains(lower))
                    .collect(Collectors.toList());
        }

        Comparator<StudentPerformanceDTO> perfComp = switch (perfSort) {
            case "grade" -> Comparator.comparingDouble(d -> Double.parseDouble(d.getAverageGrade().replace(',', '.')));
            case "attendance" -> Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            case "subject" -> Comparator.comparing(StudentPerformanceDTO::getSubject, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(StudentPerformanceDTO::getStudentName, String.CASE_INSENSITIVE_ORDER);
        };
        if ("desc".equalsIgnoreCase(perfDir)) perfComp = perfComp.reversed();
        globalGradebook.sort(perfComp);

        model.addAttribute("globalGradebook", globalGradebook);
        model.addAttribute("perfSearch", perfSearch);
        model.addAttribute("perfSort", perfSort);
        model.addAttribute("perfDir", perfDir);
        model.addAttribute("perfReverseDir", "asc".equalsIgnoreCase(perfDir) ? "desc" : "asc");
    }

    private void loadUsersTab(Integer schoolId, String roleFilter, String userSearch, String sort, String dir, Model model) {
        String userSortProp = switch (sort) {
            case "user" -> "fullName";
            case "role" -> "role";
            case "spec" -> "specialization";
            default -> "id";
        };
        Sort userSortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, userSortProp);

        List<User> users;
        if (userSearch != null && !userSearch.isEmpty()) {
            users = userRepository.searchUsersBySchool(schoolId, roleFilter, userSearch, userSortObj);
        } else if (roleFilter != null && !roleFilter.isEmpty()) {
            users = userRepository.findBySchoolIdAndRole(schoolId, roleFilter, userSortObj);
        } else {
            users = userRepository.findBySchoolId(schoolId);
            Comparator<User> uComp = switch (userSortProp) {
                case "fullName" -> Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER);
                case "role" -> Comparator.comparing(User::getRole);
                case "specialization" -> Comparator.comparing(u -> u.getSpecialization() != null ? u.getSpecialization() : "", String.CASE_INSENSITIVE_ORDER);
                default -> Comparator.comparing(User::getId);
            };
            if ("desc".equalsIgnoreCase(dir)) uComp = uComp.reversed();
            users.sort(uComp);
        }

        List<User> allSchoolUsers = userRepository.findBySchoolId(schoolId);
        Set<Integer> schoolUserIds = allSchoolUsers.stream().map(User::getId).collect(Collectors.toSet());

        List<ParentStudentLink> allLinks = parentLinkRepository.findAll().stream()
                .filter(l -> schoolUserIds.contains(l.getStudent().getId()) && schoolUserIds.contains(l.getParent().getId()))
                .toList();

        Map<Integer, Integer> studentParentMap = new HashMap<>();
        Map<Integer, List<Integer>> parentChildrenMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) {
            studentParentMap.put(link.getStudent().getId(), link.getParent().getId());
            parentChildrenMap.computeIfAbsent(link.getParent().getId(), k -> new ArrayList<>()).add(link.getStudent().getId());
        }

        model.addAttribute("users", users);
        model.addAttribute("userSearch", userSearch);
        model.addAttribute("selectedRole", roleFilter);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", "asc".equalsIgnoreCase(dir) ? "desc" : "asc");
        model.addAttribute("studentParentMap", studentParentMap);
        model.addAttribute("parentChildrenMap", parentChildrenMap);
        model.addAttribute("allParents", userRepository.findBySchoolIdAndRole(schoolId, "PARENT"));
        model.addAttribute("allStudents", userRepository.findBySchoolIdAndRole(schoolId, "STUDENT"));
        model.addAttribute("allTeachers", userRepository.findBySchoolIdAndRole(schoolId, "TEACHER"));
    }

    private void loadGroupsTab(School school, Model model) {
        Integer schoolId = school.getId();
        List<SchoolGroupType> allGroupTypes = getSortedGroupTypes(schoolId);
        Map<String, SchoolGroupType> groupTypeMap = allGroupTypes.stream()
                .collect(Collectors.toMap(SchoolGroupType::getCode, gt -> gt, (a, b) -> a));

        model.addAttribute("studyGroups", studyGroupRepository.findBySchoolIdOrderByAcademicYearDescNameAsc(schoolId));
        model.addAttribute("allGroupTypes", allGroupTypes);
        model.addAttribute("groupTypeMap", groupTypeMap);
        model.addAttribute("allTeachers", userRepository.findBySchoolIdAndRole(schoolId, "TEACHER"));
        model.addAttribute("allStudents", userRepository.findBySchoolIdAndRole(schoolId, "STUDENT"));
        model.addAttribute("subjects", subjectRepository.findBySchoolIdOrderByNameAsc(schoolId));
        model.addAttribute("schoolShifts", getOrInitSchoolShifts(school));
    }

    private void loadEnrollmentsTab(Integer schoolId, String enSearch, Integer enStudentId, Integer enGroupId,
                                    Integer enTeacherId, Integer enSubjectId, String enSort, String enDir, Model model) {
        String enSortProp = switch (enSort) {
            case "teacher" -> "teacher.fullName";
            case "subject" -> "subject.name";
            default -> "id";
        };
        Sort enSortObj = Sort.by(enDir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, enSortProp);
        List<Enrollment> filteredEnrollments = enrollmentRepository.findWithFiltersBySchool(
                schoolId, enStudentId, enGroupId, enTeacherId, enSubjectId, enSortObj);

        if (enSearch != null && !enSearch.isBlank()) {
            String lower = enSearch.trim().toLowerCase();
            filteredEnrollments = filteredEnrollments.stream()
                    .filter(en -> (en.getTargetDisplayName() != null && en.getTargetDisplayName().toLowerCase().contains(lower))
                            || (en.getSubject() != null && en.getSubject().getName() != null && en.getSubject().getName().toLowerCase().contains(lower))
                            || (en.getTeacher() != null && en.getTeacher().getFullName() != null && en.getTeacher().getFullName().toLowerCase().contains(lower)))
                    .collect(Collectors.toList());
        }

        if ("student".equals(enSort) || "target".equals(enSort)) {
            Comparator<Enrollment> targetComp = Comparator.comparing(Enrollment::getTargetDisplayName, String.CASE_INSENSITIVE_ORDER);
            if ("desc".equalsIgnoreCase(enDir)) targetComp = targetComp.reversed();
            filteredEnrollments.sort(targetComp);
        }

        model.addAttribute("enrollments", filteredEnrollments);
        model.addAttribute("enSearch", enSearch);
        model.addAttribute("filterEnStudent", enStudentId);
        model.addAttribute("filterEnGroup", enGroupId);
        model.addAttribute("filterEnTeacher", enTeacherId);
        model.addAttribute("filterEnSubject", enSubjectId);
        model.addAttribute("studyGroups", studyGroupRepository.findBySchoolIdAndIsActiveTrueOrderByNameAsc(schoolId));
        model.addAttribute("allStudents", userRepository.findBySchoolIdAndRole(schoolId, "STUDENT"));
        model.addAttribute("allTeachers", userRepository.findBySchoolIdAndRole(schoolId, "TEACHER"));
        model.addAttribute("subjects", subjectRepository.findBySchoolIdOrderByNameAsc(schoolId));
        model.addAttribute("enSortField", enSort);
        model.addAttribute("enSortDir", enDir);
        model.addAttribute("enReverseSortDir", "asc".equalsIgnoreCase(enDir) ? "desc" : "asc");
    }

    private void loadScheduleTab(School school, LocalDate today, LocalDate scheduleDate, Model model) {
        Integer schoolId = school.getId();
        LocalDate targetDate = (scheduleDate != null) ? scheduleDate : today;

        List<Enrollment> allEnrollments = enrollmentRepository.findBySchoolId(schoolId);
        allEnrollments.sort(Comparator
                .comparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null ? en.getSubject().getName() : "", String.CASE_INSENSITIVE_ORDER));

        List<ScheduleSlot> scheduleSlots = scheduleSlotRepository.findAllActiveBySchoolIdWithDetails(schoolId);
        Map<Integer, Long> enrollmentSlotCountMap = scheduleSlots.stream()
                .filter(s -> s.getEnrollment() != null && s.getEnrollment().getId() != null)
                .collect(Collectors.groupingBy(s -> s.getEnrollment().getId(), Collectors.counting()));

        AcademicCalendarService.WeekScheduleSummary weekSummary =
                academicCalendarService.evaluateWeek(schoolId, targetDate, null);

        Map<DayOfWeek, LocalDate> weekDatesByDay = new HashMap<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = weekSummary.weekStart().plusDays(i);
            weekDatesByDay.put(d.getDayOfWeek(), d);
        }

        Map<DayOfWeek, String> firstGradeBreakByDay = new HashMap<>();
        academicYearRepository.findActiveWithTerms(schoolId).ifPresent(activeYear -> {
            List<AcademicBreak> weekBreaks = academicBreakRepository.findOverlappingBreaks(
                    activeYear.getId(), weekSummary.weekStart(), weekSummary.weekEnd());
            for (int i = 0; i < 7; i++) {
                LocalDate d = weekSummary.weekStart().plusDays(i);
                for (AcademicBreak b : weekBreaks) {
                    if (b.covers(d) && b.isForFirstGradeOnly()) {
                        firstGradeBreakByDay.put(d.getDayOfWeek(), b.getName());
                        break;
                    }
                }
            }
        });

        model.addAttribute("scheduleSlots", scheduleSlots);
        model.addAttribute("enrollments", allEnrollments);
        model.addAttribute("allEnrollmentsList", allEnrollments);
        model.addAttribute("enrollmentSlotCountMap", enrollmentSlotCountMap);
        model.addAttribute("schoolShifts", getOrInitSchoolShifts(school));
        model.addAttribute("schoolBells", schoolBellRepository.findBySchoolIdOrderByLessonNumberAsc(schoolId));

        model.addAttribute("selectedScheduleDate", targetDate);
        model.addAttribute("prevWeekDate", weekSummary.weekStart().minusWeeks(1));
        model.addAttribute("nextWeekDate", weekSummary.weekStart().plusWeeks(1));
        model.addAttribute("weekSummary", weekSummary);
        model.addAttribute("weekDatesByDay", weekDatesByDay);
        model.addAttribute("firstGradeBreakByDay", firstGradeBreakByDay);

        model.addAttribute("isCurrentNumeratorWeek", school.isNumeratorWeek(targetDate));
        model.addAttribute("currentSemesterWeekNumber", school.getSemesterWeekNumber(targetDate));
        model.addAttribute("daysOfWeek", List.of(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY
        ));
    }

    private void loadSubstitutionsTab(Integer schoolId, Model model) {
        List<Enrollment> allEnrollments = enrollmentRepository.findBySchoolId(schoolId);
        allEnrollments.sort(Comparator
                .comparing(Enrollment::getTargetDisplayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(en -> en.getSubject() != null && en.getSubject().getName() != null ? en.getSubject().getName() : "", String.CASE_INSENSITIVE_ORDER));

        List<TeacherSubstitution> substitutions = substitutionRepository.findAll().stream()
                .filter(sub -> (sub.getSchool() != null && schoolId.equals(sub.getSchool().getId()))
                        || (sub.getEnrollment() != null && sub.getEnrollment().getSchool() != null && schoolId.equals(sub.getEnrollment().getSchool().getId())))
                .sorted(Comparator.comparing(TeacherSubstitution::getStartDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(TeacherSubstitution::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        model.addAttribute("substitutions", substitutions);
        model.addAttribute("enrollments", allEnrollments);
        model.addAttribute("allTeachers", userRepository.findBySchoolIdAndRole(schoolId, "TEACHER"));
    }

    private void loadSettingsTab(School school, LocalDate today, Model model) {
        Integer schoolId = school.getId();
        List<AcademicYear> academicYears = academicYearRepository.findBySchoolIdOrderByStartDateDesc(schoolId);
        AcademicYear activeYear = academicYearRepository.findActiveWithTerms(schoolId)
                .orElse(academicYears.isEmpty() ? null : academicYears.get(0));

        List<AcademicBreak> yearBreaks = (activeYear != null)
                ? academicBreakRepository.findByAcademicYearIdOrderByStartDateAsc(activeYear.getId())
                : List.of();

        AcademicTerm term1 = null;
        AcademicTerm term2 = null;
        if (activeYear != null && activeYear.getTerms() != null) {
            for (AcademicTerm t : activeYear.getTerms()) {
                if (Integer.valueOf(1).equals(t.getTermNumber())) term1 = t;
                if (Integer.valueOf(2).equals(t.getTermNumber())) term2 = t;
            }
        }

        model.addAttribute("schoolTypes", SchoolType.values());
        model.addAttribute("schoolShifts", getOrInitSchoolShifts(school));
        model.addAttribute("schoolBells", schoolBellRepository.findBySchoolIdOrderByLessonNumberAsc(schoolId));
        model.addAttribute("allLessonTypes", getSortedLessonTypes(schoolId));
        model.addAttribute("allGroupTypes", getSortedGroupTypes(schoolId));
        model.addAttribute("isCurrentNumeratorWeek", school.isNumeratorWeek(today));
        model.addAttribute("currentSemesterWeekNumber", school.getSemesterWeekNumber(today));

        model.addAttribute("academicYears", academicYears);
        model.addAttribute("activeAcademicYear", activeYear);
        model.addAttribute("term1", term1);
        model.addAttribute("term2", term2);
        model.addAttribute("yearBreaks", yearBreaks);
        model.addAttribute("breakTypes", BreakType.values());
    }
    
    // ==================== НАВЧАЛЬНИЙ КАЛЕНДАР (РІК, СЕМЕСТРИ, КАНІКУЛИ, ВИХІДНІ) ====================

    @PostMapping("/settings/academic-year/save")
    @Transactional
    public String saveAcademicYear(@RequestParam(required = false) Integer yearId,
                                   @RequestParam String name,
                                   @RequestParam LocalDate yearStart,
                                   @RequestParam LocalDate yearEnd,
                                   @RequestParam LocalDate term1Start,
                                   @RequestParam LocalDate term1End,
                                   @RequestParam LocalDate term2Start,
                                   @RequestParam LocalDate term2End,
                                   @RequestParam(value = "setActive", defaultValue = "true") Boolean setActive,
                                   @RequestParam(value = "syncExistingSlots", defaultValue = "false") Boolean syncExistingSlots,
                                   HttpSession session) {
        if (!isAdminSession(session)) return "redirect:/login";
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        try {
            AcademicYear saved = academicCalendarService.saveOrUpdateAcademicYear(
                    school.getId(),
                    yearId,
                    name,
                    yearStart,
                    yearEnd,
                    term1Start,
                    term1End,
                    term2Start,
                    term2End,
                    Boolean.TRUE.equals(setActive)
            );

            if (Boolean.TRUE.equals(saved.getIsActive())) {
                school.setSemesterStartDate(term1Start);
                school.setSemesterEndDate(term2End);
                schoolRepository.save(school);
            }

            if (Boolean.TRUE.equals(syncExistingSlots)) {
                settingsService.syncSlotsWithSemesterDates(school);
            }

            sendAudit(school, (yearId == null ? "Створено навчальний рік: " : "Оновлено дати навчального року: ")
                    + saved.getName() + " (" + yearStart + " — " + yearEnd + "), зимові канікули згенеровано автоматично.");

            return "redirect:/admin/dashboard?activeTab=settings&saved=academic_year";
        } catch (IllegalArgumentException ex) {
            return "redirect:/admin/dashboard?activeTab=settings&error=invalid_calendar";
        }
    }

    @PostMapping("/settings/academic-year/activate")
    @Transactional
    public String activateAcademicYear(@RequestParam Integer yearId, HttpSession session) {
        if (!isAdminSession(session)) return "redirect:/login";
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        AcademicYear target = academicYearRepository.findByIdAndSchoolId(yearId, school.getId()).orElse(null);
        if (target == null) {
            return "redirect:/admin/dashboard?activeTab=settings&error=not_found";
        }

        List<AcademicYear> allYears = academicYearRepository.findBySchoolIdOrderByStartDateDesc(school.getId());
        for (AcademicYear y : allYears) {
            y.setIsActive(Objects.equals(y.getId(), target.getId()));
        }
        academicYearRepository.saveAll(allYears);

        LocalDate sStart = target.getStartDate();
        LocalDate sEnd = target.getEndDate();
        if (target.getTerms() != null) {
            for (AcademicTerm t : target.getTerms()) {
                if (Integer.valueOf(1).equals(t.getTermNumber())) sStart = t.getStartDate();
                if (Integer.valueOf(2).equals(t.getTermNumber())) sEnd = t.getEndDate();
            }
        }
        school.setSemesterStartDate(sStart);
        school.setSemesterEndDate(sEnd);
        schoolRepository.save(school);

        sendAudit(school, "Активовано навчальний рік: " + target.getName() + ".");
        return "redirect:/admin/dashboard?activeTab=settings&saved=academic_year";
    }

    @PostMapping("/settings/academic-break/save")
    @Transactional
    public String saveAcademicBreak(@RequestParam Integer yearId,
                                    @RequestParam(required = false) Integer breakId,
                                    @RequestParam(required = false) String name,
                                    @RequestParam BreakType breakType,
                                    @RequestParam LocalDate startDate,
                                    @RequestParam LocalDate endDate,
                                    @RequestParam(value = "firstGradeOnly", defaultValue = "false") Boolean firstGradeOnly,
                                    HttpSession session) {
        if (!isAdminSession(session)) return "redirect:/login";
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        try {
            AcademicBreak saved = academicCalendarService.saveOrUpdateBreak(
                    school.getId(),
                    yearId,
                    breakId,
                    name,
                    breakType,
                    startDate,
                    endDate,
                    Boolean.TRUE.equals(firstGradeOnly)
            );

            String targetSuffix = saved.isForFirstGradeOnly() ? " [лише 1 клас]" : "";
            sendAudit(school, (breakId == null ? "Додано період календаря: " : "Відредаговано період календаря: ")
                    + saved.getName() + " (" + startDate + " — " + endDate + ")" + targetSuffix);

            return "redirect:/admin/dashboard?activeTab=settings&saved=academic_break";
        } catch (IllegalArgumentException ex) {
            return "redirect:/admin/dashboard?activeTab=settings&error=invalid_break";
        }
    }

    @PostMapping("/settings/academic-break/delete")
    @Transactional
    public String deleteAcademicBreak(@RequestParam Integer breakId, HttpSession session) {
        if (!isAdminSession(session)) return "redirect:/login";
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        try {
            academicCalendarService.deleteBreak(school.getId(), breakId);
            sendAudit(school, "Видалено період канікул/вихідного #" + breakId + ".");
        } catch (IllegalArgumentException ignored) {
        }

        return "redirect:/admin/dashboard?activeTab=settings&saved=break_deleted";
    }

    // ==================== НАЛАШТУВАННЯ СЕМЕСТРУ ТА ПАРНОСТІ ТИЖНІВ ====================

    @PostMapping("/settings/semester")
    @Transactional
    public String updateSemesterSettings(@RequestParam(required = false) LocalDate semesterStartDate,
                                         @RequestParam(required = false) LocalDate semesterEndDate,
                                         @RequestParam(value = "invertWeekParity", defaultValue = "false") Boolean invertWeekParity,
                                         @RequestParam(value = "syncExistingSlots", defaultValue = "false") Boolean syncExistingSlots,
                                         HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        int updatedSlots = settingsService.updateSemesterSettings(
                school,
                semesterStartDate,
                semesterEndDate,
                Boolean.TRUE.equals(invertWeekParity),
                Boolean.TRUE.equals(syncExistingSlots)
        );

        String periodInfo = (school.getSemesterStartDate() != null ? school.getSemesterStartDate() : "не задано")
                + " — "
                + (school.getSemesterEndDate() != null ? school.getSemesterEndDate() : "не задано");
        sendAudit(school, "Оновлено межі навчального семестру (" + periodInfo + ")"
                + (updatedSlots > 0 ? ", оновлено дат у слотах розкладу: " + updatedSlots : "") + ".");

        return "redirect:/admin/dashboard?activeTab=settings&saved=semester";
    }

    @PostMapping("/settings/semester/toggle-parity")
    @Transactional
    public String toggleSemesterParity(@RequestParam(defaultValue = "settings") String redirectTab,
                                       @RequestParam(required = false) LocalDate scheduleDate,
                                       HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        boolean nextInvert = !Boolean.TRUE.equals(school.getInvertWeekParity());
        school.setInvertWeekParity(nextInvert);
        schoolRepository.save(school);

        LocalDate refDate = (scheduleDate != null) ? scheduleDate : LocalDate.now();
        String currentLabel = school.isNumeratorWeek(refDate) ? "Чисельник" : "Знаменник";
        sendAudit(school, "Змінено порядок чергування тижнів. Обраний тиждень встановлено як: " + currentLabel + ".");

        String safeTab = "schedule".equals(redirectTab) ? "schedule" : "settings";
        String dateParam = (scheduleDate != null && "schedule".equals(safeTab)) ? "&scheduleDate=" + scheduleDate : "";
        return "redirect:/admin/dashboard?activeTab=" + safeTab + dateParam + "&saved=parity";
    }

    @PostMapping("/settings/semester/sync-slots")
    @Transactional
    public String syncSlotsWithSemester(HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        int count = settingsService.syncSlotsWithSemesterDates(school);
        sendAudit(school, "Масово оновлено дати дії слотів розкладу під межі семестру (оновлено слотів: " + count + ").");

        return "redirect:/admin/dashboard?activeTab=settings&saved=semester_sync";
    }

    // ==================== ЗМІНИ НАВЧАННЯ ТА РОЗКЛАД ДЗВІНКІВ ====================

    @PostMapping("/settings/shifts/save")
    @Transactional
    public String saveSchoolShift(@RequestParam(required = false) Integer id,
                                  @RequestParam String name,
                                  @RequestParam(required = false) Integer sortOrder,
                                  @RequestParam(value = "isDefault", defaultValue = "false") Boolean isDefault,
                                  HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        SchoolShift saved = settingsService.saveOrUpdateShift(school, id, name, sortOrder, Boolean.TRUE.equals(isDefault));
        if (saved == null) {
            return "redirect:/admin/dashboard?activeTab=settings&error=invalid_shift";
        }

        sendAudit(school, (id == null ? "Створено зміну навчання: " : "Оновлено зміну навчання: ") + saved.getName() + ".");
        return "redirect:/admin/dashboard?activeTab=settings&saved=shift";
    }

    @PostMapping("/settings/shifts/delete")
    @Transactional
    public String deleteSchoolShift(@RequestParam Integer id, HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        String shiftName = schoolShiftRepository.findByIdAndSchoolId(id, school.getId())
                .map(SchoolShift::getName)
                .orElse("");

        String errorCode = settingsService.deleteShift(school, id);
        if (errorCode != null) {
            return "redirect:/admin/dashboard?activeTab=settings&error=" + errorCode;
        }

        sendAudit(school, "Видалено зміну навчання: " + shiftName + ".");
        return "redirect:/admin/dashboard?activeTab=settings&saved=shift_deleted";
    }

    @PostMapping("/settings/bells/save")
    @Transactional
    public String saveSchoolBell(@RequestParam(required = false) Integer id,
                                 @RequestParam(required = false) Integer shiftId,
                                 @RequestParam Integer lessonNumber,
                                 @RequestParam LocalTime startTime,
                                 @RequestParam LocalTime endTime,
                                 @RequestParam(required = false) String shiftName,
                                 HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        boolean ok = settingsService.saveOrUpdateBell(school, shiftId, id, lessonNumber, startTime, endTime, shiftName);
        if (!ok) {
            return "redirect:/admin/dashboard?activeTab=settings&error=invalid_bell";
        }

        String resolvedShiftLabel = (shiftId != null)
                ? schoolShiftRepository.findByIdAndSchoolId(shiftId, school.getId()).map(s -> " [" + s.getName() + "]").orElse("")
                : "";

        sendAudit(school, (id == null ? "Додано дзвінок уроку №" : "Оновлено дзвінок уроку №")
                + lessonNumber + " (" + startTime + " – " + endTime + ")" + resolvedShiftLabel + ".");

        return "redirect:/admin/dashboard?activeTab=settings&saved=bell";
    }

    @PostMapping("/settings/bells/delete")
    @Transactional
    public String deleteSchoolBell(@RequestParam Integer id, HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        schoolBellRepository.findByIdAndSchoolId(id, school.getId()).ifPresent(bell -> {
            int num = bell.getLessonNumber();
            schoolBellRepository.delete(bell);
            sendAudit(school, "Видалено дзвінок уроку №" + num + ".");
        });

        return "redirect:/admin/dashboard?activeTab=settings&saved=bell_deleted";
    }

    // ==================== РОЗКЛАД ====================

    @PostMapping("/schedule/save")
    @Transactional
    public String saveScheduleSlot(@RequestParam(required = false) Integer id,
                                   @RequestParam Integer enrollmentId,
                                   @RequestParam(required = false) Integer shiftId,
                                   @RequestParam DayOfWeek dayOfWeek,
                                   @RequestParam LocalTime startTime,
                                   @RequestParam LocalTime endTime,
                                   @RequestParam(required = false) Integer lessonNumber,
                                   @RequestParam(required = false) String room,
                                   @RequestParam(defaultValue = "EVERY") String weekParity,
                                   @RequestParam(required = false) LocalDate validFrom,
                                   @RequestParam(required = false) LocalDate validTo,
                                   HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        Enrollment enrollment = enrollmentRepository.findByIdAndSchoolId(enrollmentId, school.getId()).orElse(null);
        if (enrollment == null || !endTime.isAfter(startTime)) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=invalid_slot";
        }

        if (validFrom != null && validTo != null && validTo.isBefore(validFrom)) {
            validTo = validFrom;
        }

        boolean isNew = (id == null);
        ScheduleSlot slot = isNew
                ? new ScheduleSlot()
                : scheduleSlotRepository.findByIdAndSchoolId(id, school.getId()).orElse(null);
        if (slot == null) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=not_found";
        }

        String normalizedParity = ScheduleSlot.normalizeParity(weekParity);
        String normalizedRoom = (room != null && !room.isBlank()) ? room.trim().toLowerCase() : null;

        String conflictCode = checkSlotConflict(
                school,
                enrollment,
                dayOfWeek,
                startTime,
                endTime,
                normalizedParity,
                normalizedRoom,
                validFrom,
                validTo,
                slot.getId()
        );
        if (conflictCode != null) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=" + conflictCode;
        }

        slot.setSchool(school);
        slot.setEnrollment(enrollment);
        slot.setDayOfWeek(dayOfWeek);
        slot.setStartTime(startTime);
        slot.setEndTime(endTime);
        slot.setLessonNumber(lessonNumber);
        slot.setRoom(room != null && !room.isBlank() ? room.trim() : null);
        if (slot.getLessonType() == null || slot.getLessonType().isBlank()) {
            slot.setLessonType("PRACTICAL");
        }
        slot.setWeekParity(normalizedParity);
        slot.setValidFrom(validFrom);
        slot.setValidTo(validTo);
        slot.setIsActive(true);

        scheduleSlotRepository.save(slot);
        scheduleNotificationPublisher.notifyScheduleSlotChanged(slot, isNew ? "Новий урок" : "Зміна");

        String parityLabel = switch (normalizedParity) {
            case ScheduleSlot.PARITY_NUMERATOR -> " [Чисельник]";
            case ScheduleSlot.PARITY_DENOMINATOR -> " [Знаменник]";
            default -> "";
        };

        sendAudit(school, (isNew ? "Додано слот розкладу: " : "Оновлено слот розкладу: ")
                + enrollment.getTargetDisplayName() + " — " + enrollment.getSubject().getName()
                + " (" + dayOfWeek + " " + startTime + "-" + endTime + ")" + parityLabel);

        return "redirect:/admin/dashboard?activeTab=schedule&saved=schedule";
    }

    @PostMapping("/schedule/duplicate")
    @Transactional
    public String duplicateScheduleSlot(@RequestParam Integer sourceSlotId,
                                        @RequestParam DayOfWeek targetDayOfWeek,
                                        @RequestParam(required = false) Integer targetLessonNumber,
                                        @RequestParam(required = false) LocalTime targetStartTime,
                                        @RequestParam(required = false) LocalTime targetEndTime,
                                        @RequestParam(required = false) String targetWeekParity,
                                        HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        ScheduleSlot source = scheduleSlotRepository.findByIdAndSchoolId(sourceSlotId, school.getId()).orElse(null);
        if (source == null || source.getEnrollment() == null) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=not_found";
        }

        LocalTime start = (targetStartTime != null) ? targetStartTime : source.getStartTime();
        LocalTime end = (targetEndTime != null) ? targetEndTime : source.getEndTime();
        Integer lessonNum = (targetLessonNumber != null) ? targetLessonNumber : source.getLessonNumber();
        String parity = (targetWeekParity != null && !targetWeekParity.isBlank())
                ? ScheduleSlot.normalizeParity(targetWeekParity)
                : source.getNormalizedParity();

        if (!end.isAfter(start)) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=invalid_slot";
        }

        String normalizedRoom = (source.getRoom() != null && !source.getRoom().isBlank())
                ? source.getRoom().trim().toLowerCase()
                : null;

        String conflictCode = checkSlotConflict(
                school,
                source.getEnrollment(),
                targetDayOfWeek,
                start,
                end,
                parity,
                normalizedRoom,
                source.getValidFrom(),
                source.getValidTo(),
                null
        );
        if (conflictCode != null) {
            return "redirect:/admin/dashboard?activeTab=schedule&error=" + conflictCode;
        }

        ScheduleSlot copy = new ScheduleSlot();
        copy.setSchool(school);
        copy.setEnrollment(source.getEnrollment());
        copy.setDayOfWeek(targetDayOfWeek);
        copy.setStartTime(start);
        copy.setEndTime(end);
        copy.setLessonNumber(lessonNum);
        copy.setRoom(source.getRoom());
        copy.setLessonType(source.getLessonType() != null && !source.getLessonType().isBlank()
                ? source.getLessonType()
                : "PRACTICAL");
        copy.setWeekParity(parity);
        copy.setValidFrom(source.getValidFrom());
        copy.setValidTo(source.getValidTo());
        copy.setIsActive(true);

        scheduleSlotRepository.save(copy);
        scheduleNotificationPublisher.notifyScheduleSlotChanged(copy, "Новий урок");

        sendAudit(school, "Продубльовано слот розкладу: "
                + source.getEnrollment().getTargetDisplayName() + " — " + source.getEnrollment().getSubject().getName()
                + " на " + targetDayOfWeek + " (" + start + "-" + end + ").");

        return "redirect:/admin/dashboard?activeTab=schedule&saved=schedule_duplicated";
    }

    @PostMapping("/schedule/split-parity")
    @Transactional
    public String splitSlotParity(@RequestParam Integer id,
                                  @RequestParam(defaultValue = "NUMERATOR") String targetParity,
                                  HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        scheduleSlotRepository.findByIdAndSchoolId(id, school.getId()).ifPresent(slot -> {
            String normalized = ScheduleSlot.normalizeParity(targetParity);
            if (!ScheduleSlot.PARITY_EVERY.equals(normalized)) {
                slot.setWeekParity(normalized);
                scheduleSlotRepository.save(slot);
                scheduleNotificationPublisher.notifyScheduleSlotChanged(slot, "Зміна парності");
                String label = ScheduleSlot.PARITY_NUMERATOR.equals(normalized) ? "Чисельник" : "Знаменник";
                sendAudit(school, "Переведено слот розкладу #" + id + " у режим: " + label + ".");
            }
        });

        return "redirect:/admin/dashboard?activeTab=schedule&saved=schedule_split";
    }

    @PostMapping("/schedule/delete")
    @Transactional
    public String deleteScheduleSlot(@RequestParam Integer id, HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        scheduleSlotRepository.findByIdAndSchoolId(id, school.getId()).ifPresent(slot -> {
            slot.setIsActive(false);
            scheduleSlotRepository.save(slot);
            scheduleNotificationPublisher.notifyScheduleSlotChanged(slot, "Скасування уроку");
            sendAudit(school, "Видалено слот розкладу #" + id + ".");
        });

        return "redirect:/admin/dashboard?activeTab=schedule";
    }

    // ==================== ЗАМІНИ ВИКЛАДАЧІВ ====================

    @PostMapping("/substitution/save")
    @Transactional
    public String saveSubstitution(@RequestParam Integer enrollmentId,
                                   @RequestParam Integer substituteTeacherId,
                                   @RequestParam LocalDate startDate,
                                   @RequestParam LocalDate endDate,
                                   @RequestParam(required = false) String reason,
                                   HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        Enrollment enrollment = enrollmentRepository.findByIdAndSchoolId(enrollmentId, school.getId()).orElse(null);
        User substituteTeacher = userRepository.findByIdAndSchoolId(substituteTeacherId, school.getId()).orElse(null);

        if (enrollment == null || substituteTeacher == null) {
            return "redirect:/admin/dashboard?activeTab=substitutions&error=not_found";
        }

        if (endDate.isBefore(startDate)) {
            endDate = startDate;
        }

        User originalTeacher = enrollment.getTeacher();

        TeacherSubstitution sub = new TeacherSubstitution();
        sub.setSchool(school);
        sub.setEnrollment(enrollment);
        sub.setOriginalTeacher(originalTeacher);
        sub.setSubstituteTeacher(substituteTeacher);
        sub.setStartDate(startDate);
        sub.setEndDate(endDate);
        sub.setReason(reason != null && !reason.isBlank() ? reason.trim() : null);

        substitutionRepository.save(sub);
        scheduleNotificationPublisher.notifySubstitutionAssigned(sub);

        String periodStr = startDate.equals(endDate)
                ? startDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                : startDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + " – " + endDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));

        sendAudit(school, String.format(
                "Призначено тимчасову заміну (%s): курс «%s — %s», основний викладач: %s, замісник: %s.",
                periodStr,
                enrollment.getTargetDisplayName(),
                enrollment.getSubject().getName(),
                originalTeacher != null ? originalTeacher.getFullName() : "—",
                substituteTeacher.getFullName()
        ));

        return "redirect:/admin/dashboard?activeTab=substitutions&saved=substitution";
    }

    @PostMapping("/substitution/cancel")
    @Transactional
    public String cancelSubstitution(@RequestParam Integer id, HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        substitutionRepository.findById(id).ifPresent(sub -> {
            if ((sub.getSchool() != null && school.getId().equals(sub.getSchool().getId()))
                    || (sub.getEnrollment() != null && sub.getEnrollment().getSchool() != null
                    && school.getId().equals(sub.getEnrollment().getSchool().getId()))) {
                LocalDate yesterday = LocalDate.now().minusDays(1);
                if (sub.getEndDate() == null || !sub.getEndDate().isBefore(LocalDate.now())) {
                    sub.setEndDate(yesterday.isBefore(sub.getStartDate()) ? sub.getStartDate() : yesterday);
                    substitutionRepository.save(sub);
                    scheduleNotificationPublisher.notifySubstitutionCancelled(sub, false);
                    sendAudit(school, "Достроково завершено заміну #" + id + " для курсу «"
                            + sub.getEnrollment().getTargetDisplayName() + "».");
                }
            }
        });

        return "redirect:/admin/dashboard?activeTab=substitutions";
    }

    @PostMapping("/substitution/delete")
    @Transactional
    public String deleteSubstitution(@RequestParam Integer id, HttpSession session) {
        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        substitutionRepository.findById(id).ifPresent(sub -> {
            if ((sub.getSchool() != null && school.getId().equals(sub.getSchool().getId()))
                    || (sub.getEnrollment() != null && sub.getEnrollment().getSchool() != null
                    && school.getId().equals(sub.getEnrollment().getSchool().getId()))) {
                scheduleNotificationPublisher.notifySubstitutionCancelled(sub, true);
                substitutionRepository.delete(sub);
                sendAudit(school, "Видалено запис про заміну #" + id + ".");
            }
        });

        return "redirect:/admin/dashboard?activeTab=substitutions";
    }

    // ==================== НАЛАШТУВАННЯ ЗАКЛАДУ ТА ДОВІДНИКИ ====================

    @PostMapping("/settings/school")
    @Transactional
    public String updateSchoolSettings(@RequestParam String name,
                                       @RequestParam(required = false) String shortName,
                                       @RequestParam(required = false) String city,
                                       @RequestParam(defaultValue = "GENERAL") String schoolType,
                                       @RequestParam(defaultValue = "Класний керівник") String curatorLabel,
                                       @RequestParam(defaultValue = "Клас / Група") String groupLabel,
                                       @RequestParam(defaultValue = "Урок") String lessonLabel,
                                       @RequestParam(defaultValue = "GROUP") String defaultTeachingFormat,
                                       @RequestParam(defaultValue = "12") Integer maxGrade,
                                       HttpSession session) {
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        school.setName(name.trim());
        school.setShortName(shortName != null && !shortName.isBlank() ? shortName.trim() : null);
        school.setCity(city != null && !city.isBlank() ? city.trim() : null);
        school.setSchoolType(SchoolType.valueOf(schoolType));
        school.setCuratorLabel(curatorLabel.trim());
        school.setGroupLabel(groupLabel.trim());
        school.setLessonLabel(lessonLabel.trim());
        school.setDefaultTeachingFormat("INDIVIDUAL".equalsIgnoreCase(defaultTeachingFormat) ? "INDIVIDUAL" : "GROUP");
        school.setMaxGrade(maxGrade != null && maxGrade >= 1 ? maxGrade : 12);

        schoolRepository.save(school);
        sendAudit(school, "Оновлено загальні налаштування та термінологію закладу «" + school.getName() + "».");

        return "redirect:/admin/dashboard?activeTab=settings&saved=school";
    }

    @PostMapping("/settings/lesson-type/save")
    @Transactional
    public String saveLessonType(@RequestParam(required = false) Integer id,
                                 @RequestParam String name,
                                 @RequestParam String shortName,
                                 @RequestParam(defaultValue = "primary") String badgeColor,
                                 @RequestParam(defaultValue = "fa-book-open") String iconClass,
                                 @RequestParam(defaultValue = "1.0") Double weight,
                                 @RequestParam(value = "isSummary", defaultValue = "false") Boolean isSummary,
                                 @RequestParam(value = "isDefault", defaultValue = "false") Boolean isDefault,
                                 @RequestParam(value = "isActive", defaultValue = "false") Boolean isActive,
                                 HttpSession session) {
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        boolean isNew = (id == null);
        SchoolLessonType lt = isNew
                ? new SchoolLessonType()
                : lessonTypeRepository.findById(id).orElse(new SchoolLessonType());

        if (!isNew && lt.getSchool() != null && !lt.getSchool().getId().equals(school.getId())) {
            return "redirect:/admin/dashboard?activeTab=settings";
        }

        lt.setSchool(school);
        if (isNew) {
            String generatedCode = settingsService.generateUniqueCode(
                    name,
                    candidate -> lessonTypeRepository.findBySchoolIdAndCode(school.getId(), candidate).isPresent()
            );
            lt.setCode(generatedCode);

            int nextSortOrder = lessonTypeRepository.findAll().stream()
                    .filter(item -> item.getSchool() != null && school.getId().equals(item.getSchool().getId()))
                    .mapToInt(item -> item.getSortOrder() != null ? item.getSortOrder() : 0)
                    .max()
                    .orElse(0) + 1;
            lt.setSortOrder(nextSortOrder);
        }

        boolean effectiveSummary = Boolean.TRUE.equals(isSummary);
        boolean effectiveDefault = effectiveSummary || Boolean.TRUE.equals(isDefault);
        boolean effectiveActive = effectiveSummary || Boolean.TRUE.equals(isActive);

        lt.setName(name.trim());
        lt.setShortName(shortName.trim());
        lt.setBadgeColor(badgeColor.trim());
        lt.setIconClass(iconClass.trim());
        lt.setWeight(weight != null && weight > 0 ? weight : 1.0);
        lt.setIsSummary(effectiveSummary);
        lt.setIsDefault(effectiveDefault);
        lt.setIsActive(effectiveActive);

        lessonTypeRepository.save(lt);
        sendAudit(school, (isNew ? "Додано вид заняття: " : "Оновлено вид заняття: ") + lt.getName());

        return "redirect:/admin/dashboard?activeTab=settings&saved=lesson_type";
    }

    @PostMapping("/settings/lesson-type/delete")
    @Transactional
    public String deleteLessonType(@RequestParam Integer id, HttpSession session) {
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        SchoolLessonType lt = lessonTypeRepository.findById(id).orElse(null);
        if (lt == null || lt.getSchool() == null || !lt.getSchool().getId().equals(school.getId())) {
            return "redirect:/admin/dashboard?activeTab=settings&error=not_found";
        }

        if (Boolean.TRUE.equals(lt.getIsSummary())) {
            return "redirect:/admin/dashboard?activeTab=settings&error=summary_lesson_type";
        }

        boolean usedInSessions = lessonSessionRepository.existsByEnrollmentSchoolIdAndLessonType(school.getId(), lt.getCode());
        boolean usedInEnrollments = enrollmentLessonTypeRepository.countBySchoolLessonTypeId(lt.getId()) > 0;
        if (usedInSessions || usedInEnrollments) {
            return "redirect:/admin/dashboard?activeTab=settings&error=lesson_type_in_use";
        }

        String title = lt.getName();
        lessonTypeRepository.delete(lt);
        sendAudit(school, "Видалено вид заняття: " + title);

        return "redirect:/admin/dashboard?activeTab=settings&saved=lesson_type_deleted";
    }

    @PostMapping("/settings/group-type/save")
    @Transactional
    public String saveGroupType(@RequestParam(required = false) Integer id,
                                @RequestParam String name,
                                @RequestParam(defaultValue = "primary") String badgeColor,
                                @RequestParam(defaultValue = "fa-users") String iconClass,
                                @RequestParam(value = "isActive", defaultValue = "false") Boolean isActive,
                                HttpSession session) {
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        boolean isNew = (id == null);
        SchoolGroupType gt = isNew
                ? new SchoolGroupType()
                : groupTypeRepository.findById(id).orElse(new SchoolGroupType());

        if (!isNew && gt.getSchool() != null && !gt.getSchool().getId().equals(school.getId())) {
            return "redirect:/admin/dashboard?activeTab=settings";
        }

        gt.setSchool(school);
        if (isNew) {
            String generatedCode = settingsService.generateUniqueCode(
                    name,
                    candidate -> groupTypeRepository.findBySchoolIdAndCode(school.getId(), candidate).isPresent()
            );
            gt.setCode(generatedCode);

            int nextSortOrder = groupTypeRepository.findAll().stream()
                    .filter(item -> item.getSchool() != null && school.getId().equals(item.getSchool().getId()))
                    .mapToInt(item -> item.getSortOrder() != null ? item.getSortOrder() : 0)
                    .max()
                    .orElse(0) + 1;
            gt.setSortOrder(nextSortOrder);
        }

        gt.setName(name.trim());
        gt.setBadgeColor(badgeColor.trim());
        gt.setIconClass(iconClass.trim());
        gt.setIsActive(isActive);

        groupTypeRepository.save(gt);
        sendAudit(school, (isNew ? "Додано тип навчальної групи: " : "Оновлено тип навчальної групи: ") + gt.getName());

        return "redirect:/admin/dashboard?activeTab=settings&saved=group_type";
    }

    @PostMapping("/settings/group-type/delete")
    @Transactional
    public String deleteGroupType(@RequestParam Integer id, HttpSession session) {
        School school = resolveSchool(session);
        if (school == null) return "redirect:/login";

        groupTypeRepository.findById(id).ifPresent(gt -> {
            if (gt.getSchool().getId().equals(school.getId())) {
                String title = gt.getName();
                groupTypeRepository.delete(gt);
                sendAudit(school, "Видалено тип навчальної групи: " + title);
            }
        });
        return "redirect:/admin/dashboard?activeTab=settings";
    }

    // ==================== КОРИСТУВАЧІ ====================

    @PostMapping("/user/save")
    public String saveUser(@ModelAttribute User user,
                           @RequestParam(required = false) Integer parentId,
                           @RequestParam(required = false) List<Integer> childrenIds,
                           @RequestParam(value = "isActive", defaultValue = "false") Boolean isActive,
                           HttpSession session) {

        School school = resolveSchool(session);
        boolean isNewUser = (user.getId() == null);
        user.setIsActive(isActive);

        if ("SUPER_ADMIN".equals(user.getRole())) {
            user.setRole("STUDENT");
        }

        if (!isNewUser) {
            User existingUser = (school != null)
                    ? userRepository.findByIdAndSchoolId(user.getId(), school.getId()).orElse(null)
                    : userRepository.findById(user.getId()).orElse(null);

            if (existingUser == null) {
                return "redirect:/admin/dashboard?activeTab=users";
            }

            if ("ADMIN".equals(existingUser.getRole())) {
                if (!"ADMIN".equals(user.getRole()) || !Boolean.TRUE.equals(user.getIsActive())) {
                    List<User> admins = (school != null
                            ? userRepository.findBySchoolIdAndRole(school.getId(), "ADMIN")
                            : userRepository.findByRole("ADMIN"))
                            .stream()
                            .filter(User::getIsActive)
                            .collect(Collectors.toList());
                    if (admins.size() <= 1 && admins.contains(existingUser)) {
                        return "redirect:/admin/dashboard?activeTab=users&error=last_admin";
                    }
                }
            }
            user.setSchool(existingUser.getSchool());
        } else {
            if (school != null) {
                user.setSchool(school);
            }
            if (user.getIsActive() == null) {
                user.setIsActive(true);
            }
        }

        if (!"TEACHER".equals(user.getRole())) user.setSpecialization(null);

        if (user.getPassword() != null && !user.getPassword().trim().isEmpty()) {
            String hashedPassword = BCrypt.hashpw(user.getPassword(), BCrypt.gensalt());
            user.setPassword(hashedPassword);
        } else if (!isNewUser) {
            User existingUser = userRepository.findById(user.getId()).orElseThrow();
            user.setPassword(existingUser.getPassword());
        }

        User savedUser = userRepository.save(user);

        String actionUkr = isNewUser ? "Створено новий обліковий запис" : "Оновлено профіль";
        String roleUkr = switch (savedUser.getRole()) {
            case "ADMIN" -> "Адміністратора";
            case "TEACHER" -> "Вчителя";
            case "STUDENT" -> "Учня";
            case "PARENT" -> "Батьків";
            default -> "Користувача";
        };
        sendAudit(school, String.format("%s %s. Користувач: %s", actionUkr, roleUkr, savedUser.getFullName()));

        if ("STUDENT".equals(savedUser.getRole())) {
            String notificationMsg = isNewUser
                    ? "Вітаємо! Ваш обліковий запис успішно створено. Бажаємо натхнення та успіхів у навчанні!"
                    : "Адміністратор оновив ваші персональні дані або навчальний план.";

            rabbitTemplate.convertAndSend("student-notifications-queue",
                    savedUser.getId() + ":" + notificationMsg);
        }

        if ("STUDENT".equals(user.getRole())) {
            parentLinkRepository.findByStudentId(savedUser.getId()).ifPresent(parentLinkRepository::delete);
            if (parentId != null) {
                User parent = (school != null
                        ? userRepository.findByIdAndSchoolId(parentId, school.getId())
                        : userRepository.findById(parentId)).orElse(null);
                if (parent != null) {
                    ParentStudentLink link = new ParentStudentLink();
                    link.setStudent(savedUser);
                    link.setParent(parent);
                    parentLinkRepository.save(link);
                }
            }
        }

        if ("PARENT".equals(user.getRole())) {
            List<ParentStudentLink> existingLinks = parentLinkRepository.findByParentId(savedUser.getId());
            parentLinkRepository.deleteAll(existingLinks);
            if (childrenIds != null && !childrenIds.isEmpty()) {
                for (Integer childId : childrenIds) {
                    User child = (school != null
                            ? userRepository.findByIdAndSchoolId(childId, school.getId())
                            : userRepository.findById(childId)).orElse(null);
                    if (child != null) {
                        ParentStudentLink link = new ParentStudentLink();
                        link.setParent(savedUser);
                        link.setStudent(child);
                        parentLinkRepository.save(link);
                    }
                }
            }
        }

        return "redirect:/admin/dashboard?activeTab=users";
    }

    @PostMapping("/user/delete")
    @Transactional
    public String deleteUser(@RequestParam Integer id,
                             @RequestParam(required = false) Integer reassignTeacherId,
                             HttpSession session) {
        School school = resolveSchool(session);
        User user = (school != null
                ? userRepository.findByIdAndSchoolId(id, school.getId())
                : userRepository.findById(id)).orElse(null);
        if (user == null) return "redirect:/admin/dashboard?activeTab=users";

        if ("ADMIN".equals(user.getRole())) {
            List<User> admins = (school != null
                    ? userRepository.findBySchoolIdAndRole(school.getId(), "ADMIN")
                    : userRepository.findByRole("ADMIN"));
            long activeAdmins = admins.stream().filter(User::getIsActive).count();

            if (activeAdmins <= 1 && Boolean.TRUE.equals(user.getIsActive())) {
                return "redirect:/admin/dashboard?activeTab=users&error=last_admin";
            }
        }

        if ("TEACHER".equals(user.getRole())) {
            List<StudyGroup> curatedGroups = studyGroupRepository.findByCuratorIdAndIsActiveTrue(id);
            for (StudyGroup group : curatedGroups) {
                group.setCurator(null);
                studyGroupRepository.save(group);
            }

            List<Enrollment> enrollments = enrollmentRepository.findByTeacherId(id);
            if (!enrollments.isEmpty()) {
                if (reassignTeacherId != null) {
                    User newTeacher = (school != null
                            ? userRepository.findByIdAndSchoolId(reassignTeacherId, school.getId())
                            : userRepository.findById(reassignTeacherId)).orElseThrow();
                    for (Enrollment en : enrollments) {
                        en.setTeacher(newTeacher);
                        enrollmentRepository.save(en);
                    }
                } else {
                    for (Enrollment en : enrollments) {
                        List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                        lessonSessionRepository.deleteAll(sessions);
                    }
                    enrollmentRepository.deleteAll(enrollments);
                }
            }
        } else if ("STUDENT".equals(user.getRole())) {
            List<StudyGroup> studentGroups = studyGroupRepository.findActiveGroupsByStudentId(id);
            for (StudyGroup group : studentGroups) {
                group.getGroupStudents().removeIf(sgs -> sgs.getStudent() != null && sgs.getStudent().getId().equals(id));
                studyGroupRepository.save(group);
            }

            lessonRecordRepository.deleteByStudentId(id);

            List<Enrollment> enrollments = enrollmentRepository.findByStudentId(id);
            for (Enrollment en : enrollments) {
                List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                lessonSessionRepository.deleteAll(sessions);
            }
            enrollmentRepository.deleteAll(enrollments);
            parentLinkRepository.findByStudentId(id).ifPresent(parentLinkRepository::delete);
        } else if ("PARENT".equals(user.getRole())) {
            List<ParentStudentLink> links = parentLinkRepository.findByParentId(id);
            parentLinkRepository.deleteAll(links);
        }

        userRepository.deleteById(id);

        sendAudit(school, "Видалено обліковий запис. Користувач: " + user.getFullName() + " (" + user.getRole() + ")");

        return "redirect:/admin/dashboard?activeTab=users";
    }

    // ==================== КЛАСИ / ГРУПИ ====================

    @PostMapping("/group/save")
    @Transactional
    public String saveStudyGroup(@RequestParam(required = false) Integer id,
                                 @RequestParam String name,
                                 @RequestParam(defaultValue = "CLASS") String groupType,
                                 @RequestParam String academicYear,
                                 @RequestParam(required = false) Integer gradeLevel,
                                 @RequestParam(required = false) Integer curatorId,
                                 @RequestParam(required = false) Integer shiftId,
                                 @RequestParam(required = false) List<Integer> studentIds,
                                 @RequestParam(value = "isActive", defaultValue = "true") Boolean isActive,
                                 HttpSession session) {
        School school = resolveSchool(session);
        boolean isNew = (id == null);
        StudyGroup group;
        if (isNew) {
            group = new StudyGroup();
            group.setSchool(school);
        } else {
            group = (school != null
                    ? studyGroupRepository.findByIdAndSchoolIdWithStudents(id, school.getId())
                    : studyGroupRepository.findByIdWithStudents(id)).orElse(null);
            if (group == null) return "redirect:/admin/dashboard?activeTab=groups";
        }

        group.setName(name.trim());
        group.setGroupType(groupType.trim());
        group.setAcademicYear(academicYear.trim());
        if (gradeLevel != null) {
            group.setGradeLevel(gradeLevel);
        }
        group.setIsActive(isActive);

        if (curatorId != null) {
            User curator = (school != null
                    ? userRepository.findByIdAndSchoolId(curatorId, school.getId())
                    : userRepository.findById(curatorId)).orElse(null);
            group.setCurator(curator);
        } else {
            group.setCurator(null);
        }

        if (school != null) {
            SchoolShift targetShift = (shiftId != null)
                    ? schoolShiftRepository.findByIdAndSchoolId(shiftId, school.getId()).orElse(null)
                    : group.getShift();
            if (targetShift == null) {
                targetShift = settingsService.getOrCreateDefaultShift(school);
            }
            group.setShift(targetShift);
        }

        Set<User> members = new HashSet<>();
        if (studentIds != null && !studentIds.isEmpty()) {
            List<User> found = userRepository.findAllById(studentIds);
            if (school != null) {
                found = found.stream()
                        .filter(u -> u.getSchool() != null && u.getSchool().getId().equals(school.getId()))
                        .toList();
            }
            members.addAll(found);
        }
        group.setStudents(members);

        studyGroupRepository.save(group);

        String action = isNew ? "Створено навчальний клас/групу" : "Оновлено навчальний клас/групу";
        sendAudit(school, String.format("%s: %s (%s, учнів: %d)", action, group.getName(), group.getAcademicYear(), members.size()));

        return "redirect:/admin/dashboard?activeTab=groups";
    }

    @PostMapping("/group/delete")
    @Transactional
    public String deleteStudyGroup(@RequestParam Integer id, HttpSession session) {
        School school = resolveSchool(session);
        StudyGroup group = (school != null
                ? studyGroupRepository.findByIdAndSchoolId(id, school.getId())
                : studyGroupRepository.findById(id)).orElse(null);
        if (group != null) {
            List<StudyGroup> childSubgroups = studyGroupRepository.findByParentGroupIdOrderByNameAsc(id);
            for (StudyGroup sub : childSubgroups) {
                List<Enrollment> subEnrollments = enrollmentRepository.findByStudyGroupId(sub.getId());
                for (Enrollment en : subEnrollments) {
                    List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                    lessonSessionRepository.deleteAll(sessions);
                }
                enrollmentRepository.deleteAll(subEnrollments);
            }

            List<Enrollment> groupEnrollments = enrollmentRepository.findByStudyGroupId(id);
            for (Enrollment en : groupEnrollments) {
                List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                lessonSessionRepository.deleteAll(sessions);
            }
            enrollmentRepository.deleteAll(groupEnrollments);
            studyGroupRepository.delete(group);

            sendAudit(school, "Видалено навчальний клас/групу: " + group.getName());
        }
        return "redirect:/admin/dashboard?activeTab=groups";
    }

    @PostMapping("/group/split")
    @Transactional
    public String splitClassIntoSubgroups(@RequestParam Integer sourceGroupId, HttpSession session) {
        School school = resolveSchool(session);
        StudyGroup source = (school != null
                ? studyGroupRepository.findByIdAndSchoolIdWithStudents(sourceGroupId, school.getId())
                : studyGroupRepository.findByIdWithStudents(sourceGroupId)).orElse(null);
        if (source == null || source.getOnsiteStudents().size() < 2) {
            return "redirect:/admin/dashboard?activeTab=groups";
        }

        List<User> sortedStudents = new ArrayList<>(source.getOnsiteStudents());
        sortedStudents.sort(Comparator.comparing(User::getFullName));

        int mid = (sortedStudents.size() + 1) / 2;

        String subgroupCode = "SUBGROUP";
        if (school != null) {
            List<SchoolGroupType> activeTypes = groupTypeRepository.findBySchoolIdAndIsActiveTrueOrderBySortOrderAscIdAsc(school.getId());
            if (activeTypes.stream().noneMatch(t -> "SUBGROUP".equals(t.getCode())) && activeTypes.size() > 1) {
                subgroupCode = activeTypes.get(1).getCode();
            }
        }

        StudyGroup sub1 = new StudyGroup();
        sub1.setSchool(source.getSchool());
        sub1.setParentGroup(source);
        sub1.setName(source.getName() + " (Підгрупа 1)");
        sub1.setGroupType(subgroupCode);
        sub1.setAcademicYear(source.getAcademicYear());
        sub1.setGradeLevel(source.getGradeLevel());
        sub1.setCurator(source.getCurator());
        sub1.setShift(source.getShift());
        sub1.setStudents(new HashSet<>(sortedStudents.subList(0, mid)));
        studyGroupRepository.save(sub1);

        StudyGroup sub2 = new StudyGroup();
        sub2.setSchool(source.getSchool());
        sub2.setParentGroup(source);
        sub2.setName(source.getName() + " (Підгрупа 2)");
        sub2.setGroupType(subgroupCode);
        sub2.setAcademicYear(source.getAcademicYear());
        sub2.setGradeLevel(source.getGradeLevel());
        sub2.setCurator(source.getCurator());
        sub2.setShift(source.getShift());
        sub2.setStudents(new HashSet<>(sortedStudents.subList(mid, sortedStudents.size())));
        studyGroupRepository.save(sub2);

        sendAudit(school, "Клас/групу «" + source.getName() + "» поділено на дві підгрупи.");

        return "redirect:/admin/dashboard?activeTab=groups";
    }

    // ==================== ПРЕДМЕТИ ====================

    @PostMapping("/subject/save")
    public String saveSubject(@ModelAttribute Subject subject, HttpSession session) {
        School school = resolveSchool(session);
        boolean isNew = (subject.getId() == null);

        if (isNew) {
            if (school != null) subject.setSchool(school);
        } else {
            Subject existing = (school != null
                    ? subjectRepository.findByIdAndSchoolId(subject.getId(), school.getId())
                    : subjectRepository.findById(subject.getId())).orElse(null);
            if (existing == null) return "redirect:/admin/dashboard?activeTab=subjects";
            subject.setSchool(existing.getSchool());
        }

        subjectRepository.save(subject);

        String action = isNew ? "Створено новий предмет" : "Оновлено назву предмета";
        sendAudit(school, action + ": " + subject.getName());

        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    @PostMapping("/subject/delete")
    public String deleteSubject(@RequestParam Integer id, HttpSession session) {
        School school = resolveSchool(session);
        try {
            Subject subject = (school != null
                    ? subjectRepository.findByIdAndSchoolId(id, school.getId())
                    : subjectRepository.findById(id)).orElse(null);
            if (subject != null) {
                subjectRepository.deleteById(id);
                sendAudit(school, "Видалено предмет: " + subject.getName());
            }
        } catch (Exception ignored) {
        }
        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    // ==================== ПРИЗНАЧЕННЯ ====================

    @PostMapping("/enrollment/save")
    public String saveEnrollment(@RequestParam(required = false) Integer id,
                                 @RequestParam(required = false) Integer studentId,
                                 @RequestParam(required = false) Integer groupId,
                                 @RequestParam Integer teacherId,
                                 @RequestParam Integer subjectId,
                                 HttpSession session) {
        if (studentId == null && groupId == null) {
            return "redirect:/admin/dashboard?activeTab=enrollments";
        }

        School school = resolveSchool(session);
        boolean isNew = (id == null);
        Enrollment enrollment;
        if (isNew) {
            enrollment = new Enrollment();
            if (school != null) enrollment.setSchool(school);
        } else {
            enrollment = (school != null
                    ? enrollmentRepository.findByIdAndSchoolId(id, school.getId())
                    : enrollmentRepository.findById(id)).orElse(null);
            if (enrollment == null) return "redirect:/admin/dashboard?activeTab=enrollments";
        }

        User teacher = (school != null
                ? userRepository.findByIdAndSchoolId(teacherId, school.getId())
                : userRepository.findById(teacherId)).orElseThrow();
        Subject subject = (school != null
                ? subjectRepository.findByIdAndSchoolId(subjectId, school.getId())
                : subjectRepository.findById(subjectId)).orElseThrow();

        enrollment.setTeacher(teacher);
        enrollment.setSubject(subject);

        if (groupId != null) {
            StudyGroup group = (school != null
                    ? studyGroupRepository.findByIdAndSchoolId(groupId, school.getId())
                    : studyGroupRepository.findById(groupId)).orElseThrow();
            enrollment.setStudyGroup(group);
            enrollment.setStudent(null);
        } else {
            User student = (school != null
                    ? userRepository.findByIdAndSchoolId(studentId, school.getId())
                    : userRepository.findById(studentId)).orElseThrow();
            enrollment.setStudent(student);
            enrollment.setStudyGroup(null);
        }

        try {
            enrollmentRepository.save(enrollment);
            String action = isNew ? "Створено нове призначення" : "Оновлено призначення";
            String targetType = enrollment.isGroupEnrollment() ? "Група" : "Учень";
            sendAudit(school, String.format("%s. %s: %s, Вчитель: %s, Предмет: %s",
                    action, targetType, enrollment.getTargetDisplayName(), teacher.getFullName(), subject.getName()));
        } catch (Exception ignored) {
        }

        return "redirect:/admin/dashboard?activeTab=enrollments";
    }

    @PostMapping("/enrollment/delete")
    public String deleteEnrollment(@RequestParam Integer id, HttpSession session) {
        School school = resolveSchool(session);
        Enrollment enrollment = (school != null
                ? enrollmentRepository.findByIdAndSchoolId(id, school.getId())
                : enrollmentRepository.findById(id)).orElse(null);
        if (enrollment != null) {
            String targetName = enrollment.getTargetDisplayName();
            String teacherName = enrollment.getTeacherDisplayName();
            String subjectName = enrollment.getSubject().getName();
            enrollmentRepository.deleteById(id);

            sendAudit(school, String.format("Скасовано призначення. Кому: %s, Вчитель: %s, Предмет: %s",
                    targetName, teacherName, subjectName));
        }
        return "redirect:/admin/dashboard?activeTab=enrollments";
    }
}