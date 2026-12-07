package com.musicschool.diary.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.SchoolRepository;
import com.musicschool.diary.service.AuthService;
import com.musicschool.diary.service.SchoolSettingsService;

import jakarta.servlet.http.HttpSession;

@Controller
public class LoginController {

    private final AuthService authService;
    private final SchoolRepository schoolRepository;
    private final SchoolSettingsService settingsService;

    public LoginController(AuthService authService,
                           SchoolRepository schoolRepository,
                           SchoolSettingsService settingsService) {
        this.authService = authService;
        this.schoolRepository = schoolRepository;
        this.settingsService = settingsService;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String username, @RequestParam String password, HttpSession session) {
        User user = authService.authenticate(username, password);
        if (user != null) {
            if (user.getSchool() != null && user.getSchool().getId() != null) {
                School school = schoolRepository.findById(user.getSchool().getId()).orElse(null);
                if (school != null && Boolean.FALSE.equals(school.getIsActive())) {
                    return "redirect:/login?school_disabled";
                }
            }

            session.setAttribute("user", user);
            if ("SUPER_ADMIN".equals(user.getRole())) {
                return settingsService.isMultiTenantMode()
                        ? "redirect:/super-admin/schools"
                        : "redirect:/admin/dashboard";
            }
            if ("ADMIN".equals(user.getRole())) return "redirect:/admin/dashboard";
            if ("TEACHER".equals(user.getRole())) return "redirect:/teacher/dashboard";
            if ("PARENT".equals(user.getRole())) return "redirect:/parent/dashboard";

            return "redirect:/student/dashboard";
        }
        return "redirect:/login?error";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }
}