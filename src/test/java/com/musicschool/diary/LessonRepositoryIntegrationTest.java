package com.musicschool.diary;

import com.musicschool.diary.entity.*;
import com.musicschool.diary.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
@Transactional
class LessonRepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private LessonSessionRepository lessonSessionRepository;

    @Autowired
    private LessonRecordRepository lessonRecordRepository;

    @Test
    void shouldSaveAndFilterHybridLessonSessionsAndRecords() {
        User teacher = new User();
        teacher.setUsername("test_teacher_hybrid");
        teacher.setPassword("hashed_pass");
        teacher.setFullName("Викладач Тестовий");
        teacher.setRole("TEACHER");
        teacher.setIsActive(true);
        teacher = userRepository.save(teacher);

        User student1 = new User();
        student1.setUsername("test_student_1");
        student1.setPassword("hashed_pass");
        student1.setFullName("Учень Перший");
        student1.setRole("STUDENT");
        student1.setIsActive(true);
        student1 = userRepository.save(student1);

        User student2 = new User();
        student2.setUsername("test_student_2");
        student2.setPassword("hashed_pass");
        student2.setFullName("Учень Другий");
        student2.setRole("STUDENT");
        student2.setIsActive(true);
        student2 = userRepository.save(student2);

        Subject subject = new Subject();
        subject.setName("Теорія музики (тест)");
        subject.setDefaultFormat(TeachingFormat.HYBRID);
        subject = subjectRepository.save(subject);

        StudyGroup group = new StudyGroup();
        group.setName("Тестовий клас 3-А");
        group.setGroupType(GroupType.CLASS);
        group.setAcademicYear("2026-2027");
        group.setCurator(teacher);
        group.setStudents(Set.of(student1, student2));
        group = studyGroupRepository.save(group);

        Enrollment groupEnrollment = new Enrollment();
        groupEnrollment.setStudyGroup(group);
        groupEnrollment.setTeacher(teacher);
        groupEnrollment.setSubject(subject);
        groupEnrollment = enrollmentRepository.save(groupEnrollment);

        LessonSession session = new LessonSession();
        session.setEnrollment(groupEnrollment);
        session.setLessonDate(LocalDateTime.now().minusDays(1));
        session.setLessonType("THEORY");
        session.setTopic("Інтервали та акорди");
        session.setHomework("Вправа 12");

        LessonRecord rec1 = new LessonRecord();
        rec1.setStudent(student1);
        rec1.setGrade(11);
        rec1.setIsPresent(true);
        session.addRecord(rec1);

        LessonRecord rec2 = new LessonRecord();
        rec2.setStudent(student2);
        rec2.setGrade(null);
        rec2.setIsPresent(false);
        session.addRecord(rec2);

        LessonSession savedSession = lessonSessionRepository.save(session);
        assertNotNull(savedSession.getId());
        assertEquals(2, savedSession.getRecords().size());

        List<Enrollment> student1Enrollments = enrollmentRepository.findAllForStudent(student1.getId());
        assertEquals(1, student1Enrollments.size());
        assertTrue(student1Enrollments.get(0).isGroupEnrollment());

        List<LessonRecord> filteredRecords = lessonRecordRepository.findStudentRecordsWithFilters(
                student1.getId(),
                groupEnrollment.getId(),
                "THEORY",
                LocalDateTime.now().minusDays(7),
                LocalDateTime.now(),
                Sort.by(Sort.Direction.DESC, "session.lessonDate")
        );

        assertEquals(1, filteredRecords.size());
        assertEquals(11, filteredRecords.get(0).getGrade());
        assertEquals("Інтервали та акорди", filteredRecords.get(0).getTopic());
    }
}