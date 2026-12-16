package com.musicschool.diary.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.musicschool.diary.entity.Notification;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.NotificationRepository;
import com.musicschool.diary.service.TeacherSseHub;

import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/teacher/api/notifications")
public class TeacherNotificationController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final NotificationRepository notificationRepository;
    private final TeacherSseHub teacherSseHub;

    public TeacherNotificationController(NotificationRepository notificationRepository,
                                         TeacherSseHub teacherSseHub) {
        this.notificationRepository = notificationRepository;
        this.teacherSseHub = teacherSseHub;
    }

    private User getAuthenticatedTeacher(HttpSession session) {
        Object attr = session.getAttribute("user");
        if (attr instanceof User user && "TEACHER".equals(user.getRole())) {
            return user;
        }
        return null;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamNotifications(HttpSession session) {
        User teacher = getAuthenticatedTeacher(session);
        if (teacher == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(teacherSseHub.subscribe(teacher.getId()));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<?> getRecentNotifications(HttpSession session) {
        User teacher = getAuthenticatedTeacher(session);
        if (teacher == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<Notification> items = notificationRepository
                .findTop30ByUserIdOrderByCreatedAtDescIdDesc(teacher.getId());
        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(teacher.getId());

        List<Map<String, Object>> payload = items.stream()
                .map(this::toDto)
                .toList();

        return ResponseEntity.ok(Map.of(
                "unreadCount", unreadCount,
                "items", payload
        ));
    }

    @PostMapping("/{id}/read")
    @Transactional
    public ResponseEntity<?> markOneAsRead(@PathVariable Integer id, HttpSession session) {
        User teacher = getAuthenticatedTeacher(session);
        if (teacher == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        notificationRepository.findByIdAndUserId(id, teacher.getId()).ifPresent(n -> {
            if (!Boolean.TRUE.equals(n.getIsRead())) {
                n.setIsRead(true);
                notificationRepository.save(n);
            }
        });

        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(teacher.getId());
        return ResponseEntity.ok(Map.of(
                "ok", true,
                "unreadCount", unreadCount
        ));
    }

    @PostMapping("/read-all")
    @Transactional
    public ResponseEntity<?> markAllAsRead(HttpSession session) {
        User teacher = getAuthenticatedTeacher(session);
        if (teacher == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        int updated = notificationRepository.markAllAsReadByUserId(teacher.getId());
        return ResponseEntity.ok(Map.of(
                "ok", true,
                "updated", updated,
                "unreadCount", 0
        ));
    }

    private Map<String, Object> toDto(Notification n) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", n.getId());
        map.put("category", n.getCategory() != null ? n.getCategory() : "GENERAL");
        map.put("title", n.getTitle() != null ? n.getTitle() : "Оновлення розкладу");
        map.put("message", n.getMessage());
        map.put("actionUrl", n.getActionUrl() != null ? n.getActionUrl() : "/teacher/schedule");
        map.put("isRead", Boolean.TRUE.equals(n.getIsRead()));
        map.put("timeLabel", formatRelativeTime(n.getCreatedAt()));
        map.put("createdAt", n.getCreatedAt() != null ? n.getCreatedAt().toString() : "");
        return map;
    }

    private String formatRelativeTime(LocalDateTime createdAt) {
        if (createdAt == null) {
            return "";
        }
        LocalDateTime now = LocalDateTime.now();
        long minutes = ChronoUnit.MINUTES.between(createdAt, now);
        if (minutes < 1) {
            return "Щойно";
        }
        if (minutes < 60) {
            return minutes + " хв тому";
        }
        LocalDate createdDate = createdAt.toLocalDate();
        LocalDate today = now.toLocalDate();
        if (createdDate.equals(today)) {
            return "Сьогодні, " + createdAt.format(TIME_FMT);
        }
        if (createdDate.equals(today.minusDays(1))) {
            return "Вчора, " + createdAt.format(TIME_FMT);
        }
        return createdAt.format(DATE_TIME_FMT);
    }
}