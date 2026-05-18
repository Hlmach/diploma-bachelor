package com.musicschool.diary;

import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.Lesson;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
public class LessonRepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("test_diary_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
    }

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private LessonRepository lessonRepository;

    @Test
    void shouldFindLessonsWithFilters() {
        User student = new User();
        student.setUsername("stud1"); student.setPassword("p");
        student.setFullName("Учень"); student.setRole("STUDENT"); student.setIsActive(true);
        userRepository.save(student);

        User teacher = new User();
        teacher.setUsername("teach1"); teacher.setPassword("p");
        teacher.setFullName("Вчитель"); teacher.setRole("TEACHER"); teacher.setIsActive(true);
        userRepository.save(teacher);

        Subject subject = new Subject();
        subject.setName("Гітара");
        subjectRepository.save(subject);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setTeacher(teacher);
        enrollment.setSubject(subject);
        enrollmentRepository.save(enrollment);

        Lesson lesson1 = new Lesson();
        lesson1.setEnrollment(enrollment);
        lesson1.setLessonType("EXAM");
        lesson1.setLessonDate(LocalDateTime.of(2025, 5, 20, 10, 0));
        lessonRepository.save(lesson1);

        Lesson lesson2 = new Lesson();
        lesson2.setEnrollment(enrollment);
        lesson2.setLessonType("PRACTICAL");
        lesson2.setLessonDate(LocalDateTime.of(2025, 5, 22, 10, 0));
        lessonRepository.save(lesson2);

        Sort sort = Sort.by(Sort.Direction.DESC, "lessonDate");
        List<Lesson> results = lessonRepository.findStudentLessonsWithFilters(
                student.getId(), null, "EXAM", null, null, sort
        );

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getLessonType()).isEqualTo("EXAM");
    }
}