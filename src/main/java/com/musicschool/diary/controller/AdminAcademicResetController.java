package com.musicschool.diary.controller;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.SchoolRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.AcademicYearResetService;
import com.musicschool.diary.service.AcademicYearResetService.ResetPreview;
import com.musicschool.diary.service.AcademicYearResetService.ResetRequest;
import com.musicschool.diary.service.AcademicYearResetService.ResetResult;
import com.musicschool.diary.service.SchoolSettingsService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/admin/settings/academic-reset")
public class AdminAcademicResetController {

    private static final String CONFIRM_PHRASE = "ОЧИСТИТИ";

    private final AcademicYearResetService resetService;
    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final SchoolSettingsService settingsService;
    private final RabbitTemplate rabbitTemplate;

    public AdminAcademicResetController(
            AcademicYearResetService resetService,
            SchoolRepository schoolRepository,
            UserRepository userRepository,
            SchoolSettingsService settingsService,
            RabbitTemplate rabbitTemplate) {
        this.resetService = resetService;
        this.schoolRepository = schoolRepository;
        this.userRepository = userRepository;
        this.settingsService = settingsService;
        this.rabbitTemplate = rabbitTemplate;
    }

    @GetMapping("/preview")
    @ResponseBody
    public ResponseEntity<?> preview(
            @RequestParam(defaultValue = AcademicYearResetService.SCOPE_YEAR) String scope,
            @RequestParam(required = false) Integer yearId,
            HttpSession session) {
        if (!isAdminSession(session)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Доступ заборонено");
        }
        School school = resolveSchool(session);
        if (school == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Заклад не визначено");
        }

        try {
            ResetPreview preview = resetService.preview(school.getId(), scope, yearId);
            return ResponseEntity.ok(preview);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ex.getMessage());
        }
    }

    @PostMapping("/execute")
    public String execute(
            @RequestParam(defaultValue = AcademicYearResetService.SCOPE_YEAR) String scope,
            @RequestParam(required = false) Integer yearId,
            @RequestParam(defaultValue = "false") boolean clearJournalsAndGrades,
            @RequestParam(defaultValue = "false") boolean clearCurriculum,
            @RequestParam(defaultValue = "false") boolean clearUnlinkedCurriculum,
            @RequestParam(defaultValue = "false") boolean clearReportCards,
            @RequestParam(defaultValue = "false") boolean clearSubstitutions,
            @RequestParam(defaultValue = "false") boolean clearScheduleSlots,
            @RequestParam String confirmPhrase,
            @RequestParam String adminPassword,
            HttpSession session) {
        if (!isAdminSession(session)) {
            return "redirect:/login";
        }
        School school = resolveSchool(session);
        User sessionUser = (User) session.getAttribute("user");
        if (school == null || sessionUser == null) {
            return "redirect:/login";
        }

        if (confirmPhrase == null || !CONFIRM_PHRASE.equals(confirmPhrase.trim().toUpperCase())) {
            return "redirect:/admin/dashboard?activeTab=settings&error=reset_confirmation_mismatch";
        }

        User freshAdmin = userRepository.findById(sessionUser.getId()).orElse(null);
        if (freshAdmin == null || !"ADMIN".equals(freshAdmin.getRole()) || !verifyPassword(adminPassword, freshAdmin.getPassword())) {
            return "redirect:/admin/dashboard?activeTab=settings&error=reset_invalid_password";
        }

        ResetRequest req = new ResetRequest(
                scope,
                yearId,
                clearJournalsAndGrades,
                clearCurriculum,
                clearUnlinkedCurriculum,
                clearReportCards,
                clearSubstitutions,
                clearScheduleSlots
        );

        if (!req.hasAnySelection()) {
            return "redirect:/admin/dashboard?activeTab=settings&error=reset_nothing_selected";
        }

        try {
            ResetResult result = resetService.execute(school.getId(), req);
            String auditMessage = String.format(
                    "Очистка перед новим роком [%s, виконав: %s]: занять=%d, оцінок/відміток=%d, тем КТП=%d, табелів=%d, замін=%d, слотів розкладу=%d.",
                    result.yearName(),
                    freshAdmin.getFullName(),
                    result.deletedSessions(),
                    result.deletedRecords(),
                    result.deletedKtp(),
                    result.deletedReportCards(),
                    result.deletedSubstitutions(),
                    result.deletedScheduleSlots()
            );
            sendAudit(school, auditMessage);

            return "redirect:/admin/dashboard?activeTab=settings&saved=academic_reset"
                    + "&sessions=" + result.deletedSessions()
                    + "&records=" + result.deletedRecords()
                    + "&ktp=" + result.deletedKtp()
                    + "&reportCards=" + result.deletedReportCards()
                    + "&subs=" + result.deletedSubstitutions()
                    + "&slots=" + result.deletedScheduleSlots();
        } catch (IllegalArgumentException ex) {
            return "redirect:/admin/dashboard?activeTab=settings&error=reset_year_not_found";
        } catch (RuntimeException ex) {
            return "redirect:/admin/dashboard?activeTab=settings&error=reset_failed";
        }
    }

    private boolean verifyPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || rawPassword.isEmpty() || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        if (storedHash.startsWith("$2")) {
            try {
                return BCrypt.checkpw(rawPassword, storedHash);
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        return storedHash.equals(rawPassword);
    }

    private School resolveSchool(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object obj = session.getAttribute("user");
        if (obj instanceof User u) {
            if (u.getSchool() != null && u.getSchool().getId() != null) {
                return schoolRepository.findById(u.getSchool().getId()).orElse(null);
            }
            if (!settingsService.isMultiTenantMode()) {
                return settingsService.getPrimarySchool();
            }
        }
        return null;
    }

    private boolean isAdminSession(HttpSession session) {
        if (session == null) {
            return false;
        }
        Object obj = session.getAttribute("user");
        return (obj instanceof User u) && "ADMIN".equals(u.getRole());
    }

    private void sendAudit(School school, String message) {
        String safe = message.length() > 490 ? message.substring(0, 490) : message;
        if (school != null && school.getId() != null) {
            rabbitTemplate.convertAndSend("admin-audit-queue", "SCHOOL:" + school.getId() + ":" + safe);
        } else {
            rabbitTemplate.convertAndSend("admin-audit-queue", safe);
        }
    }
}