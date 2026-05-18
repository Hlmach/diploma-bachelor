package com.musicschool.diary.service;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Service;

import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.UserRepository;

@Service
public class AuthService {
    
    private final UserRepository userRepository;
    
    public AuthService(UserRepository userRepository) { 
        this.userRepository = userRepository; 
    }

    public User authenticate(String username, String rawPassword) {
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getIsActive()) {
            return null;
        }

        String dbPassword = user.getPassword();

        if (dbPassword != null && dbPassword.startsWith("$2a$")) {
            if (BCrypt.checkpw(rawPassword, dbPassword)) {
                return user;
            }
        } else {
            if (rawPassword.equals(dbPassword)) {
                return user;
            }
        }
        
        return null;
    }
}