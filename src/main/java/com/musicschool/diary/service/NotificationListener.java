package com.musicschool.diary.service;

import java.util.Map;

import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.musicschool.diary.dto.ScheduleNotificationEvent;
import com.musicschool.diary.entity.AuditLog;
import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.repository.AuditLogRepository;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.repository.SchoolRepository;

@Service
public class NotificationListener {

    private final AuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;
    private final SchoolRepository schoolRepository;
    private final ObjectMapper objectMapper;
    private final TeacherSseHub teacherSseHub;

    public NotificationListener(AuditLogRepository auditLogRepository,
                                NotificationRepository notificationRepository,
                                SchoolRepository schoolRepository,
                                ObjectMapper objectMapper,
                                TeacherSseHub teacherSseHub) {
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
        this.schoolRepository = schoolRepository;
        this.objectMapper = objectMapper;
        this.teacherSseHub = teacherSseHub;
    }

    @RabbitListener(queuesToDeclare = @Queue("admin-audit-queue"))
    public void processAuditLog(String rawMessage) {
        if (rawMessage != null && rawMessage.startsWith("SCHOOL:")) {
            String[] parts = rawMessage.split(":", 3);
            if (parts.length == 3) {
                try {
                    Integer schoolId = Integer.parseInt(parts[1]);
                    School school = schoolRepository.findById(schoolId).orElse(null);
                    auditLogRepository.save(new AuditLog(school, parts[2]));
                    System.out.println("[RabbitMQ Аудит | Заклад #" + schoolId + "] " + parts[2]);
                    return;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        auditLogRepository.save(new AuditLog(rawMessage));
        System.out.println("[RabbitMQ Аудит] Записано лог дії: " + rawMessage);
    }

    @RabbitListener(queuesToDeclare = @Queue("student-notifications-queue"))
    public void processStudentNotification(String payload) {
        try {
            String[] parts = payload.split(":", 2);
            Integer userId = Integer.parseInt(parts[0]);
            String message = parts[1];

            notificationRepository.save(new Notification(userId, message));
            System.out.println("[RabbitMQ Дзвіночок] Створено сповіщення для користувача ID " + userId);
        } catch (Exception e) {
            System.err.println("[RabbitMQ Помилка] Невірний формат повідомлення: " + payload);
        }
    }

    @RabbitListener(queuesToDeclare = @Queue(ScheduleNotificationPublisher.QUEUE_NAME))
    public void processTeacherScheduleNotification(String payload) {
        try {
            ScheduleNotificationEvent event = objectMapper.readValue(payload, ScheduleNotificationEvent.class);
            if (event.recipientUserId() == null) {
                return;
            }
            if (event.eventKey() != null
                    && notificationRepository.existsByUserIdAndEventKey(event.recipientUserId(), event.eventKey())) {
                return;
            }

            Notification saved = notificationRepository.save(new Notification(
                    event.recipientUserId(),
                    event.category(),
                    event.title(),
                    event.message(),
                    event.actionUrl(),
                    event.eventKey()
            ));

            Map<String, Object> dto = Map.of(
                    "id", saved.getId(),
                    "category", saved.getCategory(),
                    "title", saved.getTitle() != null ? saved.getTitle() : "Оновлення розкладу",
                    "message", saved.getMessage(),
                    "actionUrl", saved.getActionUrl() != null ? saved.getActionUrl() : "/teacher/schedule",
                    "isRead", saved.getIsRead(),
                    "timeLabel", "Щойно",
                    "createdAt", saved.getCreatedAt().toString()
            );

            teacherSseHub.pushToUser(event.recipientUserId(), dto);
            System.out.println("[RabbitMQ Розклад] Створено сповіщення для викладача ID " + event.recipientUserId());
        } catch (Exception e) {
            System.err.println("[RabbitMQ Помилка] Не вдалося обробити сповіщення вчителя: " + e.getMessage());
        }
    }
}