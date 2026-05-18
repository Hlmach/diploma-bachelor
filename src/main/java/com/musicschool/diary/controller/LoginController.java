package com.musicschool.diary.controller;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.entity.User;
import com.musicschool.diary.service.AuthService;

import jakarta.servlet.http.HttpSession;

@Controller
public class LoginController {
    private final AuthService authService;
    public LoginController(AuthService authService) { this.authService = authService; }

    @GetMapping("/") public String home() { return "index"; }
    @GetMapping("/login") public String loginPage() { return "login"; }

    @PostMapping("/login")
    public String login(@RequestParam String username, @RequestParam String password, HttpSession session) {
        User user = authService.authenticate(username, password);
        if (user != null) {
            session.setAttribute("user", user);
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