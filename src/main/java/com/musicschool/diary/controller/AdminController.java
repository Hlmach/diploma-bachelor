package com.musicschool.diary.controller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.dto.StudentPerformanceDTO;
import com.musicschool.diary.dto.SubjectStatsDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.GroupType;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.AuditLogRepository;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRecordRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonSessionRepository lessonSessionRepository;
    private final LessonRecordRepository lessonRecordRepository;
    private final ParentStudentLinkRepository parentLinkRepository;
    private final RabbitTemplate rabbitTemplate;
    private final AuditLogRepository auditLogRepository;

    public AdminController(UserRepository userRepository,
                           SubjectRepository subjectRepository,
                           StudyGroupRepository studyGroupRepository,
                           EnrollmentRepository enrollmentRepository,
                           LessonSessionRepository lessonSessionRepository,
                           LessonRecordRepository lessonRecordRepository,
                           ParentStudentLinkRepository parentLinkRepository,
                           RabbitTemplate rabbitTemplate,
                           AuditLogRepository auditLogRepository) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonSessionRepository = lessonSessionRepository;
        this.lessonRecordRepository = lessonRecordRepository;
        this.parentLinkRepository = parentLinkRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(
            @RequestParam(required = false) String roleFilter,
            @RequestParam(required = false) String userSearch,
            @RequestParam(defaultValue = "id") String sort,
            @RequestParam(defaultValue = "asc") String dir,

            @RequestParam(required = false) Integer enStudentId,
            @RequestParam(required = false) Integer enGroupId,
            @RequestParam(required = false) Integer enTeacherId,
            @RequestParam(required = false) Integer enSubjectId,
            @RequestParam(defaultValue = "id") String enSort,
            @RequestParam(defaultValue = "desc") String enDir,

            @RequestParam(required = false) String perfSearch,
            @RequestParam(defaultValue = "student") String perfSort,
            @RequestParam(defaultValue = "asc") String perfDir,

            @RequestParam(defaultValue = "users") String activeTab,
            HttpSession session,
            Model model) {

        User admin = (User) session.getAttribute("user");
        if (admin == null || !"ADMIN".equals(admin.getRole())) return "redirect:/login";

        model.addAttribute("adminName", admin.getFullName());

        String userSortProp = switch (sort) {
            case "user" -> "fullName";
            case "role" -> "role";
            case "spec" -> "specialization";
            default -> "id";
        };
        Sort userSortObj = Sort.by(dir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, userSortProp);

        List<User> users;
        if (userSearch != null && !userSearch.isEmpty()) {
            users = userRepository.searchUsers(roleFilter, userSearch, userSortObj);
        } else if (roleFilter != null && !roleFilter.isEmpty()) {
            users = userRepository.findByRole(roleFilter, userSortObj);
        } else {
            users = userRepository.findAll(userSortObj);
        }
        model.addAttribute("users", users);
        model.addAttribute("userSearch", userSearch);

        List<ParentStudentLink> allLinks = parentLinkRepository.findAll();
        Map<Integer, Integer> studentParentMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) {
            studentParentMap.put(link.getStudent().getId(), link.getParent().getId());
        }
        model.addAttribute("studentParentMap", studentParentMap);

        Map<Integer, List<Integer>> parentChildrenMap = new HashMap<>();
        for (ParentStudentLink link : allLinks) {
            parentChildrenMap.computeIfAbsent(link.getParent().getId(), k -> new ArrayList<>()).add(link.getStudent().getId());
        }
        model.addAttribute("parentChildrenMap", parentChildrenMap);

        model.addAttribute("allParents", userRepository.findByRole("PARENT"));
        model.addAttribute("subjects", subjectRepository.findAll(Sort.by(Sort.Direction.ASC, "name")));

        List<StudyGroup> allGroups = studyGroupRepository.findAllByOrderByAcademicYearDescNameAsc();
        model.addAttribute("studyGroups", allGroups);
        model.addAttribute("activeGroups", studyGroupRepository.findByIsActiveTrueOrderByNameAsc());

        String enSortProp = switch (enSort) {
            case "teacher" -> "teacher.fullName";
            case "subject" -> "subject.name";
            default -> "id";
        };
        Sort enSortObj = Sort.by(enDir.equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC, enSortProp);
        List<Enrollment> filteredEnrollments = enrollmentRepository.findWithFilters(enStudentId, enGroupId, enTeacherId, enSubjectId, enSortObj);
        if ("student".equals(enSort)) {
            Comparator<Enrollment> targetComp = Comparator.comparing(Enrollment::getTargetDisplayName, String.CASE_INSENSITIVE_ORDER);
            if ("desc".equalsIgnoreCase(enDir)) targetComp = targetComp.reversed();
            filteredEnrollments.sort(targetComp);
        }
        model.addAttribute("enrollments", filteredEnrollments);

        List<Enrollment> allEnrollments = enrollmentRepository.findAll();
        List<StudentPerformanceDTO> globalGradebook = new ArrayList<>();
        double totalGradeSum = 0;
        int totalGradeCount = 0;
        long totalRecordsAll = 0;
        long totalPresentAll = 0;
        int countHigh = 0, countGood = 0, countMid = 0, countLow = 0;

        for (Enrollment en : allEnrollments) {
            List<LessonRecord> records = lessonRecordRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
            List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());

            double sum = records.stream().filter(r -> r.getGrade() != null).mapToInt(LessonRecord::getGrade).sum();
            long count = records.stream().filter(r -> r.getGrade() != null).count();
            double avg = count > 0 ? sum / count : 0.0;

            totalGradeSum += sum;
            totalGradeCount += count;
            totalRecordsAll += records.size();
            totalPresentAll += records.stream().filter(r -> Boolean.TRUE.equals(r.getIsPresent())).count();

            for (LessonRecord r : records) {
                if (r.getGrade() != null) {
                    if (r.getGrade() >= 10) countHigh++;
                    else if (r.getGrade() >= 7) countGood++;
                    else if (r.getGrade() >= 4) countMid++;
                    else countLow++;
                }
            }

            String color = "secondary";
            if (avg >= 10) color = "success";
            else if (avg >= 7) color = "primary";
            else if (avg >= 4) color = "warning";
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
                    ? "[Група] " + en.getStudyGroup().getName()
                    : en.getTargetDisplayName();

            globalGradebook.add(new StudentPerformanceDTO(
                    en.getId(),
                    targetLabel,
                    en.getSubject().getName() + " (" + en.getTeacher().getFullName() + ")",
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
            default -> Comparator.comparing(StudentPerformanceDTO::getStudentName);
        };
        if ("desc".equalsIgnoreCase(perfDir)) perfComp = perfComp.reversed();
        globalGradebook.sort(perfComp);
        model.addAttribute("globalGradebook", globalGradebook);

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

        model.addAttribute("allStudents", userRepository.findByRole("STUDENT"));
        model.addAttribute("allTeachers", userRepository.findByRole("TEACHER"));
        model.addAttribute("allSubjects", subjectRepository.findAll());
        model.addAttribute("totalUsers", userRepository.count());
        model.addAttribute("totalStudents", userRepository.findByRole("STUDENT").size());
        model.addAttribute("totalTeachers", userRepository.findByRole("TEACHER").size());
        model.addAttribute("totalGroups", studyGroupRepository.count());
        model.addAttribute("totalSubjects", subjectRepository.count());
        model.addAttribute("totalEnrollments", enrollmentRepository.count());

        model.addAttribute("auditLogs", auditLogRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")));

        model.addAttribute("selectedRole", roleFilter);
        model.addAttribute("sortField", sort);
        model.addAttribute("sortDir", dir);
        model.addAttribute("reverseSortDir", dir.equals("asc") ? "desc" : "asc");
        model.addAttribute("filterEnStudent", enStudentId);
        model.addAttribute("filterEnGroup", enGroupId);
        model.addAttribute("filterEnTeacher", enTeacherId);
        model.addAttribute("filterEnSubject", enSubjectId);
        model.addAttribute("enSortField", enSort);
        model.addAttribute("enSortDir", enDir);
        model.addAttribute("enReverseSortDir", enDir.equals("asc") ? "desc" : "asc");
        model.addAttribute("perfSearch", perfSearch);
        model.addAttribute("perfSort", perfSort);
        model.addAttribute("perfDir", perfDir);
        model.addAttribute("perfReverseDir", "asc".equals(perfDir) ? "desc" : "asc");
        model.addAttribute("activeTab", activeTab);

        return "admin-dashboard";
    }

    @PostMapping("/user/save")
    public String saveUser(@ModelAttribute User user,
                           @RequestParam(required = false) Integer parentId,
                           @RequestParam(required = false) List<Integer> childrenIds,
                           @RequestParam(value = "isActive", defaultValue = "false") Boolean isActive) {

        boolean isNewUser = (user.getId() == null);
        user.setIsActive(isActive);

        if (!isNewUser) {
            User existingUser = userRepository.findById(user.getId()).orElse(null);
            if (existingUser != null && "ADMIN".equals(existingUser.getRole())) {
                if (!"ADMIN".equals(user.getRole()) || !user.getIsActive()) {
                    List<User> admins = userRepository.findByRole("ADMIN").stream()
                            .filter(User::getIsActive)
                            .collect(Collectors.toList());
                    if (admins.size() <= 1 && admins.contains(existingUser)) {
                        return "redirect:/admin/dashboard?activeTab=users&error=last_admin";
                    }
                }
            }
        } else if (user.getIsActive() == null) {
            user.setIsActive(true);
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
        rabbitTemplate.convertAndSend("admin-audit-queue",
                String.format("%s %s. Користувач: %s", actionUkr, roleUkr, savedUser.getFullName()));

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
                User parent = userRepository.findById(parentId).orElse(null);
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
                    User child = userRepository.findById(childId).orElse(null);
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
    public String deleteUser(@RequestParam Integer id, @RequestParam(required = false) Integer reassignTeacherId) {
        User user = userRepository.findById(id).orElse(null);
        if (user == null) return "redirect:/admin/dashboard?activeTab=users";

        if ("ADMIN".equals(user.getRole())) {
            List<User> admins = userRepository.findByRole("ADMIN");
            long activeAdmins = admins.stream().filter(User::getIsActive).count();

            if (activeAdmins <= 1 && user.getIsActive()) {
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
                    User newTeacher = userRepository.findById(reassignTeacherId).orElseThrow();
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
                group.getStudents().removeIf(st -> st.getId().equals(id));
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

        rabbitTemplate.convertAndSend("admin-audit-queue",
                "Видалено обліковий запис. Користувач: " + user.getFullName() + " (" + user.getRole() + ")");

        return "redirect:/admin/dashboard?activeTab=users";
    }

    @PostMapping("/group/save")
    @Transactional
    public String saveStudyGroup(@RequestParam(required = false) Integer id,
                                 @RequestParam String name,
                                 @RequestParam(defaultValue = "CLASS") String groupType,
                                 @RequestParam String academicYear,
                                 @RequestParam(required = false) Integer curatorId,
                                 @RequestParam(required = false) List<Integer> studentIds,
                                 @RequestParam(value = "isActive", defaultValue = "true") Boolean isActive) {
        boolean isNew = (id == null);
        StudyGroup group = isNew
                ? new StudyGroup()
                : studyGroupRepository.findByIdWithStudents(id).orElse(new StudyGroup());

        group.setName(name.trim());
        group.setGroupType(GroupType.valueOf(groupType));
        group.setAcademicYear(academicYear.trim());
        group.setIsActive(isActive);

        if (curatorId != null) {
            User curator = userRepository.findById(curatorId).orElse(null);
            group.setCurator(curator);
        } else {
            group.setCurator(null);
        }

        Set<User> members = new HashSet<>();
        if (studentIds != null && !studentIds.isEmpty()) {
            members.addAll(userRepository.findAllById(studentIds));
        }
        group.setStudents(members);

        studyGroupRepository.save(group);

        String action = isNew ? "Створено навчальний клас/групу" : "Оновлено навчальний клас/групу";
        rabbitTemplate.convertAndSend("admin-audit-queue",
                String.format("%s: %s (%s, учнів: %d)", action, group.getName(), group.getAcademicYear(), members.size()));

        return "redirect:/admin/dashboard?activeTab=groups";
    }

    @PostMapping("/group/delete")
    @Transactional
    public String deleteStudyGroup(@RequestParam Integer id) {
        StudyGroup group = studyGroupRepository.findById(id).orElse(null);
        if (group != null) {
            List<Enrollment> groupEnrollments = enrollmentRepository.findByStudyGroupId(id);
            for (Enrollment en : groupEnrollments) {
                List<LessonSession> sessions = lessonSessionRepository.findByEnrollmentIdOrderByLessonDateDesc(en.getId());
                lessonSessionRepository.deleteAll(sessions);
            }
            enrollmentRepository.deleteAll(groupEnrollments);
            studyGroupRepository.delete(group);

            rabbitTemplate.convertAndSend("admin-audit-queue", "Видалено навчальний клас/групу: " + group.getName());
        }
        return "redirect:/admin/dashboard?activeTab=groups";
    }

    @PostMapping("/group/split")
    @Transactional
    public String splitClassIntoSubgroups(@RequestParam Integer sourceGroupId) {
        StudyGroup source = studyGroupRepository.findByIdWithStudents(sourceGroupId).orElse(null);
        if (source == null || source.getStudents().size() < 2) {
            return "redirect:/admin/dashboard?activeTab=groups";
        }

        List<User> sortedStudents = new ArrayList<>(source.getStudents());
        sortedStudents.sort(Comparator.comparing(User::getFullName));

        int mid = (sortedStudents.size() + 1) / 2;

        StudyGroup sub1 = new StudyGroup();
        sub1.setName(source.getName() + " (Підгрупа 1)");
        sub1.setGroupType(GroupType.SUBGROUP);
        sub1.setAcademicYear(source.getAcademicYear());
        sub1.setCurator(source.getCurator());
        sub1.setStudents(new HashSet<>(sortedStudents.subList(0, mid)));
        studyGroupRepository.save(sub1);

        StudyGroup sub2 = new StudyGroup();
        sub2.setName(source.getName() + " (Підгрупа 2)");
        sub2.setGroupType(GroupType.SUBGROUP);
        sub2.setAcademicYear(source.getAcademicYear());
        sub2.setCurator(source.getCurator());
        sub2.setStudents(new HashSet<>(sortedStudents.subList(mid, sortedStudents.size())));
        studyGroupRepository.save(sub2);

        rabbitTemplate.convertAndSend("admin-audit-queue",
                "Клас «" + source.getName() + "» поділено на дві підгрупи.");

        return "redirect:/admin/dashboard?activeTab=groups";
    }

    @PostMapping("/subject/save")
    public String saveSubject(@ModelAttribute Subject subject) {
        boolean isNew = (subject.getId() == null);
        subjectRepository.save(subject);

        String action = isNew ? "Створено новий предмет" : "Оновлено назву предмета";
        rabbitTemplate.convertAndSend("admin-audit-queue", action + ": " + subject.getName());

        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    @PostMapping("/subject/delete")
    public String deleteSubject(@RequestParam Integer id) {
        try {
            Subject subject = subjectRepository.findById(id).orElse(null);
            if (subject != null) {
                subjectRepository.deleteById(id);
                rabbitTemplate.convertAndSend("admin-audit-queue", "Видалено предмет: " + subject.getName());
            }
        } catch (Exception ignored) {
        }
        return "redirect:/admin/dashboard?activeTab=subjects";
    }

    @PostMapping("/enrollment/save")
    public String saveEnrollment(@RequestParam(required = false) Integer id,
                                 @RequestParam(required = false) Integer studentId,
                                 @RequestParam(required = false) Integer groupId,
                                 @RequestParam Integer teacherId,
                                 @RequestParam Integer subjectId) {
        if (studentId == null && groupId == null) {
            return "redirect:/admin/dashboard?activeTab=enrollments";
        }

        boolean isNew = (id == null);
        Enrollment enrollment = isNew ? new Enrollment() : enrollmentRepository.findById(id).orElse(new Enrollment());

        User teacher = userRepository.findById(teacherId).orElseThrow();
        Subject subject = subjectRepository.findById(subjectId).orElseThrow();

        enrollment.setTeacher(teacher);
        enrollment.setSubject(subject);

        if (groupId != null) {
            StudyGroup group = studyGroupRepository.findById(groupId).orElseThrow();
            enrollment.setStudyGroup(group);
            enrollment.setStudent(null);
        } else {
            User student = userRepository.findById(studentId).orElseThrow();
            enrollment.setStudent(student);
            enrollment.setStudyGroup(null);
        }

        try {
            enrollmentRepository.save(enrollment);
            String action = isNew ? "Створено нове призначення" : "Оновлено призначення";
            String targetType = enrollment.isGroupEnrollment() ? "Група" : "Учень";
            rabbitTemplate.convertAndSend("admin-audit-queue",
                    String.format("%s. %s: %s, Вчитель: %s, Предмет: %s",
                            action, targetType, enrollment.getTargetDisplayName(), teacher.getFullName(), subject.getName()));
        } catch (Exception ignored) {
        }

        return "redirect:/admin/dashboard?activeTab=enrollments";
    }

    @PostMapping("/enrollment/delete")
    public String deleteEnrollment(@RequestParam Integer id) {
        Enrollment enrollment = enrollmentRepository.findById(id).orElse(null);
        if (enrollment != null) {
            String targetName = enrollment.getTargetDisplayName();
            String teacherName = enrollment.getTeacher().getFullName();
            String subjectName = enrollment.getSubject().getName();
            enrollmentRepository.deleteById(id);

            rabbitTemplate.convertAndSend("admin-audit-queue",
                    String.format("Скасовано призначення. Кому: %s, Вчитель: %s, Предмет: %s",
                            targetName, teacherName, subjectName));
        }
        return "redirect:/admin/dashboard?activeTab=enrollments";
    }
}