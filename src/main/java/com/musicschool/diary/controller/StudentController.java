package com.musicschool.diary.controller;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.StudentReportCard;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.StudentReportCardRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/student")
public class StudentController {

    private final LessonRecordRepository recordRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final StudyGroupRepository groupRepo;
    private final NotificationRepository notificationRepo;
    private final ScheduleSlotRepository scheduleSlotRepo;
    private final TeacherSubstitutionRepository substitutionRepo;
    private final StudentReportCardRepository reportCardRepo;

    public StudentController(LessonRecordRepository recordRepo,
                             EnrollmentRepository enrollmentRepo,
                             StudyGroupRepository groupRepo,
                             NotificationRepository notificationRepo,
                             ScheduleSlotRepository scheduleSlotRepo,
                             TeacherSubstitutionRepository substitutionRepo,
                             StudentReportCardRepository reportCardRepo) {
        this.recordRepo = recordRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.groupRepo = groupRepo;
        this.notificationRepo = notificationRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.substitutionRepo = substitutionRepo;
        this.reportCardRepo = reportCardRepo;
    }

    @GetMapping("/gradebook")
    public String gradebook(
            @RequestParam(required = false) Integer cardId,
            @RequestParam(defaultValue = "subject") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"STUDENT".equals(user.getRole())) {
            return "redirect:/login";
        }

        model.addAttribute("studentName", user.getFullName());
        model.addAttribute("school", user.getSchool());
        model.addAttribute("myGroups", groupRepo.findActiveGroupsByStudentId(user.getId()));

        List<Notification> unreadNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(user.getId());
        model.addAttribute("unreadNotifications", unreadNotes);
        model.addAttribute("notificationsCount", unreadNotes.size());

        // Опубліковані офіційні табелі навчальних досягнень
        List<StudentReportCard> publishedReportCards = reportCardRepo.findPublishedByStudentIdWithDetails(user.getId());
        StudentReportCard selectedReportCard = null;
        if (!publishedReportCards.isEmpty()) {
            if (cardId != null) {
                selectedReportCard = publishedReportCards.stream()
                        .filter(rc -> Objects.equals(rc.getId(), cardId))
                        .findFirst()
                        .orElse(publishedReportCards.get(0));
            } else {
                selectedReportCard = publishedReportCards.get(0);
            }
        }
        model.addAttribute("publishedReportCards", publishedReportCards);
        model.addAttribute("selectedReportCard", selectedReportCard);

        // Поточна успішність по предметах з електронних журналів
        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(user.getId());
        List<StudentPerformanceDTO> reportCard = new ArrayList<>();

        for (Enrollment en : enrollments) {
            List<LessonRecord> records = recordRepo.findByEnrollmentIdAndStudentIdOrderByLessonDateAsc(en.getId(), user.getId());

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

            List<LessonRecord> conductedRecords = records.stream()
                    .filter(r -> !isPlannedRecord(r))
                    .collect(Collectors.toList());
            long presentCount = conductedRecords.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsPresent()))
                    .count();
            int attendancePct = !conductedRecords.isEmpty()
                    ? (int) Math.round((presentCount * 100.0) / conductedRecords.size())
                    : 0;

            String subjectDisplay = en.isGroupEnrollment()
                    ? en.getSubject().getName() + " [" + en.getStudyGroup().getName() + "]"
                    : en.getSubject().getName();

            reportCard.add(new StudentPerformanceDTO(
                    en.getId(),
                    en.getTeacher().getFullName(),
                    subjectDisplay,
                    String.format("%.1f", avg),
                    color,
                    records.size(),
                    allGrades,
                    attendancePct
            ));
        }

        Comparator<StudentPerformanceDTO> comparator = switch (sort) {
            case "attendance" -> Comparator.comparingInt(StudentPerformanceDTO::getAttendancePct);
            case "grade" -> Comparator.comparingDouble(dto ->
                    Double.parseDouble(dto.getAverageGrade().replace(',', '.'))
            );
            default -> Comparator.comparing(StudentPerformanceDTO::getSubject)
                    .thenComparing(StudentPerformanceDTO::getStudentName);
        };

        if ("desc".equalsIgnoreCase(dir)) {
            comparator = comparator.reversed();
        }
        reportCard.sort(comparator);

        model.addAttribute("reportCard", reportCard);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "student-gradebook";
    }

    @GetMapping("/report-card/print")
    public String printReportCard(@RequestParam Integer cardId,
                                  HttpSession session,
                                  Model model) {
        User user = (User) session.getAttribute("user");
        if (user == null || !"STUDENT".equals(user.getRole())) {
            return "redirect:/login";
        }

        StudentReportCard card = reportCardRepo.findByIdWithFullDetails(cardId).orElse(null);
        if (card == null
                || card.getStudent() == null
                || !Objects.equals(card.getStudent().getId(), user.getId())
                || !card.isPublished()) {
            return "redirect:/student/gradebook";
        }

        String curatorName = (card.getStudyGroup() != null && card.getStudyGroup().getCurator() != null)
                ? card.getStudyGroup().getCurator().getFullName()
                : "";

        model.addAttribute("reportCards", List.of(card));
        model.addAttribute("school", card.getSchool() != null ? card.getSchool() : user.getSchool());
        model.addAttribute("academicYear", card.getAcademicYear());
        model.addAttribute("curatorName", curatorName);
        model.addAttribute("backUrl", "/student/gradebook?cardId=" + card.getId());

        return "report-card-print";
    }

    @GetMapping("/schedule")
    public String schedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session,
            Model model) {

        User user = (User) session.getAttribute("user");
        if (user == null || !"STUDENT".equals(user.getRole())) {
            return "redirect:/login";
        }

        LocalDate today = LocalDate.now();
        LocalDate referenceDate = (date != null) ? date : today;
        LocalDate weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(user.getId());
        List<StudentScheduleDayView> weekDays = buildStudentWeeklySchedule(enrollments, weekStart);

        long totalLessonsCount = weekDays.stream()
                .mapToLong(d -> d.getSlots().size())
                .sum();

        long substitutedLessonsCount = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(StudentScheduleSlotView::isSubstituted)
                .count();

        long totalMinutes = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(s -> s.getStartTime() != null && s.getEndTime() != null)
                .mapToLong(s -> Math.max(0, Duration.between(s.getStartTime(), s.getEndTime()).toMinutes()))
                .sum();

        String formattedDuration = (totalMinutes / 60) + " год " + (totalMinutes % 60) + " хв";

        boolean hasSundayLessons = weekDays.stream()
                .filter(d -> d.getDayOfWeek() == DayOfWeek.SUNDAY)
                .anyMatch(d -> !d.getSlots().isEmpty());

        List<Notification> unreadNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(user.getId());
        model.addAttribute("unreadNotifications", unreadNotes);
        model.addAttribute("notificationsCount", unreadNotes.size());

        model.addAttribute("studentName", user.getFullName());
        model.addAttribute("school", user.getSchool());
        model.addAttribute("myGroups", groupRepo.findActiveGroupsByStudentId(user.getId()));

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
        model.addAttribute("substitutedLessonsCount", substitutedLessonsCount);
        model.addAttribute("formattedDuration", formattedDuration);

        return "student-schedule";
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
        if (user == null || !"STUDENT".equals(user.getRole())) return "redirect:/login";

        model.addAttribute("studentName", user.getFullName());
        model.addAttribute("school", user.getSchool());
        model.addAttribute("myGroups", groupRepo.findActiveGroupsByStudentId(user.getId()));

        List<StudentReportCard> publishedReportCards = reportCardRepo.findPublishedByStudentIdWithDetails(user.getId());
        model.addAttribute("latestPublishedCard", publishedReportCards.isEmpty() ? null : publishedReportCards.get(0));

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(user.getId());
        model.addAttribute("myEnrollments", enrollments);

        LocalDate today = LocalDate.now();
        List<StudentScheduleDayView> currentWeekDays = buildStudentWeeklySchedule(enrollments, today);
        StudentScheduleDayView todaySchedule = currentWeekDays.stream()
                .filter(d -> d.getDate().equals(today))
                .findFirst()
                .orElse(null);
        model.addAttribute("todaySchedule", todaySchedule);

        boolean sortByStatus = "status".equals(sort);
        String sortProperty = switch (sort) {
            case "subject" -> "session.enrollment.subject.name";
            case "teacher" -> "session.enrollment.teacher.fullName";
            case "type" -> "session.lessonType";
            case "status" -> "session.lessonDate";
            case "grade" -> "grade";
            default -> "session.lessonDate";
        };

        Sort.Direction direction = sortByStatus
                ? Sort.Direction.DESC
                : (dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC);
        Sort sortObj = Sort.by(direction, sortProperty);

        LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
        LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

        List<LessonRecord> lessons = new ArrayList<>(
                recordRepo.findStudentRecordsWithFilters(user.getId(), enrollmentId, type, from, to, sortObj)
        );
        if (sortByStatus) {
            Comparator<LessonRecord> statusComparator = Comparator.comparingInt(this::getStatusSortOrder);
            if ("desc".equalsIgnoreCase(dir)) {
                statusComparator = statusComparator.reversed();
            }
            lessons.sort(statusComparator);
        }
        model.addAttribute("lessons", lessons);

        if (!lessons.isEmpty()) {
            double avg = lessons.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
            model.addAttribute("averageGrade", String.format("%.1f", avg));

            List<LessonRecord> conductedLessons = lessons.stream()
                    .filter(r -> !isPlannedRecord(r))
                    .collect(Collectors.toList());
            long present = conductedLessons.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = !conductedLessons.isEmpty()
                    ? (int) Math.round((present * 100.0) / conductedLessons.size())
                    : 0;

            model.addAttribute("attendancePct", attendancePct);
            model.addAttribute("totalLessons", lessons.size());

            String statusColor = "secondary";
            if (avg >= 10) statusColor = "success";
            else if (avg >= 7) statusColor = "primary";
            else if (avg >= 4) statusColor = "warning";
            else if (avg > 0) statusColor = "danger";
            model.addAttribute("statusColor", statusColor);
        } else {
            model.addAttribute("averageGrade", "0.0");
            model.addAttribute("attendancePct", 0);
            model.addAttribute("totalLessons", 0);
            model.addAttribute("statusColor", "secondary");
        }

        List<Notification> unreadNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(user.getId());
        model.addAttribute("unreadNotifications", unreadNotes);
        model.addAttribute("notificationsCount", unreadNotes.size());

        model.addAttribute("filterEnrollmentId", enrollmentId);
        model.addAttribute("filterDateFrom", dateFrom);
        model.addAttribute("filterDateTo", dateTo);
        model.addAttribute("filterType", type);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "student-dashboard";
    }

    private boolean isPlannedRecord(LessonRecord record) {
        return record != null && record.getSession() != null && record.getSession().isPlanned();
    }

    private int getStatusSortOrder(LessonRecord record) {
        if (isPlannedRecord(record)) {
            return 2; // Заплановано
        }
        return Boolean.TRUE.equals(record.getIsPresent()) ? 1 : 3; // 1 = Присутній, 3 = Відсутній
    }

    @GetMapping("/notification/read")
    public String markNotificationAsRead(@RequestParam Integer id, HttpSession session) {
        User user = (User) session.getAttribute("user");
        if (user == null || !"STUDENT".equals(user.getRole())) return "redirect:/login";

        notificationRepo.findById(id).ifPresent(notification -> {
            if (notification.getUserId().equals(user.getId())) {
                notification.setIsRead(true);
                notificationRepo.save(notification);
            }
        });

        return "redirect:/student/dashboard";
    }

    private List<StudentScheduleDayView> buildStudentWeeklySchedule(List<Enrollment> enrollments,
                                                                    LocalDate anyDateInWeek) {
        LocalDate weekStart = anyDateInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate today = LocalDate.now();

        Set<Integer> enrollmentIds = new LinkedHashSet<>();
        if (enrollments != null) {
            for (Enrollment en : enrollments) {
                if (en != null && en.getId() != null) {
                    enrollmentIds.add(en.getId());
                }
            }
        }

        List<Integer> idList = new ArrayList<>(enrollmentIds);
        List<ScheduleSlot> allSlots = idList.isEmpty()
                ? Collections.emptyList()
                : scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(idList);

        List<TeacherSubstitution> weekSubstitutions = idList.isEmpty()
                ? Collections.emptyList()
                : substitutionRepo.findActiveForEnrollmentsInRange(idList, weekStart, weekEnd);

        List<StudentScheduleDayView> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate currentDate = weekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();
            List<StudentScheduleSlotView> daySlots = new ArrayList<>();

            for (ScheduleSlot slot : allSlots) {
                if (!slot.isActiveOnDate(currentDate)) {
                    continue;
                }

                Enrollment en = slot.getEnrollment();
                if (en == null) {
                    continue;
                }

                TeacherSubstitution activeSub = weekSubstitutions.stream()
                        .filter(ts -> ts.getEnrollment() != null
                                && Objects.equals(ts.getEnrollment().getId(), en.getId())
                                && !currentDate.isBefore(ts.getStartDate())
                                && !currentDate.isAfter(ts.getEndDate()))
                        .findFirst()
                        .orElse(null);

                String primaryTeacherName = en.getTeacher() != null ? en.getTeacher().getFullName() : "";
                boolean substituted = (activeSub != null && activeSub.getSubstituteTeacher() != null);
                String effectiveTeacherName = substituted
                        ? activeSub.getSubstituteTeacher().getFullName()
                        : primaryTeacherName;
                String groupName = (en.isGroupEnrollment() && en.getStudyGroup() != null)
                        ? en.getStudyGroup().getName()
                        : null;

                daySlots.add(new StudentScheduleSlotView(
                        slot.getId(),
                        en.getId(),
                        slot.getLessonNumber(),
                        slot.getStartTime(),
                        slot.getEndTime(),
                        slot.getRoom(),
                        slot.getLessonType(),
                        en.getSubject() != null ? en.getSubject().getName() : "Предмет",
                        en.isGroupEnrollment(),
                        groupName,
                        effectiveTeacherName,
                        substituted,
                        substituted ? primaryTeacherName : null
                ));
            }

            daySlots.sort(Comparator
                    .comparing(StudentScheduleSlotView::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(StudentScheduleSlotView::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder())));

            days.add(new StudentScheduleDayView(
                    dow,
                    getUkrainianDayName(dow),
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

    public static class StudentScheduleDayView {
        private final DayOfWeek dayOfWeek;
        private final String dayName;
        private final LocalDate date;
        private final boolean today;
        private final List<StudentScheduleSlotView> slots;

        public StudentScheduleDayView(DayOfWeek dayOfWeek,
                                      String dayName,
                                      LocalDate date,
                                      boolean today,
                                      List<StudentScheduleSlotView> slots) {
            this.dayOfWeek = dayOfWeek;
            this.dayName = dayName;
            this.date = date;
            this.today = today;
            this.slots = slots;
        }

        public DayOfWeek getDayOfWeek() { return dayOfWeek; }
        public String getDayName() { return dayName; }
        public LocalDate getDate() { return date; }
        public boolean isToday() { return today; }
        public List<StudentScheduleSlotView> getSlots() { return slots; }
    }

    public static class StudentScheduleSlotView {
        private final Integer slotId;
        private final Integer enrollmentId;
        private final Integer lessonNumber;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final String room;
        private final String lessonType;
        private final String subjectName;
        private final boolean groupEnrollment;
        private final String groupName;
        private final String teacherName;
        private final boolean substituted;
        private final String originalTeacherName;

        public StudentScheduleSlotView(Integer slotId,
                                       Integer enrollmentId,
                                       Integer lessonNumber,
                                       LocalTime startTime,
                                       LocalTime endTime,
                                       String room,
                                       String lessonType,
                                       String subjectName,
                                       boolean groupEnrollment,
                                       String groupName,
                                       String teacherName,
                                       boolean substituted,
                                       String originalTeacherName) {
            this.slotId = slotId;
            this.enrollmentId = enrollmentId;
            this.lessonNumber = lessonNumber;
            this.startTime = startTime;
            this.endTime = endTime;
            this.room = room;
            this.lessonType = lessonType;
            this.subjectName = subjectName;
            this.groupEnrollment = groupEnrollment;
            this.groupName = groupName;
            this.teacherName = teacherName;
            this.substituted = substituted;
            this.originalTeacherName = originalTeacherName;
        }

        public Integer getSlotId() { return slotId; }
        public Integer getEnrollmentId() { return enrollmentId; }
        public Integer getLessonNumber() { return lessonNumber; }
        public LocalTime getStartTime() { return startTime; }
        public LocalTime getEndTime() { return endTime; }
        public String getRoom() { return room; }
        public String getLessonType() { return lessonType; }
        public String getSubjectName() { return subjectName; }
        public boolean isGroupEnrollment() { return groupEnrollment; }
        public String getGroupName() { return groupName; }
        public String getTeacherName() { return teacherName; }
        public boolean isSubstituted() { return substituted; }
        public String getOriginalTeacherName() { return originalTeacherName; }
    }
}