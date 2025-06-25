package com.tadeasfort.reality_scraper.repository;

import com.tadeasfort.reality_scraper.model.ApartmentNotification;
import com.tadeasfort.reality_scraper.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Repository
public interface ApartmentNotificationRepository extends JpaRepository<ApartmentNotification, Long> {

    /**
     * Find apartment IDs that have already been sent to a user
     */
    @Query("SELECT an.apartment.id FROM ApartmentNotification an WHERE an.user = :user")
    Set<Long> findSentApartmentIdsByUser(@Param("user") User user);

    /**
     * Check if a specific apartment has been sent to a user
     */
    boolean existsByUserAndApartmentId(User user, Long apartmentId);

    /**
     * Find notifications sent to a user within a time period
     */
    @Query("SELECT an FROM ApartmentNotification an WHERE an.user = :user AND an.sentAt >= :since")
    List<ApartmentNotification> findByUserAndSentAtAfter(@Param("user") User user, @Param("since") LocalDateTime since);

    /**
     * Count notifications sent to a user
     */
    long countByUser(User user);

    /**
     * Delete old notifications to keep the table manageable
     */
    @Modifying
    @Query("DELETE FROM ApartmentNotification an WHERE an.sentAt < :cutoffDate")
    void deleteOldNotifications(@Param("cutoffDate") LocalDateTime cutoffDate);
}