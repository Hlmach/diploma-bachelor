package com.musicschool.diary.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.dto.ClassDetailsResponseDTO;
import com.musicschool.diary.dto.ClassSaveRequestDTO;
import com.musicschool.diary.dto.ClassStudentItemDTO;
import com.musicschool.diary.dto.ClassSubjectItemDTO;
import com.musicschool.diary.dto.SubgroupSplitRequestDTO;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolShift;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.StudyGroupStudent;
import com.musicschool.diary.entity.StudyMode;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.SchoolShiftRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.StudyGroupStudentRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;

@Service
public class ClassManagementService {

    private final StudyGroupRepository studyGroupRepository;
    private final StudyGroupStudentRepository groupStudentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonSessionRepository lessonSessionRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final SchoolShiftRepository shiftRepository;
    private final SchoolSettingsService settingsService;

    public ClassManagementService(StudyGroupRepository studyGroupRepository,
                                  StudyGroupStudentRepository groupStudentRepository,
                                  EnrollmentRepository enrollmentRepository,
                                  LessonSessionRepository lessonSessionRepository,
                                  SubjectRepository subjectRepository,
                                  UserRepository userRepository,
                                  SchoolShiftRepository shiftRepository,
                                  SchoolSettingsService settingsService) {
        this.studyGroupRepository = studyGroupRepository;
        this.groupStudentRepository = groupStudentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonSessionRepository = lessonSessionRepository;
        this.subjectRepository = subjectRepository;
        this.userRepository = userRepository;
        this.shiftRepository = shiftRepository;
        this.settingsService = settingsService;
    }

    @Transactional
    public StudyGroup saveClassWithCurriculumAndStudents(School school, ClassSaveRequestDTO request) {
        if (school == null) {
            throw new IllegalArgumentException("Не визначено заклад освіти.");
        }
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("Вкажіть назву класу або групи.");
        }

        StudyGroup group;
        if (request.getGroupId() != null) {
            group = studyGroupRepository.findById(request.getGroupId())
                    .orElseThrow(() -> new IllegalArgumentException("Клас або групу не знайдено."));
            if (group.getSchool() != null && !group.getSchool().getId().equals(school.getId())) {
                throw new IllegalArgumentException("Доступ до групи іншого закладу заборонено.");
            }
        } else {
            group = new StudyGroup();
            group.setSchool(school);
            group.setIsActive(true);
        }

        group.setName(request.getName().trim());
        group.setGroupType((request.getGroupType() == null || request.getGroupType().isBlank())
                ? "CLASS"
                : request.getGroupType().trim());
        group.setAcademicYear((request.getAcademicYear() == null || request.getAcademicYear().isBlank())
                ? "2026-2027"
                : request.getAcademicYear().trim());

        if (request.getCuratorId() != null) {
            User curator = userRepository.findById(request.getCuratorId())
                    .orElseThrow(() -> new IllegalArgumentException("Обраного класного керівника не знайдено."));
            group.setCurator(curator);
        } else {
            group.setCurator(null);
        }

        SchoolShift targetShift;
        if (request.getShiftId() != null) {
            targetShift = shiftRepository.findByIdAndSchoolId(request.getShiftId(), school.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Обрану навчальну зміну не знайдено."));
        } else {
            targetShift = settingsService.getOrCreateDefaultShift(school);
        }
        group.setShift(targetShift);

        group = studyGroupRepository.save(group);

        if (group.getId() != null) {
            List<StudyGroup> childSubgroups = studyGroupRepository.findByParentGroupIdOrderByNameAsc(group.getId());
            for (StudyGroup sub : childSubgroups) {
                sub.setShift(targetShift);
                studyGroupRepository.save(sub);
            }
        }

        Set<Integer> onsiteStudentIds = updateGroupStudents(group, request.getStudents());

        pruneSubgroupMembers(group, onsiteStudentIds);

        Map<Integer, Integer> subjectOrderMap = updateClassCurriculum(school, group, request.getSubjects());

        syncIndividualStudentEnrollments(school, group, subjectOrderMap);

        return group;
    }

    private Set<Integer> updateGroupStudents(StudyGroup group, List<ClassStudentItemDTO> studentItems) {
        Map<Integer, StudyGroupStudent> existingByStudentId = new HashMap<>();
        for (StudyGroupStudent sgs : group.getGroupStudents()) {
            if (sgs.getStudent() != null && sgs.getStudent().getId() != null) {
                existingByStudentId.put(sgs.getStudent().getId(), sgs);
            }
        }

        List<ClassStudentItemDTO> validItems = new ArrayList<>();
        Map<Integer, User> loadedUsers = new HashMap<>();

        if (studentItems != null) {
            Set<Integer> seenIds = new HashSet<>();
            for (ClassStudentItemDTO item : studentItems) {
                if (item == null || item.getStudentId() == null || !seenIds.add(item.getStudentId())) {
                    continue;
                }
                User student = userRepository.findById(item.getStudentId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Учня з ID " + item.getStudentId() + " не знайдено."));
                loadedUsers.put(student.getId(), student);
                validItems.add(item);
            }
        }

        validItems.sort(Comparator.comparing(
                item -> loadedUsers.get(item.getStudentId()).getFullName(),
                String.CASE_INSENSITIVE_ORDER
        ));

        Set<Integer> keepIds = validItems.stream()
                .map(ClassStudentItemDTO::getStudentId)
                .collect(Collectors.toSet());

        group.getGroupStudents().removeIf(sgs ->
                sgs.getStudent() == null || !keepIds.contains(sgs.getStudent().getId()));

        Set<Integer> onsiteIds = new HashSet<>();
        int index = 1;
        for (ClassStudentItemDTO item : validItems) {
            Integer studentId = item.getStudentId();
            User student = loadedUsers.get(studentId);
            StudyMode mode = StudyMode.fromString(item.getStudyMode());
            int journalIdx = (item.getJournalIndex() != null && item.getJournalIndex() > 0)
                    ? item.getJournalIndex()
                    : index;
            index++;

            if (mode == StudyMode.ONSITE) {
                onsiteIds.add(studentId);
            }

            StudyGroupStudent link = existingByStudentId.get(studentId);
            if (link == null) {
                link = new StudyGroupStudent(group, student, mode, journalIdx);
                group.getGroupStudents().add(link);
            } else {
                link.setStudyMode(mode);
                link.setJournalIndex(journalIdx);
            }
        }

        studyGroupRepository.save(group);
        return onsiteIds;
    }

    private void pruneSubgroupMembers(StudyGroup parentGroup, Set<Integer> allowedOnsiteStudentIds) {
        if (parentGroup.getId() == null) {
            return;
        }
        List<StudyGroup> subgroups = studyGroupRepository.findByParentGroupIdOrderByNameAsc(parentGroup.getId());
        for (StudyGroup sub : subgroups) {
            boolean changed = sub.getGroupStudents().removeIf(sgs ->
                    sgs.getStudent() == null || !allowedOnsiteStudentIds.contains(sgs.getStudent().getId()));
            if (changed) {
                studyGroupRepository.save(sub);
            }
        }
    }

    private Map<Integer, Integer> updateClassCurriculum(School school,
                                                        StudyGroup group,
                                                        List<ClassSubjectItemDTO> subjectItems) {
        List<Enrollment> existingWholeClass = enrollmentRepository
                .findByStudyGroupIdOrderByJournalOrderAscIdAsc(group.getId());
        Map<Integer, Enrollment> existingBySubjectId = new HashMap<>();
        for (Enrollment en : existingWholeClass) {
            if (en.getSubject() != null) {
                existingBySubjectId.put(en.getSubject().getId(), en);
            }
        }

        Map<Integer, List<Enrollment>> subgroupEnrollmentsBySubject = getSubgroupEnrollmentsBySubject(group.getId());
        Set<Integer> keepSubjectIds = new HashSet<>();
        Map<Integer, Integer> subjectOrderMap = new LinkedHashMap<>();

        if (subjectItems != null) {
            int autoOrder = 1;
            for (ClassSubjectItemDTO item : subjectItems) {
                if (item == null || item.getSubjectId() == null || !keepSubjectIds.add(item.getSubjectId())) {
                    continue;
                }

                Integer subjectId = item.getSubjectId();
                Subject subject = subjectRepository.findById(subjectId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Дисципліну з ID " + subjectId + " не знайдено."));

                int order = (item.getJournalOrder() != null && item.getJournalOrder() > 0)
                        ? item.getJournalOrder()
                        : autoOrder;
                autoOrder = Math.max(autoOrder + 1, order + 1);
                subjectOrderMap.put(subjectId, order);

                List<Enrollment> subEnrolls = subgroupEnrollmentsBySubject.get(subjectId);
                if (subEnrolls != null && !subEnrolls.isEmpty()) {
                    for (Enrollment subEn : subEnrolls) {
                        subEn.setJournalOrder(order);
                        enrollmentRepository.save(subEn);
                    }
                    continue;
                }

                Enrollment enrollment = existingBySubjectId.get(subjectId);
                if (enrollment == null) {
                    enrollment = new Enrollment();
                    enrollment.setSchool(school);
                    enrollment.setStudyGroup(group);
                    enrollment.setSubject(subject);
                }

                enrollment.setJournalOrder(order);
                if (item.getTeacherId() != null) {
                    User teacher = userRepository.findById(item.getTeacherId())
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Викладача з ID " + item.getTeacherId() + " не знайдено."));
                    enrollment.setTeacher(teacher);
                } else {
                    enrollment.setTeacher(null);
                }

                enrollmentRepository.save(enrollment);
            }
        }

        for (Enrollment oldEnrollment : existingWholeClass) {
            Integer subjId = oldEnrollment.getSubject().getId();
            if (!keepSubjectIds.contains(subjId)) {
                if (lessonSessionRepository.existsByEnrollmentId(oldEnrollment.getId())) {
                    throw new IllegalStateException(
                            "Неможливо видалити дисципліну «" + oldEnrollment.getSubject().getName()
                            + "», оскільки в журналі вже є проведені уроки або оцінки.");
                }
                enrollmentRepository.delete(oldEnrollment);
            }
        }

        return subjectOrderMap;
    }

    private void syncIndividualStudentEnrollments(School school,
                                                  StudyGroup group,
                                                  Map<Integer, Integer> subjectOrderMap) {
        List<User> individualStudents = group.getIndividualStudents();
        if (individualStudents.isEmpty() || subjectOrderMap.isEmpty()) {
            return;
        }

        List<Enrollment> classEnrollments = enrollmentRepository
                .findByStudyGroupIdOrderByJournalOrderAscIdAsc(group.getId());
        Map<Integer, User> defaultTeacherBySubject = new HashMap<>();
        for (Enrollment en : classEnrollments) {
            if (en.getSubject() != null && en.getTeacher() != null) {
                defaultTeacherBySubject.putIfAbsent(en.getSubject().getId(), en.getTeacher());
            }
        }

        Map<Integer, List<Enrollment>> subgroupEnrolls = getSubgroupEnrollmentsBySubject(group.getId());
        for (Map.Entry<Integer, List<Enrollment>> entry : subgroupEnrolls.entrySet()) {
            for (Enrollment en : entry.getValue()) {
                if (en.getTeacher() != null) {
                    defaultTeacherBySubject.putIfAbsent(entry.getKey(), en.getTeacher());
                }
            }
        }

        for (User student : individualStudents) {
            for (Map.Entry<Integer, Integer> entry : subjectOrderMap.entrySet()) {
                Integer subjectId = entry.getKey();
                Integer order = entry.getValue();

                Enrollment indEnrollment = enrollmentRepository
                        .findByStudentIdAndSubjectId(student.getId(), subjectId)
                        .orElseGet(() -> {
                            Subject subject = subjectRepository.findById(subjectId).orElse(null);
                            if (subject == null) {
                                return null;
                            }
                            Enrollment created = new Enrollment();
                            created.setSchool(school);
                            created.setStudent(student);
                            created.setSubject(subject);
                            created.setTeacher(defaultTeacherBySubject.get(subjectId));
                            return created;
                        });

                if (indEnrollment != null) {
                    indEnrollment.setJournalOrder(order);
                    if (indEnrollment.getTeacher() == null && defaultTeacherBySubject.containsKey(subjectId)) {
                        indEnrollment.setTeacher(defaultTeacherBySubject.get(subjectId));
                    }
                    enrollmentRepository.save(indEnrollment);
                }
            }
        }
    }

    @Transactional
    public void splitSubjectIntoSubgroups(School school, SubgroupSplitRequestDTO request) {
        if (request == null || request.getParentGroupId() == null || request.getSubjectId() == null) {
            throw new IllegalArgumentException("Не вказано клас або дисципліну для поділу на підгрупи.");
        }

        StudyGroup parentGroup = studyGroupRepository.findById(request.getParentGroupId())
                .orElseThrow(() -> new IllegalArgumentException("Основний клас не знайдено."));
        if (parentGroup.getSchool() != null && !parentGroup.getSchool().getId().equals(school.getId())) {
            throw new IllegalArgumentException("Доступ до класу іншого закладу заборонено.");
        }

        Subject subject = subjectRepository.findById(request.getSubjectId())
                .orElseThrow(() -> new IllegalArgumentException("Дисципліну не знайдено."));

        if (request.getSubgroups() == null || request.getSubgroups().size() < 2) {
            throw new IllegalArgumentException("Для поділу необхідно створити щонайменше 2 підгрупи.");
        }

        Set<Integer> allowedOnsiteIds = parentGroup.getOnsiteStudents().stream()
                .map(User::getId)
                .collect(Collectors.toSet());

        Map<Integer, User> onsiteUserMap = parentGroup.getOnsiteStudents().stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        int journalOrder = (request.getJournalOrder() != null && request.getJournalOrder() > 0)
                ? request.getJournalOrder()
                : enrollmentRepository.findByStudyGroupIdAndSubjectId(parentGroup.getId(), subject.getId())
                        .map(Enrollment::getJournalOrder)
                        .orElse(100);

        enrollmentRepository.findByStudyGroupIdAndSubjectId(parentGroup.getId(), subject.getId())
                .ifPresent(wholeClassEnrollment -> {
                    if (lessonSessionRepository.existsByEnrollmentId(wholeClassEnrollment.getId())) {
                        throw new IllegalStateException(
                                "Неможливо поділити дисципліну на підгрупи, оскільки в загальному журналі класу вже є уроки.");
                    }
                    enrollmentRepository.delete(wholeClassEnrollment);
                });

        List<Enrollment> existingSubgroupEnrollments = getSubgroupEnrollmentsBySubject(parentGroup.getId())
                .getOrDefault(subject.getId(), List.of());
        Map<Integer, StudyGroup> existingSubgroupsById = new HashMap<>();
        for (Enrollment en : existingSubgroupEnrollments) {
            if (en.getStudyGroup() != null) {
                existingSubgroupsById.put(en.getStudyGroup().getId(), en.getStudyGroup());
            }
        }

        Set<Integer> keptSubgroupIds = new HashSet<>();
        Set<Integer> assignedStudentsAcrossSubgroups = new HashSet<>();

        int subNumber = 1;
        for (SubgroupSplitRequestDTO.SubgroupItemDTO item : request.getSubgroups()) {
            StudyGroup subgroup;
            if (item.getSubgroupId() != null && existingSubgroupsById.containsKey(item.getSubgroupId())) {
                subgroup = existingSubgroupsById.get(item.getSubgroupId());
            } else {
                subgroup = new StudyGroup();
                subgroup.setSchool(school);
                subgroup.setParentGroup(parentGroup);
                subgroup.setGroupType("SUBGROUP");
                subgroup.setAcademicYear(parentGroup.getAcademicYear());
                subgroup.setIsActive(true);
            }

            subgroup.setShift(parentGroup.getShift());

            String defaultSubName = parentGroup.getName() + " — " + subject.getName() + " (Підгрупа " + subNumber + ")";
            subgroup.setName((item.getName() == null || item.getName().isBlank())
                    ? defaultSubName
                    : item.getName().trim());
            subNumber++;

            User teacher = null;
            if (item.getTeacherId() != null) {
                teacher = userRepository.findById(item.getTeacherId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Викладача з ID " + item.getTeacherId() + " не знайдено."));
            }
            subgroup.setCurator(teacher);

            subgroup.getGroupStudents().clear();
            int idx = 1;
            if (item.getStudentIds() != null) {
                for (Integer stId : item.getStudentIds()) {
                    if (stId == null || !allowedOnsiteIds.contains(stId)) {
                        continue;
                    }
                    if (!assignedStudentsAcrossSubgroups.add(stId)) {
                        throw new IllegalArgumentException(
                                "Учень «" + onsiteUserMap.get(stId).getFullName()
                                + "» доданий одразу до кількох підгруп з однієї дисципліни.");
                    }
                    subgroup.getGroupStudents().add(
                            new StudyGroupStudent(subgroup, onsiteUserMap.get(stId), StudyMode.ONSITE, idx++)
                    );
                }
            }

            subgroup = studyGroupRepository.save(subgroup);
            keptSubgroupIds.add(subgroup.getId());

            Enrollment subEnrollment = enrollmentRepository
                    .findByStudyGroupIdAndSubjectId(subgroup.getId(), subject.getId())
                    .orElseGet(Enrollment::new);
            subEnrollment.setSchool(school);
            subEnrollment.setStudyGroup(subgroup);
            subEnrollment.setSubject(subject);
            subEnrollment.setTeacher(teacher);
            subEnrollment.setJournalOrder(journalOrder);
            enrollmentRepository.save(subEnrollment);
        }

        for (Enrollment oldSubEn : existingSubgroupEnrollments) {
            StudyGroup oldSub = oldSubEn.getStudyGroup();
            if (oldSub != null && !keptSubgroupIds.contains(oldSub.getId())) {
                if (lessonSessionRepository.existsByEnrollmentId(oldSubEn.getId())) {
                    throw new IllegalStateException(
                            "Неможливо видалити підгрупу «" + oldSub.getName()
                            + "», оскільки в її журналі вже є проведені уроки.");
                }
                enrollmentRepository.delete(oldSubEn);
                studyGroupRepository.delete(oldSub);
            }
        }
    }

    @Transactional
    public void copySubgroupSplitFromSubject(School school,
                                             Integer parentGroupId,
                                             Integer sourceSubjectId,
                                             Integer targetSubjectId) {
        Map<Integer, List<Enrollment>> bySubject = getSubgroupEnrollmentsBySubject(parentGroupId);
        List<Enrollment> sourceEnrollments = bySubject.get(sourceSubjectId);
        if (sourceEnrollments == null || sourceEnrollments.isEmpty()) {
            throw new IllegalArgumentException("Для обраної дисципліни-зразка ще не налаштовано підгрупи.");
        }

        Subject targetSubject = subjectRepository.findById(targetSubjectId)
                .orElseThrow(() -> new IllegalArgumentException("Цільову дисципліну не знайдено."));
        StudyGroup parentGroup = studyGroupRepository.findById(parentGroupId)
                .orElseThrow(() -> new IllegalArgumentException("Основний клас не знайдено."));

        int targetOrder = enrollmentRepository.findByStudyGroupIdAndSubjectId(parentGroupId, targetSubjectId)
                .map(Enrollment::getJournalOrder)
                .orElse(100);

        SubgroupSplitRequestDTO copyRequest = new SubgroupSplitRequestDTO();
        copyRequest.setParentGroupId(parentGroupId);
        copyRequest.setSubjectId(targetSubjectId);
        copyRequest.setJournalOrder(targetOrder);

        int idx = 1;
        for (Enrollment srcEn : sourceEnrollments) {
            StudyGroup srcSub = srcEn.getStudyGroup();
            SubgroupSplitRequestDTO.SubgroupItemDTO item = new SubgroupSplitRequestDTO.SubgroupItemDTO();
            item.setName(parentGroup.getName() + " — " + targetSubject.getName() + " (Підгрупа " + idx + ")");
            item.setTeacherId(null);
            item.setStudentIds(srcSub.getOnsiteStudents().stream().map(User::getId).toList());
            copyRequest.getSubgroups().add(item);
            idx++;
        }

        splitSubjectIntoSubgroups(school, copyRequest);
    }

    @Transactional(readOnly = true)
    public ClassDetailsResponseDTO getClassDetails(School school, Integer groupId) {
        StudyGroup group = studyGroupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("Клас не знайдено."));
        if (group.getSchool() != null && !group.getSchool().getId().equals(school.getId())) {
            throw new IllegalArgumentException("Доступ до класу іншого закладу заборонено.");
        }

        ClassDetailsResponseDTO dto = new ClassDetailsResponseDTO();
        dto.setId(group.getId());
        dto.setName(group.getName());
        dto.setGroupType(group.getGroupType());
        dto.setAcademicYear(group.getAcademicYear());
        dto.setCuratorId(group.getCurator() != null ? group.getCurator().getId() : null);
        dto.setShiftId(group.getShift() != null ? group.getShift().getId() : null);
        dto.setShiftName(group.getShift() != null ? group.getShift().getName() : null);

        List<StudyGroupStudent> links = groupStudentRepository
                .findByStudyGroupIdOrderByJournalIndexAscIdAsc(group.getId());
        for (StudyGroupStudent link : links) {
            ClassStudentItemDTO stDto = new ClassStudentItemDTO();
            stDto.setStudentId(link.getStudent().getId());
            stDto.setFullName(link.getStudent().getFullName());
            stDto.setStudyMode(link.getStudyMode().name());
            stDto.setJournalIndex(link.getJournalIndex());
            dto.getStudents().add(stDto);
        }

        Map<Integer, List<Enrollment>> subgroupEnrollments = getSubgroupEnrollmentsBySubject(group.getId());
        for (Map.Entry<Integer, List<Enrollment>> entry : subgroupEnrollments.entrySet()) {
            List<SubgroupSplitRequestDTO.SubgroupItemDTO> subDtos = new ArrayList<>();
            for (Enrollment en : entry.getValue()) {
                StudyGroup sub = en.getStudyGroup();
                SubgroupSplitRequestDTO.SubgroupItemDTO subDto = new SubgroupSplitRequestDTO.SubgroupItemDTO();
                subDto.setSubgroupId(sub.getId());
                subDto.setName(sub.getName());
                subDto.setTeacherId(en.getTeacher() != null ? en.getTeacher().getId() : null);
                subDto.setStudentIds(sub.getOnsiteStudents().stream().map(User::getId).toList());
                subDtos.add(subDto);
            }
            dto.getSubgroupsBySubject().put(entry.getKey(), subDtos);
        }

        Map<Integer, ClassSubjectItemDTO> subjectMap = new LinkedHashMap<>();

        List<Enrollment> wholeClassEnrollments = enrollmentRepository
                .findByStudyGroupIdOrderByJournalOrderAscIdAsc(group.getId());
        for (Enrollment en : wholeClassEnrollments) {
            ClassSubjectItemDTO item = new ClassSubjectItemDTO();
            item.setSubjectId(en.getSubject().getId());
            item.setSubjectName(en.getSubject().getName());
            item.setJournalOrder(en.getJournalOrder());
            item.setTeacherId(en.getTeacher() != null ? en.getTeacher().getId() : null);
            item.setTeacherName(en.getTeacherDisplayName());
            item.setHasSubgroups(false);
            subjectMap.put(en.getSubject().getId(), item);
        }

        for (Map.Entry<Integer, List<Enrollment>> entry : subgroupEnrollments.entrySet()) {
            Enrollment first = entry.getValue().get(0);
            ClassSubjectItemDTO item = new ClassSubjectItemDTO();
            item.setSubjectId(first.getSubject().getId());
            item.setSubjectName(first.getSubject().getName());
            item.setJournalOrder(first.getJournalOrder());
            item.setHasSubgroups(true);
            item.setTeacherName("Поділено на " + entry.getValue().size() + " підгр.");
            subjectMap.put(first.getSubject().getId(), item);
        }

        List<ClassSubjectItemDTO> sortedSubjects = new ArrayList<>(subjectMap.values());
        sortedSubjects.sort(Comparator.comparingInt(s -> s.getJournalOrder() != null ? s.getJournalOrder() : 100));
        dto.setSubjects(sortedSubjects);

        return dto;
    }

    @Transactional(readOnly = true)
    public List<Enrollment> getStudentReportCardEnrollments(Integer studentId, Integer mainGroupId) {
        StudyGroup mainGroup = studyGroupRepository.findById(mainGroupId).orElse(null);
        if (mainGroup == null) {
            return enrollmentRepository.findByStudentIdOrderByJournalOrderAscIdAsc(studentId);
        }

        StudyMode mode = mainGroup.getStudentStudyMode(studentId);
        if (mode == StudyMode.INDIVIDUAL) {
            return enrollmentRepository.findByStudentIdOrderByJournalOrderAscIdAsc(studentId);
        }

        Map<Integer, Enrollment> resolvedBySubject = new LinkedHashMap<>();

        for (Enrollment classEn : enrollmentRepository.findByStudyGroupIdOrderByJournalOrderAscIdAsc(mainGroupId)) {
            resolvedBySubject.put(classEn.getSubject().getId(), classEn);
        }

        Map<Integer, List<Enrollment>> subgroupEnrolls = getSubgroupEnrollmentsBySubject(mainGroupId);
        for (Map.Entry<Integer, List<Enrollment>> entry : subgroupEnrolls.entrySet()) {
            for (Enrollment subEn : entry.getValue()) {
                boolean studentInSubgroup = subEn.getStudyGroup().getGroupStudents().stream()
                        .anyMatch(sgs -> sgs.getStudent() != null && studentId.equals(sgs.getStudent().getId()));
                if (studentInSubgroup) {
                    resolvedBySubject.put(entry.getKey(), subEn);
                    break;
                }
            }
        }

        List<Enrollment> result = new ArrayList<>(resolvedBySubject.values());
        result.sort(Comparator.comparingInt(Enrollment::getJournalOrder));
        return result;
    }

    private Map<Integer, List<Enrollment>> getSubgroupEnrollmentsBySubject(Integer parentGroupId) {
        Map<Integer, List<Enrollment>> map = new LinkedHashMap<>();
        List<StudyGroup> subgroups = studyGroupRepository.findByParentGroupIdOrderByNameAsc(parentGroupId);
        for (StudyGroup sub : subgroups) {
            List<Enrollment> subEnrolls = enrollmentRepository.findByStudyGroupIdOrderByJournalOrderAscIdAsc(sub.getId());
            for (Enrollment en : subEnrolls) {
                if (en.getSubject() != null) {
                    map.computeIfAbsent(en.getSubject().getId(), k -> new ArrayList<>()).add(en);
                }
            }
        }
        return map;
    }
}