package com.musicschool.diary.service;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.musicschool.diary.dto.ScheduleNotificationEvent;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.ScheduleSlot;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.TeacherSubstitution;
import com.musicschool.diary.entity.User;

@Service
public class ScheduleNotificationPublisher {

    public static final String QUEUE_NAME = "teacher-schedule-notifications-queue";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public ScheduleNotificationPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void notifySubstitutionAssigned(TeacherSubstitution sub) {
        if (sub == null || sub.getEnrollment() == null) return;

        Enrollment en = sub.getEnrollment();
        User substitute = sub.getSubstituteTeacher();
        User original = sub.getOriginalTeacher();
        String targetName = en.getTargetDisplayName();
        String subjectName = en.getSubject() != null ? en.getSubject().getName() : "Предмет";
        String period = formatPeriod(sub);
        String reasonPart = (sub.getReason() != null && !sub.getReason().isBlank())
                ? " Причина: " + sub.getReason() + "."
                : "";

        // 1. Вчителю, якому призначили заміну
        if (substitute != null && substitute.getId() != null) {
            String origName = original != null ? original.getFullName() : "основного викладача";
            publish(new ScheduleNotificationEvent(
                    "sub-assign-" + sub.getId() + "-" + substitute.getId(),
                    substitute.getId(),
                    "MY_SUBSTITUTION",
                    "Вам призначено заміну",
                    String.format("%s: %s — %s замість %s.%s",
                            period, targetName, subjectName, origName, reasonPart),
                    "/teacher/dashboard?enrollmentId=" + en.getId()
            ));
        }

        // 2. Класному керівнику (якщо курс груповий або підгрупа класу)
        User curator = resolveCurator(en);
        if (curator != null && curator.getId() != null) {
            String subName = substitute != null ? substitute.getFullName() : "іншого викладача";
            String origName = original != null ? original.getFullName() : "викладача";
            publish(new ScheduleNotificationEvent(
                    "sub-class-" + sub.getId() + "-" + curator.getId(),
                    curator.getId(),
                    "CLASS_SUBSTITUTION",
                    "Заміна у класі " + targetName,
                    String.format("%s з предмета «%s» замість %s заняття проведе %s.%s",
                            period, subjectName, origName, subName, reasonPart),
                    "/teacher/curator/schedule?groupId=" + resolveMainGroupId(en)
            ));
        }

        // 3. Основному викладачу (якщо це не він сам)
        if (original != null && original.getId() != null
                && (substitute == null || !Objects.equals(original.getId(), substitute.getId()))) {
            String subName = substitute != null ? substitute.getFullName() : "колегу";
            publish(new ScheduleNotificationEvent(
                    "sub-orig-" + sub.getId() + "-" + original.getId(),
                    original.getId(),
                    "MY_SUBSTITUTION",
                    "Ваш курс передано на заміну",
                    String.format("%s: %s — %s проводитиме %s.",
                            period, targetName, subjectName, subName),
                    "/teacher/schedule"
            ));
        }
    }

    public void notifySubstitutionCancelled(TeacherSubstitution sub, boolean deleted) {
        if (sub == null || sub.getEnrollment() == null) return;

        Enrollment en = sub.getEnrollment();
        User substitute = sub.getSubstituteTeacher();
        String targetName = en.getTargetDisplayName();
        String subjectName = en.getSubject() != null ? en.getSubject().getName() : "Предмет";
        String actionLabel = deleted ? "Скасовано заміну" : "Достроково завершено заміну";
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        if (substitute != null && substitute.getId() != null) {
            publish(new ScheduleNotificationEvent(
                    "sub-cancel-" + sub.getId() + "-" + substitute.getId() + "-" + suffix,
                    substitute.getId(),
                    "MY_SUBSTITUTION",
                    actionLabel,
                    String.format("%s для %s (%s). Ваш графік оновлено.", actionLabel, targetName, subjectName),
                    "/teacher/schedule"
            ));
        }

        User curator = resolveCurator(en);
        if (curator != null && curator.getId() != null) {
            publish(new ScheduleNotificationEvent(
                    "sub-class-cancel-" + sub.getId() + "-" + curator.getId() + "-" + suffix,
                    curator.getId(),
                    "CLASS_SUBSTITUTION",
                    actionLabel + " у класі " + targetName,
                    String.format("%s з предмета «%s».", actionLabel, subjectName),
                    "/teacher/curator/schedule?groupId=" + resolveMainGroupId(en)
            ));
        }
    }

    public void notifyScheduleSlotChanged(ScheduleSlot slot, String changeType) {
        if (slot == null || slot.getEnrollment() == null) return;

        Enrollment en = slot.getEnrollment();
        String targetName = en.getTargetDisplayName();
        String subjectName = en.getSubject() != null ? en.getSubject().getName() : "Предмет";
        String dayUa = formatDayUa(slot.getDayOfWeek());
        String timeRange = (slot.getStartTime() != null && slot.getEndTime() != null)
                ? slot.getStartTime().format(TIME_FMT) + "–" + slot.getEndTime().format(TIME_FMT)
                : "";
        String roomInfo = (slot.getRoom() != null && !slot.getRoom().isBlank())
                ? ", каб. " + slot.getRoom()
                : "";
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        User teacher = en.getTeacher();
        if (teacher != null && teacher.getId() != null) {
            publish(new ScheduleNotificationEvent(
                    "slot-" + slot.getId() + "-" + teacher.getId() + "-" + suffix,
                    teacher.getId(),
                    "SCHEDULE_CHANGE",
                    changeType + " у вашому розкладі",
                    String.format("%s — %s: %s (%s%s).",
                            targetName, subjectName, dayUa, timeRange, roomInfo),
                    "/teacher/schedule"
            ));
        }

        User curator = resolveCurator(en);
        if (curator != null && curator.getId() != null
                && (teacher == null || !Objects.equals(curator.getId(), teacher.getId()))) {
            publish(new ScheduleNotificationEvent(
                    "slot-class-" + slot.getId() + "-" + curator.getId() + "-" + suffix,
                    curator.getId(),
                    "SCHEDULE_CHANGE",
                    changeType + " у розкладі класу " + targetName,
                    String.format("Предмет «%s»: %s (%s%s).",
                            subjectName, dayUa, timeRange, roomInfo),
                    "/teacher/curator/schedule?groupId=" + resolveMainGroupId(en)
            ));
        }
    }

    private void publish(ScheduleNotificationEvent event) {
        try {
            String json = objectMapper.writeValueAsString(event);
            rabbitTemplate.convertAndSend(QUEUE_NAME, json);
        } catch (JsonProcessingException e) {
            System.err.println("[RabbitMQ] Помилка серіалізації сповіщення розкладу: " + e.getMessage());
        }
    }

    private User resolveCurator(Enrollment en) {
        StudyGroup group = en.getStudyGroup();
        if (group == null) return null;
        if (group.getCurator() != null) return group.getCurator();
        if (group.getParentGroup() != null) return group.getParentGroup().getCurator();
        return null;
    }

    private Integer resolveMainGroupId(Enrollment en) {
        StudyGroup group = en.getStudyGroup();
        if (group == null) return null;
        return (group.getParentGroup() != null) ? group.getParentGroup().getId() : group.getId();
    }

    private String formatPeriod(TeacherSubstitution sub) {
        if (sub.getStartDate() == null) return "На найближчі дні";
        if (sub.getEndDate() == null || sub.getStartDate().equals(sub.getEndDate())) {
            return "На " + sub.getStartDate().format(DATE_FMT);
        }
        return "З " + sub.getStartDate().format(DATE_FMT) + " по " + sub.getEndDate().format(DATE_FMT);
    }

    private String formatDayUa(DayOfWeek day) {
        if (day == null) return "";
        return switch (day) {
            case MONDAY -> "Понеділок";
            case TUESDAY -> "Вівторок";
            case WEDNESDAY -> "Середа";
            case THURSDAY -> "Четвер";
            case FRIDAY -> "П'ятниця";
            case SATURDAY -> "Субота";
            case SUNDAY -> "Неділя";
        };
    }
}