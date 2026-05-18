package com.musicschool.diary;

import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class AdminControllerRabbitTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private ParentStudentLinkRepository parentLinkRepository;

    @Test
    void saveUserShouldSendMessageToRabbitMQ() throws Exception {
        User adminUser = new User();
        adminUser.setUsername("admin");
        adminUser.setRole("ADMIN");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", adminUser);

        User savedStudent = new User();
        savedStudent.setId(999);
        savedStudent.setFullName("Новий Учень Тест");
        savedStudent.setRole("STUDENT");
        savedStudent.setIsActive(true);

        when(userRepository.save(any(User.class))).thenReturn(savedStudent);

        mockMvc.perform(post("/admin/user/save")
                .session(session)
                .param("fullName", "Новий Учень Тест")
                .param("username", "testuser")
                .param("password", "testpass")
                .param("role", "STUDENT")
                .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/dashboard?activeTab=users"));

        verify(rabbitTemplate).convertAndSend(
                eq("admin-audit-queue"), 
                contains("Новий Учень Тест")
        );

        verify(rabbitTemplate).convertAndSend(
                eq("student-notifications-queue"), 
                contains("999:")
        );
    }
}