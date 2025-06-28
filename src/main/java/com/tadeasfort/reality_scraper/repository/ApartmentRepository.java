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
         * Count active apartments from a specific source
         */
        long countBySourceAndIsActiveTrue(Apartment.ApartmentSource source);

        /**
         * Find apartments matching user preferences with multiple districts support and
         * eager loading
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "(:sources IS NULL OR a.source IN :sources) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findByUserPreferencesWithDistricts(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("sources") Set<Apartment.ApartmentSource> sources,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Find apartments matching user preferences with multiple districts support,
         * sources, and date range
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "(:sources IS NULL OR a.source IN :sources) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice AND " +
                        "a.createdAt >= :fromDate AND " +
                        "a.createdAt <= :toDate " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findByUserPreferencesWithDistrictsAndDateRange(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("sources") Set<Apartment.ApartmentSource> sources,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("fromDate") LocalDateTime fromDate,
                        @Param("toDate") LocalDateTime toDate,
                        Pageable pageable);

        /**
         * Find apartments matching user preferences with multiple districts support
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "(:sources IS NULL OR a.source IN :sources) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("sources") Set<Apartment.ApartmentSource> sources,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Find new apartments matching user preferences (since last check) with
         * multiple districts support
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "a.createdAt > :since AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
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
         * Find apartments by district (supports multiple districts per apartment)
         */
        @Query("SELECT DISTINCT a FROM Apartment a JOIN a.districts d WHERE " +
                        "d = :district AND a.isActive = true ORDER BY a.createdAt DESC")
        Page<Apartment> findByDistrictAndIsActiveTrueOrderByCreatedAtDesc(
                        @Param("district") User.PragueDistrict district,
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
         * Find apartments by source
         */
        Page<Apartment> findBySourceAndIsActiveTrueOrderByCreatedAtDesc(
                        Apartment.ApartmentSource source,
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
         * Find duplicates by similar properties (updated for multiple districts)
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.id != :apartmentId AND " +
                        "a.isActive = true AND " +
                        "a.address = :address AND " +
                        "a.flatType = :flatType AND " +
                        "ABS(a.pricePerMonth - :price) < 1000 AND " +
                        "d IN :districts")
        List<Apartment> findPotentialDuplicates(
                        @Param("apartmentId") Long apartmentId,
                        @Param("address") String address,
                        @Param("flatType") User.FlatType flatType,
                        @Param("price") BigDecimal price,
                        @Param("districts") Set<User.PragueDistrict> districts);

        /**
         * Find apartments created after a specific time
         */
        @Query("SELECT a FROM Apartment a WHERE a.createdAt > :createdAt AND a.isActive = true ORDER BY a.createdAt DESC")
        List<Apartment> findByCreatedAtAfterAndIsActiveTrue(@Param("createdAt") LocalDateTime createdAt);

        /**
         * Find apartments that have any of the specified districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a JOIN a.districts d WHERE " +
                        "d IN :districts AND a.isActive = true ORDER BY a.createdAt DESC")
        List<Apartment> findByDistrictsInAndIsActiveTrue(@Param("districts") Set<User.PragueDistrict> districts);

        /**
         * Count apartments by district (handles multiple districts per apartment)
         */
        @Query("SELECT d, COUNT(DISTINCT a) FROM Apartment a JOIN a.districts d WHERE a.isActive = true GROUP BY d")
        List<Object[]> countActiveApartmentsByDistrict();

        @Query("SELECT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE a.createdAt > :createdAt AND a.isActive = true ORDER BY a.createdAt DESC")
        List<Apartment> findByCreatedAtAfterAndIsActiveTrueWithDistricts(@Param("createdAt") LocalDateTime createdAt);

        /**
         * Find apartment by ID with eagerly loaded districts
         */
        @Query("SELECT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE a.id = :id")
        Optional<Apartment> findByIdWithDistricts(@Param("id") Long id);

        /**
         * Find apartments matching advanced user preferences with all filter options
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districtsEmpty = true OR d IN :districts) AND " +
                        "(:flatTypesEmpty = true OR a.flatType IN :flatTypes) AND " +
                        "(:sourcesEmpty = true OR a.source IN :sources) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice AND " +
                        "(:fromDate IS NULL OR a.createdAt >= :fromDate) AND " +
                        "(:toDate IS NULL OR a.createdAt <= :toDate) AND " +
                        // Amenity filters - explicit boolean checks
                        "(:requiresElevator = false OR a.elevator = true) AND " +
                        "(:requiresParking = false OR a.parking = true) AND " +
                        "(:requiresCellar = false OR a.cellar = true) AND " +
                        "(:requiresBalcony = false OR a.balcony = true) AND " +
                        "(:requiresTerrace = false OR a.terrace = true) AND " +
                        "(:requiresGarden = false OR a.garden = true) AND " +
                        "(:requiresFurnished = false OR a.furnished = true) AND " +
                        // Building filters
                        "(:buildingTypesEmpty = true OR a.buildingType IN :buildingTypes) AND " +
                        "(:buildingConditionsEmpty = true OR a.buildingCondition IN :buildingConditions) AND " +
                        "(:minYearBuilt IS NULL OR a.yearBuilt IS NULL OR a.yearBuilt >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.yearBuilt IS NULL OR a.yearBuilt <= :maxYearBuilt) AND " +
                        // Floor filters
                        "(:minFloor IS NULL OR a.floorNumber IS NULL OR a.floorNumber >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floorNumber IS NULL OR a.floorNumber <= :maxFloor) AND " +
                        // Financial filters
                        "(:maxUtilityFees IS NULL OR a.utilityFees IS NULL OR a.utilityFees <= :maxUtilityFees) AND " +
                        "(:maxSecurityDeposit IS NULL OR a.securityDeposit IS NULL OR a.securityDeposit <= :maxSecurityDeposit) "
                        +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findByAdvancedUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("sources") Set<Apartment.ApartmentSource> sources,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("fromDate") LocalDateTime fromDate,
                        @Param("toDate") LocalDateTime toDate,
                        // Collection empty flags
                        @Param("districtsEmpty") boolean districtsEmpty,
                        @Param("flatTypesEmpty") boolean flatTypesEmpty,
                        @Param("sourcesEmpty") boolean sourcesEmpty,
                        @Param("buildingTypesEmpty") boolean buildingTypesEmpty,
                        @Param("buildingConditionsEmpty") boolean buildingConditionsEmpty,
                        // Amenity parameters
                        @Param("requiresElevator") boolean requiresElevator,
                        @Param("requiresParking") boolean requiresParking,
                        @Param("requiresCellar") boolean requiresCellar,
                        @Param("requiresBalcony") boolean requiresBalcony,
                        @Param("requiresTerrace") boolean requiresTerrace,
                        @Param("requiresGarden") boolean requiresGarden,
                        @Param("requiresFurnished") boolean requiresFurnished,
                        // Building parameters
                        @Param("buildingTypes") Set<String> buildingTypes,
                        @Param("buildingConditions") Set<String> buildingConditions,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        // Floor parameters
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        // Financial parameters
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit,
                        Pageable pageable);

        /**
         * Find new apartments matching advanced user preferences (for notifications)
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "a.createdAt > :since AND " +
                        "(:districtsEmpty = true OR d IN :districts) AND " +
                        "(:flatTypesEmpty = true OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice AND " +
                        // Amenity filters - explicit boolean checks
                        "(:requiresElevator = false OR a.elevator = true) AND " +
                        "(:requiresParking = false OR a.parking = true) AND " +
                        "(:requiresCellar = false OR a.cellar = true) AND " +
                        "(:requiresBalcony = false OR a.balcony = true) AND " +
                        "(:requiresTerrace = false OR a.terrace = true) AND " +
                        "(:requiresGarden = false OR a.garden = true) AND " +
                        "(:requiresFurnished = false OR a.furnished = true) AND " +
                        // Building filters
                        "(:buildingTypesEmpty = true OR a.buildingType IN :buildingTypes) AND " +
                        "(:buildingConditionsEmpty = true OR a.buildingCondition IN :buildingConditions) AND " +
                        "(:minYearBuilt IS NULL OR a.yearBuilt IS NULL OR a.yearBuilt >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.yearBuilt IS NULL OR a.yearBuilt <= :maxYearBuilt) AND " +
                        // Floor filters
                        "(:minFloor IS NULL OR a.floorNumber IS NULL OR a.floorNumber >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floorNumber IS NULL OR a.floorNumber <= :maxFloor) AND " +
                        // Financial filters
                        "(:maxUtilityFees IS NULL OR a.utilityFees IS NULL OR a.utilityFees <= :maxUtilityFees) AND " +
                        "(:maxSecurityDeposit IS NULL OR a.securityDeposit IS NULL OR a.securityDeposit <= :maxSecurityDeposit) "
                        +
                        "ORDER BY a.createdAt DESC")
        List<Apartment> findNewApartmentsByAdvancedUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("since") LocalDateTime since,
                        // Collection empty flags
                        @Param("districtsEmpty") boolean districtsEmpty,
                        @Param("flatTypesEmpty") boolean flatTypesEmpty,
                        @Param("buildingTypesEmpty") boolean buildingTypesEmpty,
                        @Param("buildingConditionsEmpty") boolean buildingConditionsEmpty,
                        // Amenity parameters
                        @Param("requiresElevator") boolean requiresElevator,
                        @Param("requiresParking") boolean requiresParking,
                        @Param("requiresCellar") boolean requiresCellar,
                        @Param("requiresBalcony") boolean requiresBalcony,
                        @Param("requiresTerrace") boolean requiresTerrace,
                        @Param("requiresGarden") boolean requiresGarden,
                        @Param("requiresFurnished") boolean requiresFurnished,
                        // Building parameters
                        @Param("buildingTypes") Set<String> buildingTypes,
                        @Param("buildingConditions") Set<String> buildingConditions,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        // Floor parameters
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        // Financial parameters
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);
}