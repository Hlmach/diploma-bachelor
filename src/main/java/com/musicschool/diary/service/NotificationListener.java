package com.musicschool.diary.service;

import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import com.musicschool.diary.entity.AuditLog;
import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.repository.AuditLogRepository;
import com.musicschool.diary.repository.NotificationRepository;

@Service
public class NotificationListener {

    private final AuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;

    public NotificationListener(AuditLogRepository auditLogRepository, NotificationRepository notificationRepository) {
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
    }

    @RabbitListener(queuesToDeclare = @Queue("admin-audit-queue"))
    public void processAuditLog(String message) {
        auditLogRepository.save(new AuditLog(message));
        System.out.println("[RabbitMQ Аудит] Записано лог дії: " + message);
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