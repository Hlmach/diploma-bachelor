package com.musicschool.diary.service;

import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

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

    public NotificationListener(AuditLogRepository auditLogRepository,
                                NotificationRepository notificationRepository,
                                SchoolRepository schoolRepository) {
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
        this.schoolRepository = schoolRepository;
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
}