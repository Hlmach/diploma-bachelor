package com.musicschool.diary.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolType;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.SchoolRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.SchoolSettingsService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/super-admin")
public class SuperAdminController {

    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final StudyGroupRepository groupRepository;
    private final SchoolSettingsService settingsService;

    public SuperAdminController(SchoolRepository schoolRepository,
                                UserRepository userRepository,
                                StudyGroupRepository groupRepository,
                                SchoolSettingsService settingsService) {
        this.schoolRepository = schoolRepository;
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.settingsService = settingsService;
    }

    private boolean isAuthorized(HttpSession session) {
        if (!settingsService.isMultiTenantMode()) return false;
        Object obj = session.getAttribute("user");
        return (obj instanceof User u) && "SUPER_ADMIN".equals(u.getRole());
    }

    @GetMapping("/schools")
    public String listSchools(HttpSession session, Model model) {
        if (!isAuthorized(session)) return "redirect:/login";

        User superAdmin = (User) session.getAttribute("user");
        List<School> schools = schoolRepository.findAllByOrderByNameAsc();

        Map<Integer, Long> studentCounts = new HashMap<>();
        Map<Integer, Long> teacherCounts = new HashMap<>();
        Map<Integer, Long> groupCounts = new HashMap<>();

        for (School s : schools) {
            studentCounts.put(s.getId(), userRepository.countBySchoolIdAndRole(s.getId(), "STUDENT"));
            teacherCounts.put(s.getId(), userRepository.countBySchoolIdAndRole(s.getId(), "TEACHER"));
            groupCounts.put(s.getId(), groupRepository.countBySchoolId(s.getId()));
        }

        model.addAttribute("superAdminName", superAdmin.getFullName());
        model.addAttribute("schools", schools);
        model.addAttribute("schoolTypes", SchoolType.values());
        model.addAttribute("studentCounts", studentCounts);
        model.addAttribute("teacherCounts", teacherCounts);
        model.addAttribute("groupCounts", groupCounts);

        return "super-admin-schools";
    }

    @PostMapping("/schools/create")
    @Transactional
    public String createSchool(@RequestParam String name,
                               @RequestParam(required = false) String shortName,
                               @RequestParam(required = false) String city,
                               @RequestParam(defaultValue = "GENERAL") String schoolType,
                               @RequestParam(defaultValue = "12") Integer maxGrade,
                               @RequestParam String adminFullName,
                               @RequestParam String adminUsername,
                               @RequestParam String adminPassword,
                               HttpSession session) {
        if (!isAuthorized(session)) return "redirect:/login";

        if (userRepository.findByUsername(adminUsername.trim()).isPresent()) {
            return "redirect:/super-admin/schools?error=username_exists";
        }

        School school = new School();
        school.setName(name.trim());
        school.setShortName(shortName != null && !shortName.isBlank() ? shortName.trim() : null);
        school.setCity(city != null && !city.isBlank() ? city.trim() : null);
        school.setMaxGrade(maxGrade != null && maxGrade >= 1 ? maxGrade : 12);
        school.setIsActive(true);
        School savedSchool = schoolRepository.save(school);

        SchoolType typeEnum = SchoolType.valueOf(schoolType);
        settingsService.applyPreset(savedSchool, typeEnum, true);

        User schoolAdmin = new User();
        schoolAdmin.setSchool(savedSchool);
        schoolAdmin.setFullName(adminFullName.trim());
        schoolAdmin.setUsername(adminUsername.trim());
        schoolAdmin.setPassword(BCrypt.hashpw(adminPassword, BCrypt.gensalt()));
        schoolAdmin.setRole("ADMIN");
        schoolAdmin.setIsActive(true);
        userRepository.save(schoolAdmin);

        return "redirect:/super-admin/schools?created=true";
    }

    @PostMapping("/schools/toggle")
    @Transactional
    public String toggleSchoolStatus(@RequestParam Integer id, HttpSession session) {
        if (!isAuthorized(session)) return "redirect:/login";

        schoolRepository.findById(id).ifPresent(school -> {
            school.setIsActive(!Boolean.TRUE.equals(school.getIsActive()));
            schoolRepository.save(school);
        });
        return "redirect:/super-admin/schools";
    }
}