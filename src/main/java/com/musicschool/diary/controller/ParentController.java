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
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/parent")
public class ParentController {

    private final LessonRecordRepository recordRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final StudyGroupRepository groupRepo;
    private final ParentStudentLinkRepository parentLinkRepo;
    private final NotificationRepository notificationRepo;
    private final ScheduleSlotRepository scheduleSlotRepo;
    private final TeacherSubstitutionRepository substitutionRepo;

    public ParentController(LessonRecordRepository recordRepo,
                            EnrollmentRepository enrollmentRepo,
                            StudyGroupRepository groupRepo,
                            ParentStudentLinkRepository parentLinkRepo,
                            NotificationRepository notificationRepo,
                            ScheduleSlotRepository scheduleSlotRepo,
                            TeacherSubstitutionRepository substitutionRepo) {
        this.recordRepo = recordRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.groupRepo = groupRepo;
        this.parentLinkRepo = parentLinkRepo;
        this.notificationRepo = notificationRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.substitutionRepo = substitutionRepo;
    }

    @GetMapping("/gradebook")
    public String gradebook(
            @RequestParam(required = false) Integer childId,
            @RequestParam(defaultValue = "subject") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            HttpSession session,
            Model model) {

        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";

        model.addAttribute("parentName", parent.getFullName());

        List<ParentStudentLink> links = parentLinkRepo.findByParentId(parent.getId());
        if (links.isEmpty()) return "parent-no-children";

        List<User> children = links.stream().map(ParentStudentLink::getStudent).collect(Collectors.toList());
        model.addAttribute("children", children);

        User activeChild;
        if (childId != null) {
            activeChild = children.stream().filter(c -> c.getId().equals(childId)).findFirst().orElse(children.get(0));
        } else {
            activeChild = children.get(0);
        }
        model.addAttribute("selectedChildId", activeChild.getId());
        model.addAttribute("selectedChildName", activeChild.getFullName());
        model.addAttribute("childGroups", groupRepo.findActiveGroupsByStudentId(activeChild.getId()));

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(activeChild.getId());
        List<StudentPerformanceDTO> reportCard = new ArrayList<>();

        for (Enrollment en : enrollments) {
            List<LessonRecord> records = recordRepo.findByEnrollmentIdAndStudentIdOrderByLessonDateAsc(en.getId(), activeChild.getId());

            double avg = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
            String color = "secondary";
            if (avg >= 10) color = "success";
            else if (avg >= 7) color = "primary";
            else if (avg >= 4) color = "warning";
            else if (avg > 0) color = "danger";

            List<Integer> allGrades = records.stream().filter(r -> r.getGrade() != null).map(LessonRecord::getGrade).collect(Collectors.toList());
            long presentCount = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (!records.isEmpty()) ? (int) ((presentCount * 100) / records.size()) : 0;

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
            case "grade" -> Comparator.comparingDouble(dto -> Double.parseDouble(dto.getAverageGrade().replace(',', '.')));
            default -> Comparator.comparing(StudentPerformanceDTO::getSubject);
        };
        if ("desc".equalsIgnoreCase(dir)) comparator = comparator.reversed();
        reportCard.sort(comparator);

        model.addAttribute("reportCard", reportCard);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "parent-gradebook";
    }

    @GetMapping("/schedule")
    public String schedule(
            @RequestParam(required = false) Integer childId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpSession session,
            Model model) {

        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";

        model.addAttribute("parentName", parent.getFullName());

        List<ParentStudentLink> links = parentLinkRepo.findByParentId(parent.getId());
        if (links.isEmpty()) return "parent-no-children";

        List<User> children = links.stream().map(ParentStudentLink::getStudent).collect(Collectors.toList());
        model.addAttribute("children", children);

        User activeChild;
        if (childId != null) {
            activeChild = children.stream().filter(c -> c.getId().equals(childId)).findFirst().orElse(children.get(0));
        } else {
            activeChild = children.get(0);
        }
        model.addAttribute("selectedChildId", activeChild.getId());
        model.addAttribute("selectedChildName", activeChild.getFullName());
        model.addAttribute("childGroups", groupRepo.findActiveGroupsByStudentId(activeChild.getId()));

        LocalDate today = LocalDate.now();
        LocalDate referenceDate = (date != null) ? date : today;
        LocalDate weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(activeChild.getId());
        List<ChildScheduleDayView> weekDays = buildChildWeeklySchedule(enrollments, weekStart);

        long totalLessonsCount = weekDays.stream()
                .mapToLong(d -> d.getSlots().size())
                .sum();

        long substitutedLessonsCount = weekDays.stream()
                .flatMap(d -> d.getSlots().stream())
                .filter(ChildScheduleSlotView::isSubstituted)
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

        List<Notification> childNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(activeChild.getId());
        model.addAttribute("unreadNotifications", childNotes);
        model.addAttribute("notificationsCount", childNotes.size());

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

        return "parent-schedule";
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) Integer childId,
            @RequestParam(required = false) Integer enrollmentId,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "lessonDate") String sort,
            @RequestParam(defaultValue = "desc") String dir,
            HttpSession session,
            Model model) {

        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";

        model.addAttribute("parentName", parent.getFullName());

        List<ParentStudentLink> links = parentLinkRepo.findByParentId(parent.getId());
        if (links.isEmpty()) return "parent-no-children";

        List<User> children = links.stream().map(ParentStudentLink::getStudent).collect(Collectors.toList());
        model.addAttribute("children", children);

        User activeChild;
        if (childId != null) {
            activeChild = children.stream().filter(c -> c.getId().equals(childId)).findFirst().orElse(children.get(0));
        } else {
            activeChild = children.get(0);
        }
        model.addAttribute("selectedChildId", activeChild.getId());
        model.addAttribute("selectedChildName", activeChild.getFullName());
        model.addAttribute("childGroups", groupRepo.findActiveGroupsByStudentId(activeChild.getId()));

        List<Enrollment> enrollments = enrollmentRepo.findAllForStudent(activeChild.getId());
        model.addAttribute("childEnrollments", enrollments);

        LocalDate today = LocalDate.now();
        List<ChildScheduleDayView> currentWeekDays = buildChildWeeklySchedule(enrollments, today);
        ChildScheduleDayView todaySchedule = currentWeekDays.stream()
                .filter(d -> d.getDate().equals(today))
                .findFirst()
                .orElse(null);
        model.addAttribute("todaySchedule", todaySchedule);

        String sortProperty = switch (sort) {
            case "subject" -> "session.enrollment.subject.name";
            case "teacher" -> "session.enrollment.teacher.fullName";
            case "type" -> "session.lessonType";
            case "status" -> "isPresent";
            case "grade" -> "grade";
            default -> "session.lessonDate";
        };
        Sort sortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, sortProperty);

        LocalDateTime from = (dateFrom != null && !dateFrom.isEmpty()) ? LocalDate.parse(dateFrom).atStartOfDay() : null;
        LocalDateTime to = (dateTo != null && !dateTo.isEmpty()) ? LocalDate.parse(dateTo).atTime(LocalTime.MAX) : null;

        List<LessonRecord> lessons = recordRepo.findStudentRecordsWithFilters(activeChild.getId(), enrollmentId, type, from, to, sortObj);
        model.addAttribute("lessons", lessons);

        if (!lessons.isEmpty()) {
            double avg = lessons.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).average().orElse(0.0);
            model.addAttribute("averageGrade", String.format("%.1f", avg));
            long total = lessons.size();
            long present = lessons.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();
            int attendancePct = (total > 0) ? (int) ((present * 100) / total) : 0;
            model.addAttribute("attendancePct", attendancePct);
            model.addAttribute("totalLessons", total);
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

        List<Notification> childNotes = notificationRepo.findByUserIdAndIsReadFalseOrderByIdDesc(activeChild.getId());
        model.addAttribute("unreadNotifications", childNotes);
        model.addAttribute("notificationsCount", childNotes.size());

        model.addAttribute("filterEnrollmentId", enrollmentId);
        model.addAttribute("filterDateFrom", dateFrom);
        model.addAttribute("filterDateTo", dateTo);
        model.addAttribute("filterType", type);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");

        return "parent-dashboard";
    }

    @GetMapping("/notification/read")
    public String markNotificationAsRead(@RequestParam Integer id, @RequestParam(required = false) Integer childId, HttpSession session) {
        User parent = (User) session.getAttribute("user");
        if (parent == null || !"PARENT".equals(parent.getRole())) return "redirect:/login";

        notificationRepo.findById(id).ifPresent(notification -> {
            notification.setIsRead(true);
            notificationRepo.save(notification);
        });

        if (childId != null) {
            return "redirect:/parent/dashboard?childId=" + childId;
        }
        return "redirect:/parent/dashboard";
    }

    private List<ChildScheduleDayView> buildChildWeeklySchedule(List<Enrollment> enrollments,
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

        List<ChildScheduleDayView> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate currentDate = weekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();
            List<ChildScheduleSlotView> daySlots = new ArrayList<>();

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

                daySlots.add(new ChildScheduleSlotView(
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
                    .comparing(ChildScheduleSlotView::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(ChildScheduleSlotView::getLessonNumber, Comparator.nullsLast(Comparator.naturalOrder())));

            days.add(new ChildScheduleDayView(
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

    public static class ChildScheduleDayView {
        private final DayOfWeek dayOfWeek;
        private final String dayName;
        private final LocalDate date;
        private final boolean today;
        private final List<ChildScheduleSlotView> slots;

        public ChildScheduleDayView(DayOfWeek dayOfWeek,
                                    String dayName,
                                    LocalDate date,
                                    boolean today,
                                    List<ChildScheduleSlotView> slots) {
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
        public List<ChildScheduleSlotView> getSlots() { return slots; }
    }

    public static class ChildScheduleSlotView {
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

        public ChildScheduleSlotView(Integer slotId,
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