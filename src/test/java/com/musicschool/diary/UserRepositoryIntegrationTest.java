package com.musicschool.diary;

import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
public class UserRepositoryIntegrationTest {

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

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldSaveAndFindUserSuccessfully() {
        User student = new User();
        student.setUsername("teststudent");
        student.setPassword("testpass");
        student.setFullName("Петро Петренко");
        student.setRole("STUDENT");
        student.setIsActive(true);

        userRepository.save(student);

        Optional<User> foundStudent = userRepository.findByUsername("teststudent");
        
        assertThat(foundStudent).isPresent();
        assertThat(foundStudent.get().getFullName()).isEqualTo("Петро Петренко");
        assertThat(foundStudent.get().getRole()).isEqualTo("STUDENT");
    }

    @Test
    void shouldFindUsersByRole() {
        User teacher1 = new User();
        teacher1.setUsername("teacher1");
        teacher1.setPassword("pass");
        teacher1.setFullName("Вчитель 1");
        teacher1.setRole("TEACHER");
        teacher1.setIsActive(true);
        userRepository.save(teacher1);

        User teacher2 = new User();
        teacher2.setUsername("teacher2");
        teacher2.setPassword("pass");
        teacher2.setFullName("Вчитель 2");
        teacher2.setRole("TEACHER");
        teacher2.setIsActive(true);
        userRepository.save(teacher2);

        List<User> teachers = userRepository.findByRole("TEACHER");

        assertThat(teachers).hasSizeGreaterThanOrEqualTo(2);
        assertThat(teachers).extracting(User::getRole).containsOnly("TEACHER");
    }
}