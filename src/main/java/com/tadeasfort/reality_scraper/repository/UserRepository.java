package com.tadeasfort.reality_scraper.repository;

import com.tadeasfort.reality_scraper.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("SELECT u FROM User u WHERE u.email = ?1 AND u.enabled = true")
    Optional<User> findByEmailAndEnabled(String email);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.preferredFlatTypes LEFT JOIN FETCH u.preferredDistricts WHERE u.id = ?1")
    Optional<User> findByIdWithPreferences(Long id);

    @Query("SELECT COUNT(u) FROM User u WHERE u.emailVerified = true")
    long countVerifiedUsers();
}