package com.tadeasfort.reality_scraper.repository;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface ApartmentRepository extends JpaRepository<Apartment, Long> {

        /**
         * Find apartment by source and external ID
         */
        Optional<Apartment> findBySourceAndExternalId(Apartment.ApartmentSource source, String externalId);

        /**
         * Check if apartment exists by source and external ID
         */
        boolean existsBySourceAndExternalId(Apartment.ApartmentSource source, String externalId);

        /**
         * Find all active apartments from a specific source
         */
        List<Apartment> findBySourceAndIsActiveTrue(Apartment.ApartmentSource source);

        /**
         * Find apartments matching user preferences
         */
        @Query("SELECT a FROM Apartment a WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR a.district IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Find new apartments matching user preferences (since last check)
         */
        @Query("SELECT a FROM Apartment a WHERE " +
                        "a.isActive = true AND " +
                        "a.createdAt > :since AND " +
                        "(:districts IS NULL OR a.district IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice " +
                        "ORDER BY a.createdAt DESC")
        List<Apartment> findNewApartmentsByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("since") LocalDateTime since);

        /**
         * Find apartments that haven't been seen in a while (likely inactive)
         */
        @Query("SELECT a FROM Apartment a WHERE " +
                        "a.isActive = true AND " +
                        "a.lastSeen < :threshold")
        List<Apartment> findStaleApartments(@Param("threshold") LocalDateTime threshold);

        /**
         * Mark apartments as inactive
         */
        @Modifying
        @Query("UPDATE Apartment a SET a.isActive = false WHERE a.id IN :ids")
        void markAsInactive(@Param("ids") List<Long> ids);

        /**
         * Find apartments by district
         */
        Page<Apartment> findByDistrictAndIsActiveTrueOrderByCreatedAtDesc(
                        User.PragueDistrict district,
                        Pageable pageable);

        /**
         * Find apartments by flat type
         */
        Page<Apartment> findByFlatTypeAndIsActiveTrueOrderByCreatedAtDesc(
                        User.FlatType flatType,
                        Pageable pageable);

        /**
         * Find apartments by price range
         */
        Page<Apartment> findByPricePerMonthBetweenAndIsActiveTrueOrderByPricePerMonthAsc(
                        BigDecimal minPrice,
                        BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Count active apartments by source
         */
        @Query("SELECT a.source, COUNT(a) FROM Apartment a WHERE a.isActive = true GROUP BY a.source")
        List<Object[]> countActiveApartmentsBySource();

        /**
         * Get total apartment count
         */
        @Query("SELECT COUNT(a) FROM Apartment a WHERE a.isActive = true")
        Long getTotalApartmentCount();

        /**
         * Get new apartments count since date
         */
        @Query("SELECT COUNT(a) FROM Apartment a WHERE a.isActive = true AND a.createdAt > :since")
        Long getNewApartmentCount(@Param("since") LocalDateTime since);

        /**
         * Get average price
         */
        @Query("SELECT AVG(a.pricePerMonth) FROM Apartment a WHERE a.isActive = true")
        Double getAveragePrice();

        /**
         * Get minimum price
         */
        @Query("SELECT MIN(a.pricePerMonth) FROM Apartment a WHERE a.isActive = true")
        Double getMinPrice();

        /**
         * Get maximum price
         */
        @Query("SELECT MAX(a.pricePerMonth) FROM Apartment a WHERE a.isActive = true")
        Double getMaxPrice();

        /**
         * Find duplicates by similar properties
         */
        @Query("SELECT a FROM Apartment a WHERE " +
                        "a.id != :apartmentId AND " +
                        "a.isActive = true AND " +
                        "a.address = :address AND " +
                        "a.flatType = :flatType AND " +
                        "ABS(a.pricePerMonth - :price) < 1000")
        List<Apartment> findPotentialDuplicates(
                        @Param("apartmentId") Long apartmentId,
                        @Param("address") String address,
                        @Param("flatType") User.FlatType flatType,
                        @Param("price") BigDecimal price);

        /**
         * Find apartments created after a specific time
         */
        List<Apartment> findByCreatedAtAfterAndIsActiveTrue(LocalDateTime createdAfter);
}