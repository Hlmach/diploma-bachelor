package com.musicschool.diary.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.dto.CuratorDayHeaderDto;
import com.musicschool.diary.dto.CuratorScheduleCategory;
import com.musicschool.diary.dto.CuratorScheduleItemDto;
import com.musicschool.diary.dto.CuratorWeeklyScheduleView;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolBell;
import com.musicschool.diary.entity.SchoolShift;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.ScheduleSlotRepository;
import com.musicschool.diary.repository.SchoolBellRepository;
import com.musicschool.diary.repository.SchoolShiftRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.TeacherSubstitutionRepository;

@Service
public class CuratorScheduleService {

    private final StudyGroupRepository groupRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final ScheduleSlotRepository scheduleSlotRepo;
    private final TeacherSubstitutionRepository substitutionRepo;
    private final SchoolShiftRepository shiftRepo;
    private final SchoolBellRepository bellRepo;
    private final AcademicCalendarService academicCalendarService;

    public CuratorScheduleService(
            StudyGroupRepository groupRepo,
            EnrollmentRepository enrollmentRepo,
            ScheduleSlotRepository scheduleSlotRepo,
            TeacherSubstitutionRepository substitutionRepo,
            SchoolShiftRepository shiftRepo,
            SchoolBellRepository bellRepo,
            AcademicCalendarService academicCalendarService) {
        this.groupRepo = groupRepo;
        this.enrollmentRepo = enrollmentRepo;
        this.scheduleSlotRepo = scheduleSlotRepo;
        this.substitutionRepo = substitutionRepo;
        this.shiftRepo = shiftRepo;
        this.bellRepo = bellRepo;
        this.academicCalendarService = academicCalendarService;
    }

    /**
     * Повертає активні класи, закріплені за куратором, відсортовані за назвою.
     */
    @Transactional(readOnly = true)
    public List<StudyGroup> getCuratedGroups(Integer curatorId) {
        if (curatorId == null) {
            return Collections.emptyList();
        }
        List<StudyGroup> groups = new ArrayList<>(groupRepo.findByCuratorIdAndIsActiveTrue(curatorId));
        groups.sort(Comparator.comparing(StudyGroup::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return groups;
    }

    /**
     * Перевіряє права доступу куратора до класу та завантажує клас разом з учнями.
     */
    @Transactional(readOnly = true)
    public StudyGroup resolveAuthorizedGroup(Integer curatorId, Integer requestedGroupId) {
        List<StudyGroup> curated = getCuratedGroups(curatorId);
        if (curated.isEmpty()) {
            return null;
        }
        if (requestedGroupId != null) {
            for (StudyGroup g : curated) {
                if (Objects.equals(g.getId(), requestedGroupId)) {
                    return groupRepo.findByIdWithStudents(g.getId()).orElse(g);
                }
            }
            return null;
        }
        StudyGroup first = curated.get(0);
        return groupRepo.findByIdWithStudents(first.getId()).orElse(first);
    }

    /**
     * Формує повний тижневий розклад класу (загальнокласні уроки, підгрупи та індивідуальні заняття учнів).
     */
    @Transactional(readOnly = true)
    public CuratorWeeklyScheduleView buildWeeklySchedule(StudyGroup group, LocalDate anyDateInWeek) {
        if (group == null) {
            throw new IllegalArgumentException("Клас не вказано");
        }

        StudyGroup loadedGroup = groupRepo.findByIdWithStudents(group.getId()).orElse(group);
        School school = loadedGroup.getSchool();
        Integer schoolId = school != null ? school.getId() : null;

        LocalDate today = LocalDate.now();
        LocalDate referenceDate = (anyDateInWeek != null) ? anyDateInWeek : today;
        LocalDate weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        boolean currentWeek = weekStart.equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
        boolean numeratorWeek = (school != null) && school.isNumeratorWeek(weekStart);
        long semesterWeekNumber = (school != null) ? school.getSemesterWeekNumber(weekStart) : 1L;

        // 1. Зміна та сітка дзвінків класу
        SchoolShift effectiveShift = resolveEffectiveShift(loadedGroup, schoolId);
        Map<Integer, SchoolBell> bellsByLesson = loadBellsByLessonNumber(effectiveShift);

        // 2. Підгрупи класу та учні на індивідуальній формі навчання (StudyMode.INDIVIDUAL)
        List<StudyGroup> subgroups = groupRepo.findByParentGroupIdOrderByNameAsc(loadedGroup.getId()).stream()
                .filter(sg -> !Boolean.FALSE.equals(sg.getIsActive()))
                .toList();

        List<User> individualStudents = loadedGroup.getIndividualStudents();

        // 3. Збір усіх релевантних Enrollment (увесь клас + підгрупи + індивідуальні учні)
        List<Integer> groupIds = new ArrayList<>();
        groupIds.add(loadedGroup.getId());
        for (StudyGroup sg : subgroups) {
            if (sg.getId() != null) {
                groupIds.add(sg.getId());
            }
        }

        List<Enrollment> groupEnrollments = enrollmentRepo.findByStudyGroupIdsWithDetails(groupIds);

        List<Integer> individualStudentIds = individualStudents.stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .toList();

        List<Enrollment> individualEnrollments = individualStudentIds.isEmpty()
                ? Collections.emptyList()
                : enrollmentRepo.findByStudentIdsWithDetails(individualStudentIds);

        Map<Integer, Enrollment> enrollmentMap = new LinkedHashMap<>();
        for (Enrollment en : groupEnrollments) {
            if (en.getId() != null) {
                enrollmentMap.put(en.getId(), en);
            }
        }
        for (Enrollment en : individualEnrollments) {
            if (en.getId() != null) {
                enrollmentMap.putIfAbsent(en.getId(), en);
            }
        }

        List<Integer> allEnrollmentIds = new ArrayList<>(enrollmentMap.keySet());

        // 4. Завантаження активних слотів розкладу та замін викладачів на обраний тиждень
        List<ScheduleSlot> allSlots = allEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : scheduleSlotRepo.findActiveByEnrollmentIdsWithDetails(allEnrollmentIds);

        List<TeacherSubstitution> weekSubstitutions = allEnrollmentIds.isEmpty()
                ? Collections.emptyList()
                : substitutionRepo.findActiveForEnrollmentsInRange(allEnrollmentIds, weekStart, weekEnd);

        // 5. Оцінка навчального календаря (канікули, вихідні, додаткові канікули 1-го класу)
        AcademicCalendarService.WeekScheduleSummary weekSummary = (schoolId != null)
                ? academicCalendarService.evaluateWeek(schoolId, weekStart, loadedGroup)
                : AcademicCalendarService.WeekScheduleSummary.unconfigured(weekStart, weekEnd);

        boolean isSundayWorking = true;
        if (schoolId != null) {
            if (weekSummary.hideEntireGrid()) {
                isSundayWorking = false;
            } else if (weekSummary.days() != null && weekSummary.days().containsKey(weekEnd)) {
                AcademicCalendarService.DayScheduleStatus sundayStatus = weekSummary.days().get(weekEnd);
                isSundayWorking = (sundayStatus == null) || sundayStatus.isWorking();
            } else {
                isSundayWorking = !academicCalendarService.isLessonHiddenOnDate(schoolId, weekEnd, loadedGroup);
            }
        }

        boolean hasSundayLessons = isSundayWorking && allSlots.stream()
                .anyMatch(s -> s.getDayOfWeek() == DayOfWeek.SUNDAY && s.isActiveOnDate(weekEnd));

        int totalDays = hasSundayLessons ? 7 : 6; // Пн-Сб за замовчуванням, Нд — якщо є робочі заняття
        List<CuratorDayHeaderDto> dayHeaders = new ArrayList<>();
        Set<DayOfWeek> nonWorkingDays = new LinkedHashSet<>();

        for (int i = 0; i < totalDays; i++) {
            LocalDate currentDate = weekStart.plusDays(i);
            DayOfWeek dow = currentDate.getDayOfWeek();

            boolean working = true;
            String reason = null;

            if (weekSummary.days() != null && weekSummary.days().containsKey(currentDate)) {
                AcademicCalendarService.DayScheduleStatus status = weekSummary.days().get(currentDate);
                if (status != null && !status.isWorking()) {
                    working = false;
                    reason = status.reason();
                    nonWorkingDays.add(dow);
                }
            } else if (dow == DayOfWeek.SUNDAY && !isSundayWorking) {
                working = false;
                nonWorkingDays.add(dow);
            }

            dayHeaders.add(new CuratorDayHeaderDto(
                    dow,
                    getUkrainianDayName(dow),
                    getUkrainianShortDayName(dow),
                    currentDate,
                    currentDate.equals(today),
                    working,
                    reason
            ));
        }

        // 6. Побудова елементів розкладу та групування у сітку [lessonNumber -> [dayOfWeek -> List<Item>]]
        Map<Integer, Map<DayOfWeek, List<CuratorScheduleItemDto>>> scheduleGrid = new LinkedHashMap<>();
        int maxLessonNumber = 0;
        int totalCount = 0;
        int wholeClassCount = 0;
        int subgroupCount = 0;
        int individualCount = 0;
        int substitutedCount = 0;

        if (!weekSummary.hideEntireGrid()) {
            for (int i = 0; i < totalDays; i++) {
                LocalDate currentDate = weekStart.plusDays(i);
                DayOfWeek dow = currentDate.getDayOfWeek();

                if (nonWorkingDays.contains(dow)) {
                    continue;
                }

                for (ScheduleSlot slot : allSlots) {
                    if (!slot.isActiveOnDate(currentDate)) {
                        continue;
                    }

                    Enrollment en = slot.getEnrollment();
                    if (en == null) {
                        continue;
                    }

                    CuratorScheduleItemDto item = buildItemDto(
                            slot,
                            en,
                            loadedGroup,
                            currentDate,
                            bellsByLesson,
                            weekSubstitutions
                    );

                    int rowNumber = (item.getLessonNumber() != null && item.getLessonNumber() > 0)
                            ? item.getLessonNumber()
                            : 1;

                    if (rowNumber > maxLessonNumber) {
                        maxLessonNumber = rowNumber;
                    }

                    scheduleGrid
                            .computeIfAbsent(rowNumber, k -> new EnumMap<>(DayOfWeek.class))
                            .computeIfAbsent(dow, k -> new ArrayList<>())
                            .add(item);

                    totalCount++;
                    if (item.isWholeClass()) {
                        wholeClassCount++;
                    } else if (item.isSubgroup()) {
                        subgroupCount++;
                    } else if (item.isIndividual()) {
                        individualCount++;
                    }
                    if (item.isSubstituted()) {
                        substitutedCount++;
                    }
                }
            }
        }

        // Сортування карток усередині кожної комірки: Увесь клас -> Підгрупи -> Індивідуальні
        for (Map<DayOfWeek, List<CuratorScheduleItemDto>> byDay : scheduleGrid.values()) {
            for (List<CuratorScheduleItemDto> cellItems : byDay.values()) {
                cellItems.sort(Comparator
                        .comparingInt((CuratorScheduleItemDto item) -> item.getCategory().ordinal())
                        .thenComparing(CuratorScheduleItemDto::getTargetLabel, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(CuratorScheduleItemDto::getSubjectName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
            }
        }

        // Діапазон рядків сітки від 1 до максимального номера уроку (з урахуванням пізніх індивідуальних занять)
        List<Integer> lessonNumbers = new ArrayList<>();
        for (int n = 1; n <= maxLessonNumber; n++) {
            lessonNumbers.add(n);
            scheduleGrid.computeIfAbsent(n, k -> new EnumMap<>(DayOfWeek.class));
        }

        return new CuratorWeeklyScheduleView(
                loadedGroup,
                referenceDate,
                weekStart,
                weekEnd,
                weekStart.minusWeeks(1),
                weekStart.plusWeeks(1),
                currentWeek,
                numeratorWeek,
                semesterWeekNumber,
                effectiveShift,
                bellsByLesson,
                dayHeaders,
                lessonNumbers,
                scheduleGrid,
                subgroups,
                individualStudents,
                totalCount,
                wholeClassCount,
                subgroupCount,
                individualCount,
                substitutedCount,
                weekSummary.hideEntireGrid(),
                weekSummary.bannerReason()
        );
    }

    private CuratorScheduleItemDto buildItemDto(
            ScheduleSlot slot,
            Enrollment en,
            StudyGroup mainGroup,
            LocalDate currentDate,
            Map<Integer, SchoolBell> bellsByLesson,
            List<TeacherSubstitution> weekSubstitutions) {

        CuratorScheduleCategory category;
        Integer subgroupId = null;
        Integer studentId = null;
        String targetLabel = "";
        String fullTargetName = mainGroup.getName();

        if (en.getStudyGroup() != null) {
            StudyGroup targetGroup = en.getStudyGroup();
            if (Objects.equals(targetGroup.getId(), mainGroup.getId())) {
                category = CuratorScheduleCategory.WHOLE_CLASS;
                targetLabel = "";
                fullTargetName = mainGroup.getName();
            } else {
                category = CuratorScheduleCategory.SUBGROUP;
                subgroupId = targetGroup.getId();
                targetLabel = targetGroup.getName() != null ? targetGroup.getName() : "Підгрупа";
                fullTargetName = targetLabel;
            }
        } else {
            category = CuratorScheduleCategory.INDIVIDUAL;
            User student = en.getStudent();
            studentId = student != null ? student.getId() : null;
            fullTargetName = student != null && student.getFullName() != null ? student.getFullName() : "Учень";
            targetLabel = formatShortName(fullTargetName);
        }

        // Визначення номера уроку та часу дзвінка за зміною класу
        Integer lessonNumber = slot.getLessonNumber();
        LocalTime startTime = slot.getStartTime();
        LocalTime endTime = slot.getEndTime();

        if (lessonNumber == null && startTime != null) {
            lessonNumber = resolveLessonNumberByStartTime(startTime, bellsByLesson);
        }

        if (lessonNumber != null && bellsByLesson.containsKey(lessonNumber)) {
            SchoolBell bell = bellsByLesson.get(lessonNumber);
            if (startTime == null) {
                startTime = bell.getStartTime();
            }
            if (endTime == null) {
                endTime = bell.getEndTime();
            }
        }

        // Перевірка активної заміни викладача на конкретну дату
        TeacherSubstitution activeSub = weekSubstitutions.stream()
                .filter(ts -> ts.getEnrollment() != null
                        && Objects.equals(ts.getEnrollment().getId(), en.getId())
                        && !currentDate.isBefore(ts.getStartDate())
                        && !currentDate.isAfter(ts.getEndDate()))
                .findFirst()
                .orElse(null);

        String originalTeacherFull = en.getTeacher() != null ? en.getTeacher().getFullName() : "";
        boolean substituted = (activeSub != null && activeSub.getSubstituteTeacher() != null);

        String effectiveTeacherFull = substituted
                ? activeSub.getSubstituteTeacher().getFullName()
                : originalTeacherFull;

        String substitutionNote = null;
        if (substituted) {
            String origShort = formatShortName(originalTeacherFull);
            StringBuilder note = new StringBuilder("Заміна");
            if (!origShort.isBlank()) {
                note.append(" (замість ").append(origShort).append(")");
            }
            if (activeSub.getReason() != null && !activeSub.getReason().isBlank()) {
                note.append(" — ").append(activeSub.getReason().trim());
            }
            substitutionNote = note.toString();
        }

        String subjectName = (en.getSubject() != null && en.getSubject().getName() != null)
                ? en.getSubject().getName()
                : "Предмет";

        return new CuratorScheduleItemDto(
                slot.getId(),
                en.getId(),
                slot.getDayOfWeek(),
                currentDate,
                lessonNumber,
                startTime,
                endTime,
                subjectName,
                effectiveTeacherFull,
                substituted ? originalTeacherFull : null,
                slot.getRoom(),
                slot.getLessonType(),
                slot.getNormalizedParity(),
                category,
                subgroupId,
                studentId,
                targetLabel,
                fullTargetName,
                substituted,
                substitutionNote
        );
    }

    private SchoolShift resolveEffectiveShift(StudyGroup group, Integer schoolId) {
        if (group.getEffectiveShift() != null) {
            return group.getEffectiveShift();
        }
        if (schoolId == null) {
            return null;
        }
        return shiftRepo.findFirstBySchoolIdAndIsDefaultTrueOrderByIdAsc(schoolId)
                .or(() -> shiftRepo.findFirstBySchoolIdOrderBySortOrderAscIdAsc(schoolId))
                .orElse(null);
    }

    private Map<Integer, SchoolBell> loadBellsByLessonNumber(SchoolShift shift) {
        if (shift == null || shift.getId() == null) {
            return Collections.emptyMap();
        }
        List<SchoolBell> bells = bellRepo.findByShiftIdOrderByLessonNumberAsc(shift.getId());
        return bells.stream()
                .filter(b -> b.getLessonNumber() != null)
                .collect(Collectors.toMap(
                        SchoolBell::getLessonNumber,
                        b -> b,
                        (first, second) -> first,
                        LinkedHashMap::new
                ));
    }

    private Integer resolveLessonNumberByStartTime(LocalTime startTime, Map<Integer, SchoolBell> bellsByLesson) {
        if (startTime == null || bellsByLesson.isEmpty()) {
            return null;
        }
        LocalTime normalized = startTime.withSecond(0).withNano(0);
        for (Map.Entry<Integer, SchoolBell> entry : bellsByLesson.entrySet()) {
            SchoolBell bell = entry.getValue();
            if (bell.getStartTime() != null && bell.getStartTime().withSecond(0).withNano(0).equals(normalized)) {
                return entry.getKey();
            }
        }
        return null;
    }

    private String formatShortName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        StringBuilder sb = new StringBuilder(parts[0]).append(" ");
        for (int i = 1; i < Math.min(parts.length, 3); i++) {
            if (!parts[i].isEmpty()) {
                sb.append(Character.toUpperCase(parts[i].charAt(0))).append(".");
            }
        }
        return sb.toString().trim();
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
}