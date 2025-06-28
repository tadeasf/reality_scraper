package com.tadeasfort.reality_scraper.repository;

import com.tadeasfort.reality_scraper.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

        Optional<User> findByEmail(String email);

        boolean existsByEmail(String email);

        @Query("SELECT u FROM User u WHERE u.email = ?1 AND u.enabled = true")
        Optional<User> findByEmailAndEnabled(String email);

        @Query("SELECT u FROM User u " +
                        "LEFT JOIN FETCH u.preferredFlatTypes " +
                        "LEFT JOIN FETCH u.preferredDistricts " +
                        "LEFT JOIN FETCH u.preferredBuildingTypes " +
                        "LEFT JOIN FETCH u.preferredBuildingConditions " +
                        "LEFT JOIN FETCH u.preferredEnergyClasses " +
                        "WHERE u.id = ?1")
        Optional<User> findByIdWithPreferences(Long id);

        @Query("SELECT u FROM User u " +
                        "LEFT JOIN FETCH u.preferredFlatTypes " +
                        "LEFT JOIN FETCH u.preferredDistricts " +
                        "LEFT JOIN FETCH u.preferredBuildingTypes " +
                        "LEFT JOIN FETCH u.preferredBuildingConditions " +
                        "LEFT JOIN FETCH u.preferredEnergyClasses " +
                        "LEFT JOIN FETCH u.additionalEmails " +
                        "WHERE u.id = ?1")
        Optional<User> findByIdWithPreferencesAndEmails(Long id);

        @Query("SELECT COUNT(u) FROM User u WHERE u.emailVerified = true")
        long countVerifiedUsers();

        @Query("SELECT DISTINCT u FROM User u " +
                        "LEFT JOIN FETCH u.preferredFlatTypes " +
                        "LEFT JOIN FETCH u.preferredDistricts " +
                        "LEFT JOIN FETCH u.preferredBuildingTypes " +
                        "LEFT JOIN FETCH u.preferredBuildingConditions " +
                        "LEFT JOIN FETCH u.preferredEnergyClasses " +
                        "WHERE u.enabled = true AND u.emailVerified = true")
        List<User> findAllWithPreferences();

        @Query("SELECT DISTINCT u FROM User u " +
                        "LEFT JOIN FETCH u.preferredFlatTypes " +
                        "LEFT JOIN FETCH u.preferredDistricts " +
                        "LEFT JOIN FETCH u.preferredBuildingTypes " +
                        "LEFT JOIN FETCH u.preferredBuildingConditions " +
                        "LEFT JOIN FETCH u.preferredEnergyClasses " +
                        "LEFT JOIN FETCH u.additionalEmails " +
                        "WHERE u.enabled = true AND u.emailVerified = true")
        List<User> findAllWithPreferencesAndEmails();

        @Modifying
        @Query("DELETE FROM User u WHERE u.email LIKE 'test_%@example.com'")
        int deleteTestUsers();

        @Query("SELECT u FROM User u WHERE u.email LIKE 'test_%@example.com'")
        List<User> findTestUsers();

        @Modifying
        @Query("DELETE FROM ApartmentNotification an WHERE an.user.email LIKE 'test_%@example.com'")
        void deleteTestUserNotifications();
}