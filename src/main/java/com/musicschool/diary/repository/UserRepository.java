package com.musicschool.diary.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.musicschool.diary.entity.User;

public interface UserRepository extends JpaRepository<User, Integer> {
    
    Optional<User> findByUsername(String username);
    List<User> findByRole(String role);
    List<User> findByRole(String role, Sort sort);
    @Query("SELECT u FROM User u WHERE " +
           "(:role IS NULL OR :role = '' OR u.role = :role) AND " +
           "(:keyword IS NULL OR :keyword = '' OR " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<User> searchUsers(@Param("role") String role, 
                           @Param("keyword") String keyword, 
                           Sort sort);
}