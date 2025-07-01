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
         * Find apartments by district (supports multiple districts per apartment) with
         * eager loading
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts d WHERE " +
                        "d = :district AND a.isActive = true ORDER BY a.createdAt DESC")
        Page<Apartment> findByDistrictAndIsActiveTrueOrderByCreatedAtDesc(
                        @Param("district") User.PragueDistrict district,
                        Pageable pageable);

        /**
         * Find apartments by flat type with eager loading of districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.flatType = :flatType AND a.isActive = true ORDER BY a.createdAt DESC")
        Page<Apartment> findByFlatTypeAndIsActiveTrueOrderByCreatedAtDesc(
                        @Param("flatType") User.FlatType flatType,
                        Pageable pageable);

        /**
         * Find apartments by price range with eager loading of districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.pricePerMonth BETWEEN :minPrice AND :maxPrice AND a.isActive = true ORDER BY a.pricePerMonth ASC")
        Page<Apartment> findByPricePerMonthBetweenAndIsActiveTrueOrderByPricePerMonthAsc(
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Find apartments by source with eager loading of districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.source = :source AND a.isActive = true ORDER BY a.createdAt DESC")
        Page<Apartment> findBySourceAndIsActiveTrueOrderByCreatedAtDesc(
                        @Param("source") Apartment.ApartmentSource source,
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
         * Find apartments that have an address containing the specified subdistrict
         * with eager loading of districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.isActive = true AND " +
                        "LOWER(a.address) LIKE LOWER(CONCAT('%', :subdistrict, '%')) " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findBySubdistrictInAddress(
                        @Param("subdistrict") String subdistrict,
                        Pageable pageable);

        /**
         * Find apartments that have an address containing the specified subdistrict
         * with more filters and eager loading of districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.isActive = true AND " +
                        "LOWER(a.address) LIKE LOWER(CONCAT('%', :subdistrict, '%')) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "(:sources IS NULL OR a.source IN :sources) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findBySubdistrictInAddressAndFilters(
                        @Param("subdistrict") String subdistrict,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("sources") Set<Apartment.ApartmentSource> sources,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        Pageable pageable);

        /**
         * Find apartments that have a specific subdistrict with eager loading of
         * districts
         */
        @Query("SELECT DISTINCT a FROM Apartment a LEFT JOIN FETCH a.districts WHERE " +
                        "a.isActive = true AND a.subdistrict = :subdistrict " +
                        "ORDER BY a.createdAt DESC")
        Page<Apartment> findBySubdistrictAndIsActiveTrueOrderByCreatedAtDesc(
                        @Param("subdistrict") String subdistrict,
                        Pageable pageable);

        /**
         * Check if any apartments exist with the given subdistrict
         */
        boolean existsBySubdistrict(String subdistrict);

        /**
         * Count apartments by subdistrict
         */
        @Query("SELECT a.subdistrict, COUNT(a) FROM Apartment a WHERE a.isActive = true AND a.subdistrict IS NOT NULL GROUP BY a.subdistrict")
        List<Object[]> countActiveApartmentsBySubdistrict();

        /**
         * Count apartments matching user preferences
         */
        @Query("SELECT COUNT(DISTINCT a) FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice")
        Long countByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice);

        /**
         * Count apartments matching user preferences with advanced filtering
         */
        @Query(value = "SELECT COUNT(DISTINCT a.id) FROM apartments a LEFT JOIN apartment_districts ad ON a.id = ad.apartment_id WHERE "
                        +
                        "a.is_active = true AND " +
                        "(COALESCE(CAST(:districts AS TEXT), '') = '' OR ad.district IN (SELECT UNNEST(CAST(:districts AS TEXT[])))) AND "
                        +
                        "(COALESCE(CAST(:flatTypes AS TEXT), '') = '' OR a.flat_type IN (SELECT UNNEST(CAST(:flatTypes AS TEXT[])))) AND "
                        +
                        "a.price_per_month >= :minPrice AND " +
                        "a.price_per_month <= :maxPrice AND " +
                        "(:hasElevator IS NULL OR a.elevator = :hasElevator) AND " +
                        "(:hasParking IS NULL OR a.parking = :hasParking) AND " +
                        "(:hasCellar IS NULL OR a.cellar = :hasCellar) AND " +
                        "(:hasBalcony IS NULL OR a.balcony = :hasBalcony) AND " +
                        "(:hasTerrace IS NULL OR a.terrace = :hasTerrace) AND " +
                        "(:hasGarden IS NULL OR a.garden = :hasGarden) AND " +
                        "(:isFurnished IS NULL OR a.furnished = :isFurnished) AND " +
                        "(COALESCE(CAST(:energyClasses AS TEXT), '') = '' OR :energyClassesEmpty = true OR a.energy_class IN (SELECT UNNEST(CAST(:energyClasses AS TEXT[])))) AND "
                        +
                        "(:minFloor IS NULL OR a.floor_number IS NULL OR a.floor_number >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floor_number IS NULL OR a.floor_number <= :maxFloor) AND " +
                        "(:minYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built <= :maxYearBuilt) AND " +
                        "(:maxUtilityFees IS NULL OR a.utility_fees IS NULL OR CAST(a.utility_fees AS numeric) <= CAST(:maxUtilityFees AS numeric)) AND "
                        +
                        "(:maxSecurityDeposit IS NULL OR a.security_deposit IS NULL OR CAST(a.security_deposit AS numeric) <= CAST(:maxSecurityDeposit AS numeric))", nativeQuery = true)
        Long countByUserPreferencesWithAdvancedFilters(
                        @Param("districts") String districts,
                        @Param("flatTypes") String flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("hasElevator") Boolean hasElevator,
                        @Param("hasParking") Boolean hasParking,
                        @Param("hasCellar") Boolean hasCellar,
                        @Param("hasBalcony") Boolean hasBalcony,
                        @Param("hasTerrace") Boolean hasTerrace,
                        @Param("hasGarden") Boolean hasGarden,
                        @Param("isFurnished") Boolean isFurnished,
                        @Param("energyClasses") String energyClasses,
                        @Param("energyClassesEmpty") Boolean energyClassesEmpty,
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);

        /**
         * Count new apartments matching user preferences since date
         */
        @Query("SELECT COUNT(DISTINCT a) FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "a.createdAt > :since AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice")
        Long countNewApartmentsByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("since") LocalDateTime since);

        /**
         * Count new apartments matching user preferences with advanced filtering
         */
        @Query(value = "SELECT COUNT(DISTINCT a.id) FROM apartments a LEFT JOIN apartment_districts ad ON a.id = ad.apartment_id WHERE "
                        +
                        "a.is_active = true AND " +
                        "a.created_at > :since AND " +
                        "(COALESCE(CAST(:districts AS TEXT), '') = '' OR ad.district IN (SELECT UNNEST(CAST(:districts AS TEXT[])))) AND "
                        +
                        "(COALESCE(CAST(:flatTypes AS TEXT), '') = '' OR a.flat_type IN (SELECT UNNEST(CAST(:flatTypes AS TEXT[])))) AND "
                        +
                        "a.price_per_month >= :minPrice AND " +
                        "a.price_per_month <= :maxPrice AND " +
                        "(:hasElevator IS NULL OR a.elevator = :hasElevator) AND " +
                        "(:hasParking IS NULL OR a.parking = :hasParking) AND " +
                        "(:hasCellar IS NULL OR a.cellar = :hasCellar) AND " +
                        "(:hasBalcony IS NULL OR a.balcony = :hasBalcony) AND " +
                        "(:hasTerrace IS NULL OR a.terrace = :hasTerrace) AND " +
                        "(:hasGarden IS NULL OR a.garden = :hasGarden) AND " +
                        "(:isFurnished IS NULL OR a.furnished = :isFurnished) AND " +
                        "(COALESCE(CAST(:energyClasses AS TEXT), '') = '' OR :energyClassesEmpty = true OR a.energy_class IN (SELECT UNNEST(CAST(:energyClasses AS TEXT[])))) AND "
                        +
                        "(:minFloor IS NULL OR a.floor_number IS NULL OR a.floor_number >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floor_number IS NULL OR a.floor_number <= :maxFloor) AND " +
                        "(:minYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built <= :maxYearBuilt) AND " +
                        "(:maxUtilityFees IS NULL OR a.utility_fees IS NULL OR CAST(a.utility_fees AS numeric) <= CAST(:maxUtilityFees AS numeric)) AND "
                        +
                        "(:maxSecurityDeposit IS NULL OR a.security_deposit IS NULL OR CAST(a.security_deposit AS numeric) <= CAST(:maxSecurityDeposit AS numeric))", nativeQuery = true)
        Long countNewApartmentsByUserPreferencesWithAdvancedFilters(
                        @Param("districts") String districts,
                        @Param("flatTypes") String flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("since") LocalDateTime since,
                        @Param("hasElevator") Boolean hasElevator,
                        @Param("hasParking") Boolean hasParking,
                        @Param("hasCellar") Boolean hasCellar,
                        @Param("hasBalcony") Boolean hasBalcony,
                        @Param("hasTerrace") Boolean hasTerrace,
                        @Param("hasGarden") Boolean hasGarden,
                        @Param("isFurnished") Boolean isFurnished,
                        @Param("energyClasses") String energyClasses,
                        @Param("energyClassesEmpty") Boolean energyClassesEmpty,
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);

        /**
         * Get average price for apartments matching user preferences
         */
        @Query("SELECT AVG(a.pricePerMonth) FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice")
        Double getAveragePriceByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice);

        /**
         * Get average price for apartments matching user preferences with advanced
         * filtering
         */
        @Query(value = "SELECT AVG(a.price_per_month) FROM apartments a LEFT JOIN apartment_districts ad ON a.id = ad.apartment_id WHERE "
                        +
                        "a.is_active = true AND " +
                        "(COALESCE(CAST(:districts AS TEXT), '') = '' OR ad.district IN (SELECT UNNEST(CAST(:districts AS TEXT[])))) AND "
                        +
                        "(COALESCE(CAST(:flatTypes AS TEXT), '') = '' OR a.flat_type IN (SELECT UNNEST(CAST(:flatTypes AS TEXT[])))) AND "
                        +
                        "a.price_per_month >= :minPrice AND " +
                        "a.price_per_month <= :maxPrice AND " +
                        "(:hasElevator IS NULL OR a.elevator = :hasElevator) AND " +
                        "(:hasParking IS NULL OR a.parking = :hasParking) AND " +
                        "(:hasCellar IS NULL OR a.cellar = :hasCellar) AND " +
                        "(:hasBalcony IS NULL OR a.balcony = :hasBalcony) AND " +
                        "(:hasTerrace IS NULL OR a.terrace = :hasTerrace) AND " +
                        "(:hasGarden IS NULL OR a.garden = :hasGarden) AND " +
                        "(:isFurnished IS NULL OR a.furnished = :isFurnished) AND " +
                        "(COALESCE(CAST(:energyClasses AS TEXT), '') = '' OR :energyClassesEmpty = true OR a.energy_class IN (SELECT UNNEST(CAST(:energyClasses AS TEXT[])))) AND "
                        +
                        "(:minFloor IS NULL OR a.floor_number IS NULL OR a.floor_number >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floor_number IS NULL OR a.floor_number <= :maxFloor) AND " +
                        "(:minYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built <= :maxYearBuilt) AND " +
                        "(:maxUtilityFees IS NULL OR a.utility_fees IS NULL OR CAST(a.utility_fees AS numeric) <= CAST(:maxUtilityFees AS numeric)) AND "
                        +
                        "(:maxSecurityDeposit IS NULL OR a.security_deposit IS NULL OR CAST(a.security_deposit AS numeric) <= CAST(:maxSecurityDeposit AS numeric))", nativeQuery = true)
        Double getAveragePriceByUserPreferencesWithAdvancedFilters(
                        @Param("districts") String districts,
                        @Param("flatTypes") String flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("hasElevator") Boolean hasElevator,
                        @Param("hasParking") Boolean hasParking,
                        @Param("hasCellar") Boolean hasCellar,
                        @Param("hasBalcony") Boolean hasBalcony,
                        @Param("hasTerrace") Boolean hasTerrace,
                        @Param("hasGarden") Boolean hasGarden,
                        @Param("isFurnished") Boolean isFurnished,
                        @Param("energyClasses") String energyClasses,
                        @Param("energyClassesEmpty") Boolean energyClassesEmpty,
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);

        /**
         * Get minimum price for apartments matching user preferences
         */
        @Query("SELECT MIN(a.pricePerMonth) FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice")
        Double getMinPriceByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice);

        /**
         * Get minimum price for apartments matching user preferences with advanced
         * filtering
         */
        @Query(value = "SELECT MIN(a.price_per_month) FROM apartments a LEFT JOIN apartment_districts ad ON a.id = ad.apartment_id WHERE "
                        +
                        "a.is_active = true AND " +
                        "(COALESCE(CAST(:districts AS TEXT), '') = '' OR ad.district IN (SELECT UNNEST(CAST(:districts AS TEXT[])))) AND "
                        +
                        "(COALESCE(CAST(:flatTypes AS TEXT), '') = '' OR a.flat_type IN (SELECT UNNEST(CAST(:flatTypes AS TEXT[])))) AND "
                        +
                        "a.price_per_month >= :minPrice AND " +
                        "a.price_per_month <= :maxPrice AND " +
                        "(:hasElevator IS NULL OR a.elevator = :hasElevator) AND " +
                        "(:hasParking IS NULL OR a.parking = :hasParking) AND " +
                        "(:hasCellar IS NULL OR a.cellar = :hasCellar) AND " +
                        "(:hasBalcony IS NULL OR a.balcony = :hasBalcony) AND " +
                        "(:hasTerrace IS NULL OR a.terrace = :hasTerrace) AND " +
                        "(:hasGarden IS NULL OR a.garden = :hasGarden) AND " +
                        "(:isFurnished IS NULL OR a.furnished = :isFurnished) AND " +
                        "(COALESCE(CAST(:energyClasses AS TEXT), '') = '' OR :energyClassesEmpty = true OR a.energy_class IN (SELECT UNNEST(CAST(:energyClasses AS TEXT[])))) AND "
                        +
                        "(:minFloor IS NULL OR a.floor_number IS NULL OR a.floor_number >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floor_number IS NULL OR a.floor_number <= :maxFloor) AND " +
                        "(:minYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built <= :maxYearBuilt) AND " +
                        "(:maxUtilityFees IS NULL OR a.utility_fees IS NULL OR CAST(a.utility_fees AS numeric) <= CAST(:maxUtilityFees AS numeric)) AND "
                        +
                        "(:maxSecurityDeposit IS NULL OR a.security_deposit IS NULL OR CAST(a.security_deposit AS numeric) <= CAST(:maxSecurityDeposit AS numeric))", nativeQuery = true)
        Double getMinPriceByUserPreferencesWithAdvancedFilters(
                        @Param("districts") String districts,
                        @Param("flatTypes") String flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("hasElevator") Boolean hasElevator,
                        @Param("hasParking") Boolean hasParking,
                        @Param("hasCellar") Boolean hasCellar,
                        @Param("hasBalcony") Boolean hasBalcony,
                        @Param("hasTerrace") Boolean hasTerrace,
                        @Param("hasGarden") Boolean hasGarden,
                        @Param("isFurnished") Boolean isFurnished,
                        @Param("energyClasses") String energyClasses,
                        @Param("energyClassesEmpty") Boolean energyClassesEmpty,
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);

        /**
         * Get maximum price for apartments matching user preferences
         */
        @Query("SELECT MAX(a.pricePerMonth) FROM Apartment a LEFT JOIN a.districts d WHERE " +
                        "a.isActive = true AND " +
                        "(:districts IS NULL OR d IN :districts) AND " +
                        "(:flatTypes IS NULL OR a.flatType IN :flatTypes) AND " +
                        "a.pricePerMonth >= :minPrice AND " +
                        "a.pricePerMonth <= :maxPrice")
        Double getMaxPriceByUserPreferences(
                        @Param("districts") Set<User.PragueDistrict> districts,
                        @Param("flatTypes") Set<User.FlatType> flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice);

        /**
         * Get maximum price for apartments matching user preferences with advanced
         * filtering
         */
        @Query(value = "SELECT MAX(a.price_per_month) FROM apartments a LEFT JOIN apartment_districts ad ON a.id = ad.apartment_id WHERE "
                        +
                        "a.is_active = true AND " +
                        "(COALESCE(CAST(:districts AS TEXT), '') = '' OR ad.district IN (SELECT UNNEST(CAST(:districts AS TEXT[])))) AND "
                        +
                        "(COALESCE(CAST(:flatTypes AS TEXT), '') = '' OR a.flat_type IN (SELECT UNNEST(CAST(:flatTypes AS TEXT[])))) AND "
                        +
                        "a.price_per_month >= :minPrice AND " +
                        "a.price_per_month <= :maxPrice AND " +
                        "(:hasElevator IS NULL OR a.elevator = :hasElevator) AND " +
                        "(:hasParking IS NULL OR a.parking = :hasParking) AND " +
                        "(:hasCellar IS NULL OR a.cellar = :hasCellar) AND " +
                        "(:hasBalcony IS NULL OR a.balcony = :hasBalcony) AND " +
                        "(:hasTerrace IS NULL OR a.terrace = :hasTerrace) AND " +
                        "(:hasGarden IS NULL OR a.garden = :hasGarden) AND " +
                        "(:isFurnished IS NULL OR a.furnished = :isFurnished) AND " +
                        "(COALESCE(CAST(:energyClasses AS TEXT), '') = '' OR :energyClassesEmpty = true OR a.energy_class IN (SELECT UNNEST(CAST(:energyClasses AS TEXT[])))) AND "
                        +
                        "(:minFloor IS NULL OR a.floor_number IS NULL OR a.floor_number >= :minFloor) AND " +
                        "(:maxFloor IS NULL OR a.floor_number IS NULL OR a.floor_number <= :maxFloor) AND " +
                        "(:minYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built >= :minYearBuilt) AND " +
                        "(:maxYearBuilt IS NULL OR a.year_built IS NULL OR a.year_built <= :maxYearBuilt) AND " +
                        "(:maxUtilityFees IS NULL OR a.utility_fees IS NULL OR CAST(a.utility_fees AS numeric) <= CAST(:maxUtilityFees AS numeric)) AND "
                        +
                        "(:maxSecurityDeposit IS NULL OR a.security_deposit IS NULL OR CAST(a.security_deposit AS numeric) <= CAST(:maxSecurityDeposit AS numeric))", nativeQuery = true)
        Double getMaxPriceByUserPreferencesWithAdvancedFilters(
                        @Param("districts") String districts,
                        @Param("flatTypes") String flatTypes,
                        @Param("minPrice") BigDecimal minPrice,
                        @Param("maxPrice") BigDecimal maxPrice,
                        @Param("hasElevator") Boolean hasElevator,
                        @Param("hasParking") Boolean hasParking,
                        @Param("hasCellar") Boolean hasCellar,
                        @Param("hasBalcony") Boolean hasBalcony,
                        @Param("hasTerrace") Boolean hasTerrace,
                        @Param("hasGarden") Boolean hasGarden,
                        @Param("isFurnished") Boolean isFurnished,
                        @Param("energyClasses") String energyClasses,
                        @Param("energyClassesEmpty") Boolean energyClassesEmpty,
                        @Param("minFloor") Integer minFloor,
                        @Param("maxFloor") Integer maxFloor,
                        @Param("minYearBuilt") Integer minYearBuilt,
                        @Param("maxYearBuilt") Integer maxYearBuilt,
                        @Param("maxUtilityFees") BigDecimal maxUtilityFees,
                        @Param("maxSecurityDeposit") BigDecimal maxSecurityDeposit);

}