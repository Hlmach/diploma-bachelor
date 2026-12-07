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

    Optional<User> findByIdAndSchoolId(Integer id, Integer schoolId);

    List<User> findByRole(String role);

    List<User> findByRole(String role, Sort sort);

    List<User> findBySchoolId(Integer schoolId);

    List<User> findBySchoolIdAndRole(Integer schoolId, String role);

    List<User> findBySchoolIdAndRole(Integer schoolId, String role, Sort sort);

    long countBySchoolIdAndRole(Integer schoolId, String role);

    @Query("SELECT u FROM User u WHERE " +
           "(:role IS NULL OR :role = '' OR u.role = :role) AND " +
           "(:keyword IS NULL OR :keyword = '' OR " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<User> searchUsers(@Param("role") String role,
                           @Param("keyword") String keyword,
                           Sort sort);

    @Query("SELECT u FROM User u WHERE u.school.id = :schoolId AND " +
           "(:role IS NULL OR :role = '' OR u.role = :role) AND " +
           "(:keyword IS NULL OR :keyword = '' OR " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<User> searchUsersBySchool(@Param("schoolId") Integer schoolId,
                                   @Param("role") String role,
                                   @Param("keyword") String keyword,
                                   Sort sort);
}