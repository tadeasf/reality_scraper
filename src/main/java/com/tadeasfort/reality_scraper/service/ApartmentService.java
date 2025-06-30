package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import com.tadeasfort.reality_scraper.service.scraping.SrealityScraper;
import com.tadeasfort.reality_scraper.repository.ApartmentNotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.tadeasfort.reality_scraper.service.scraping.BezrealitkyScraper;
import com.tadeasfort.reality_scraper.service.scraping.BytyScraper;
import com.tadeasfort.reality_scraper.service.scraping.ERealityScraper;
import com.tadeasfort.reality_scraper.service.scraping.RealityIdnesScraper;
import com.tadeasfort.reality_scraper.config.ScrapingProperties;
import com.tadeasfort.reality_scraper.util.SubdistrictMapping;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApartmentService {

    private final ApartmentRepository apartmentRepository;
    private final ApartmentNotificationRepository apartmentNotificationRepository;
    private final SrealityScraper srealityScraper;
    private final BezrealitkyScraper bezrealitkyScraper;
    private final ERealityScraper erealityScraper;
    private final RealityIdnesScraper realityIdnesScraper;
    private final BytyScraper bytyScraper;
    private final ScrapingProperties scrapingProperties;
    private final JobResultLogger jobResultLogger;

    /**
     * Scrape apartments based on user preferences from multiple sources
     */
    @Transactional
    public int scrapeApartmentsForUser(User user) {
        Map<String, Integer> results = scrapeApartmentsForUserWithResults(user);
        return results.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * Scrape apartments based on user preferences from multiple sources and return
     * results per source
     */
    @Transactional
    public Map<String, Integer> scrapeApartmentsForUserWithResults(User user) {
        Map<String, Integer> sourceResults = new HashMap<>();

        try {
            // Scrape from Sreality if enabled
            if (scrapingProperties.isSrealityEnabled()) {
                int srealityNew = scrapeFromSreality(user);
                sourceResults.put("Sreality", srealityNew);

                // Add delay between different sources
                if (scrapingProperties.isBezrealitkyEnabled() || scrapingProperties.isErealityEnabled()) {
                    Thread.sleep(scrapingProperties.getRequestDelayMs());
                }
            }

            // Scrape from Bezrealitky if enabled
            if (scrapingProperties.isBezrealitkyEnabled()) {
                int bezrealitkyNew = scrapeFromBezrealitky(user);
                sourceResults.put("Bezrealitky", bezrealitkyNew);

                // Add delay between different sources
                if (scrapingProperties.isErealityEnabled()) {
                    Thread.sleep(scrapingProperties.getRequestDelayMs());
                }
            }

            // Scrape from eReality if enabled
            if (scrapingProperties.isErealityEnabled()) {
                int erealityNew = scrapeFromEReality(user);
                sourceResults.put("eReality", erealityNew);

                // Add delay between different sources
                if (scrapingProperties.isRealityidnesEnabled()) {
                    Thread.sleep(scrapingProperties.getRequestDelayMs());
                }
            }

            // Scrape from RealityIdnes if enabled
            if (scrapingProperties.isRealityidnesEnabled()) {
                int realityIdnesNew = scrapeFromRealityIdnes(user);
                sourceResults.put("RealityIdnes", realityIdnesNew);

                // Add delay between different sources
                if (scrapingProperties.isBytysEnabled()) {
                    Thread.sleep(scrapingProperties.getRequestDelayMs());
                }
            }

            // Scrape from Byty.cz if enabled
            if (scrapingProperties.isBytysEnabled()) {
                int bytysNew = scrapeFromBytysCz(user);
                sourceResults.put("Byty.cz", bytysNew);
            }

            int totalNewApartments = sourceResults.values().stream().mapToInt(Integer::intValue).sum();
            log.info("Total scraping completed for user {}: {} new apartments from all sources",
                    user.getEmail(), totalNewApartments);

        } catch (Exception e) {
            log.error("Failed to scrape apartments for user {}: {}", user.getEmail(), e.getMessage());
            throw new RuntimeException("Scraping failed", e);
        }

        return sourceResults;
    }

    /**
     * Scrape apartments from Sreality
     */
    private int scrapeFromSreality(User user) throws IOException, InterruptedException {
        long startTime = System.currentTimeMillis();

        try {
            // Build search URL based on user preferences
            String searchUrl = srealityScraper.buildSearchUrl(
                    user.getPreferredDistricts(),
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping Sreality for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments
            List<Apartment> scrapedApartments = srealityScraper.scrapeApartments(searchUrl);

            int newApartments = 0;
            int updatedApartments = 0;
            int failedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                try {
                    if (saveOrUpdateApartment(apartment)) {
                        newApartments++;
                    } else {
                        updatedApartments++;
                    }
                } catch (Exception e) {
                    failedApartments++;
                    log.error("Failed to save apartment {} from Sreality: {}",
                            apartment.getExternalId(), e.getMessage());
                    // Continue with next apartment instead of failing entire scraping
                }
            }

            log.info("Sreality scraping completed for user {}: {} new, {} updated, {} failed apartments",
                    user.getEmail(), newApartments, updatedApartments, failedApartments);

            // Log source result
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Sreality", newApartments, updatedApartments,
                    failedApartments, duration, true, null);

            return newApartments;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Sreality", 0, 0, 0, duration, false, e.getMessage());
            throw e;
        }
    }

    /**
     * Scrape apartments from Bezrealitky
     */
    private int scrapeFromBezrealitky(User user) throws IOException, InterruptedException {
        long startTime = System.currentTimeMillis();

        try {
            // Build search URL based on user preferences
            String searchUrl = bezrealitkyScraper.buildSearchUrl(
                    user.getPreferredDistricts(),
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping Bezrealitky for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments
            List<Apartment> scrapedApartments = bezrealitkyScraper.scrapeApartments(searchUrl);

            int newApartments = 0;
            int updatedApartments = 0;
            int failedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                try {
                    if (saveOrUpdateApartment(apartment)) {
                        newApartments++;
                    } else {
                        updatedApartments++;
                    }
                } catch (Exception e) {
                    failedApartments++;
                    log.error("Failed to save apartment {} from Bezrealitky: {}",
                            apartment.getExternalId(), e.getMessage());
                    // Continue with next apartment instead of failing entire scraping
                }
            }

            log.info("Bezrealitky scraping completed for user {}: {} new, {} updated, {} failed apartments",
                    user.getEmail(), newApartments, updatedApartments, failedApartments);

            // Log source result
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Bezrealitky", newApartments, updatedApartments,
                    failedApartments, duration, true, null);

            return newApartments;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Bezrealitky", 0, 0, 0, duration, false, e.getMessage());
            throw e;
        }
    }

    /**
     * Scrape apartments from eReality
     */
    private int scrapeFromEReality(User user) throws IOException, InterruptedException {
        long startTime = System.currentTimeMillis();

        try {
            // Build search URL based on user preferences
            String searchUrl = erealityScraper.buildSearchUrl(
                    user.getPreferredDistricts(),
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping eReality for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments
            List<Apartment> scrapedApartments = erealityScraper.scrapeApartments(searchUrl);

            int newApartments = 0;
            int updatedApartments = 0;
            int failedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                try {
                    if (saveOrUpdateApartment(apartment)) {
                        newApartments++;
                    } else {
                        updatedApartments++;
                    }
                } catch (Exception e) {
                    failedApartments++;
                    log.error("Failed to save apartment {} from eReality: {}",
                            apartment.getExternalId(), e.getMessage());
                    // Continue with next apartment instead of failing entire scraping
                }
            }

            log.info("eReality scraping completed for user {}: {} new, {} updated, {} failed apartments",
                    user.getEmail(), newApartments, updatedApartments, failedApartments);

            // Log source result
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "eReality", newApartments, updatedApartments,
                    failedApartments, duration, true, null);

            return newApartments;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "eReality", 0, 0, 0, duration, false, e.getMessage());
            throw e;
        }
    }

    /**
     * Scrape apartments from RealityIdnes
     */
    private int scrapeFromRealityIdnes(User user) throws IOException, InterruptedException {
        long startTime = System.currentTimeMillis();

        try {
            // Build search URL based on user preferences
            String searchUrl = realityIdnesScraper.buildSearchUrl(
                    user.getPreferredDistricts(),
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping RealityIdnes for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments with user context for enhanced filtering and age tracking
            List<Apartment> scrapedApartments = realityIdnesScraper.scrapeApartmentsWithUserContext(
                    searchUrl, user.getPreferredDistricts());

            int newApartments = 0;
            int updatedApartments = 0;
            int failedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                try {
                    if (saveOrUpdateApartment(apartment)) {
                        newApartments++;
                    } else {
                        updatedApartments++;
                    }
                } catch (Exception e) {
                    failedApartments++;
                    log.error("Failed to save apartment {} from RealityIdnes: {}",
                            apartment.getExternalId(), e.getMessage());
                    // Continue with next apartment instead of failing entire scraping
                }
            }

            log.info("RealityIdnes scraping completed for user {}: {} new, {} updated, {} failed apartments",
                    user.getEmail(), newApartments, updatedApartments, failedApartments);

            // Log source result
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "RealityIdnes", newApartments, updatedApartments,
                    failedApartments, duration, true, null);

            return newApartments;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "RealityIdnes", 0, 0, 0, duration, false, e.getMessage());
            throw e;
        }
    }

    /**
     * Scrape apartments from Byty.cz
     */
    private int scrapeFromBytysCz(User user) throws IOException, InterruptedException {
        long startTime = System.currentTimeMillis();

        try {
            // Build search URL based on user preferences (note: Byty.cz doesn't support
            // district filtering directly)
            String searchUrl = bytyScraper.buildSearchUrl(
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping Byty.cz for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments
            List<Apartment> scrapedApartments = bytyScraper.scrapeApartments(searchUrl);

            int newApartments = 0;
            int updatedApartments = 0;
            int failedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                try {
                    if (saveOrUpdateApartment(apartment)) {
                        newApartments++;
                    } else {
                        updatedApartments++;
                    }
                } catch (Exception e) {
                    failedApartments++;
                    log.error("Failed to save apartment {} from Byty.cz: {}",
                            apartment.getExternalId(), e.getMessage());
                    // Continue with next apartment instead of failing entire scraping
                }
            }

            log.info("Byty.cz scraping completed for user {}: {} new, {} updated, {} failed apartments",
                    user.getEmail(), newApartments, updatedApartments, failedApartments);

            // Log source result
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Byty.cz", newApartments, updatedApartments,
                    failedApartments, duration, true, null);

            return newApartments;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logSourceResult(user.getId(), "Byty.cz", 0, 0, 0, duration, false, e.getMessage());
            throw e;
        }
    }

    /**
     * Save or update apartment (returns true if new, false if updated)
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public boolean saveOrUpdateApartment(Apartment apartment) {
        // Validate apartment before saving
        if (!isValidApartment(apartment)) {
            log.warn("Skipping invalid apartment: {}", apartment.getExternalId());
            return false;
        }

        try {
            // Extract subdistrict from address if not already set
            if (apartment.getSubdistrict() == null && apartment.getAddress() != null) {
                apartment.setSubdistrict(extractSubdistrictFromAddress(apartment.getAddress()));
            }

            Optional<Apartment> existingApartment = apartmentRepository.findBySourceAndExternalId(
                    apartment.getSource(),
                    apartment.getExternalId());

            if (existingApartment.isPresent()) {
                // Update existing apartment
                Apartment existing = existingApartment.get();
                updateApartmentData(existing, apartment);
                existing.updateLastSeen();
                apartmentRepository.save(existing);
                return false; // Updated
            } else {
                // Save new apartment
                apartmentRepository.save(apartment);
                return true; // New
            }
        } catch (Exception e) {
            log.error("Failed to save apartment {} from {}: {}",
                    apartment.getExternalId(), apartment.getSource(), e.getMessage());
            // Re-throw to let caller handle the error count
            throw e;
        }
    }

    /**
     * Extract subdistrict from address by finding known subdistricts
     */
    private String extractSubdistrictFromAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            return null;
        }

        String normalizedAddress = address.toLowerCase().trim();

        // Check for each known subdistrict in the address
        for (String subdistrict : SubdistrictMapping.getSubdistrictMapping().keySet()) {
            if (normalizedAddress.contains(subdistrict)) {
                return subdistrict;
            }
        }

        return null;
    }

    /**
     * Validate apartment data before saving
     */
    private boolean isValidApartment(Apartment apartment) {
        if (apartment == null) {
            log.debug("Apartment is null");
            return false;
        }

        if (apartment.getSource() == null) {
            log.debug("Apartment source is null for apartment {}", apartment.getExternalId());
            return false;
        }

        if (apartment.getExternalId() == null || apartment.getExternalId().trim().isEmpty()) {
            log.debug("Apartment external ID is null or empty");
            return false;
        }

        if (apartment.getSourceUrl() == null || apartment.getSourceUrl().trim().isEmpty()) {
            log.debug("Apartment source URL is null or empty for apartment {}", apartment.getExternalId());
            return false;
        }

        if (apartment.getTitle() == null || apartment.getTitle().trim().isEmpty()) {
            log.debug("Apartment title is null or empty for apartment {}", apartment.getExternalId());
            return false;
        }

        if (apartment.getAddress() == null || apartment.getAddress().trim().isEmpty()) {
            log.debug("Apartment address is null or empty for apartment {}", apartment.getExternalId());
            return false;
        }

        if (apartment.getPricePerMonth() == null) {
            log.debug("Apartment price is null for apartment {}", apartment.getExternalId());
            return false;
        }

        if (apartment.getPricePerMonth().compareTo(BigDecimal.ZERO) <= 0) {
            log.debug("Apartment price is zero or negative for apartment {}: {}",
                    apartment.getExternalId(), apartment.getPricePerMonth());
            return false;
        }

        // Price sanity check - reject apartments with unrealistic prices
        if (apartment.getPricePerMonth().compareTo(new BigDecimal(200000)) > 0) {
            log.debug("Apartment price is unrealistically high for apartment {}: {}",
                    apartment.getExternalId(), apartment.getPricePerMonth());
            return false;
        }

        return true;
    }

    /**
     * Update apartment data from scraped data
     */
    private void updateApartmentData(Apartment existing, Apartment scraped) {
        // Update fields that might change
        if (scraped.getTitle() != null) {
            existing.setTitle(scraped.getTitle());
        }
        if (scraped.getPricePerMonth() != null) {
            existing.setPricePerMonth(scraped.getPricePerMonth());
        }
        if (scraped.getDescription() != null) {
            existing.setDescription(scraped.getDescription());
        }
        if (scraped.getImageUrls() != null) {
            existing.setImageUrls(scraped.getImageUrls());
        }
        if (scraped.getMainImageUrl() != null) {
            existing.setMainImageUrl(scraped.getMainImageUrl());
        }
        if (scraped.getSubdistrict() != null) {
            existing.setSubdistrict(scraped.getSubdistrict());
        } else if (existing.getSubdistrict() == null && existing.getAddress() != null) {
            // Try to extract subdistrict if not already set
            existing.setSubdistrict(extractSubdistrictFromAddress(existing.getAddress()));
        }

        // Update districts if provided
        if (scraped.getDistricts() != null && !scraped.getDistricts().isEmpty()) {
            existing.getDistricts().clear();
            existing.getDistricts().addAll(scraped.getDistricts());
        }

        // Update scraped data for debugging
        existing.setScrapedData(scraped.getScrapedData());

        // Ensure apartment is marked as active
        existing.setIsActive(true);
    }

    /**
     * Find apartments matching user preferences with eagerly loaded districts
     */
    public Page<Apartment> findApartmentsByUserPreferencesWithDistricts(User user, Pageable pageable) {
        return apartmentRepository.findByUserPreferencesWithDistricts(
                user.getPreferredDistricts(),
                user.getPreferredFlatTypes(),
                null, // No source filtering by default
                user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : BigDecimal.ZERO,
                user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : new BigDecimal(100000),
                pageable);
    }

    /**
     * Find apartments matching user preferences with eagerly loaded districts and
     * source filtering
     */
    public Page<Apartment> findApartmentsByUserPreferencesWithDistrictsAndSources(User user,
            Set<Apartment.ApartmentSource> sources, Pageable pageable) {
        Set<User.PragueDistrict> districts = user.getPreferredDistricts();
        Set<User.FlatType> flatTypes = user.getPreferredFlatTypes();
        BigDecimal minPrice = user.getMinPrice() != null ? BigDecimal.valueOf(user.getMinPrice()) : BigDecimal.ZERO;
        BigDecimal maxPrice = user.getMaxPrice() != null ? BigDecimal.valueOf(user.getMaxPrice())
                : BigDecimal.valueOf(100000);

        return apartmentRepository.findByUserPreferencesWithDistricts(districts, flatTypes, sources, minPrice, maxPrice,
                pageable);
    }

    /**
     * Find apartments by user preferences with sources and date range filtering
     */
    public Page<Apartment> findApartmentsByUserPreferencesWithDistrictsAndSourcesAndDateRange(User user,
            Set<Apartment.ApartmentSource> sources, Set<User.PragueDistrict> districts, Set<User.FlatType> flatTypes,
            BigDecimal minPrice, BigDecimal maxPrice, LocalDate fromDate, LocalDate toDate, Pageable pageable) {

        LocalDateTime fromDateTime = fromDate != null ? fromDate.atStartOfDay() : LocalDateTime.now().minusYears(1);
        LocalDateTime toDateTime = toDate != null ? toDate.atTime(23, 59, 59) : LocalDateTime.now();

        // Use user's preferences as defaults if not specified
        if (districts == null || districts.isEmpty()) {
            districts = user.getPreferredDistricts();
        }
        if (flatTypes == null || flatTypes.isEmpty()) {
            flatTypes = user.getPreferredFlatTypes();
        }
        if (minPrice == null && user.getMinPrice() != null) {
            minPrice = BigDecimal.valueOf(user.getMinPrice());
        }
        if (maxPrice == null && user.getMaxPrice() != null) {
            maxPrice = BigDecimal.valueOf(user.getMaxPrice());
        }

        // Set reasonable defaults
        if (minPrice == null) {
            minPrice = BigDecimal.ZERO;
        }
        if (maxPrice == null) {
            maxPrice = BigDecimal.valueOf(100000);
        }

        return apartmentRepository.findByUserPreferencesWithDistrictsAndDateRange(
                districts, flatTypes, sources, minPrice, maxPrice, fromDateTime, toDateTime, pageable);
    }

    /**
     * Find apartments matching user preferences
     */
    public Page<Apartment> findApartmentsByUserPreferences(User user, Pageable pageable) {
        return apartmentRepository.findByUserPreferences(
                user.getPreferredDistricts(),
                user.getPreferredFlatTypes(),
                null, // No source filtering by default
                user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : BigDecimal.ZERO,
                user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : new BigDecimal(100000),
                pageable);
    }

    /**
     * Find new apartments for user since last check
     */
    public List<Apartment> findNewApartmentsForUser(User user, LocalDateTime since) {
        return apartmentRepository.findNewApartmentsByUserPreferences(
                user.getPreferredDistricts(),
                user.getPreferredFlatTypes(),
                user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : BigDecimal.ZERO,
                user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : new BigDecimal(100000),
                since);
    }

    /**
     * Mark stale apartments as inactive
     */
    @Transactional
    public int markStaleApartmentsInactive(int daysThreshold) {
        LocalDateTime threshold = LocalDateTime.now().minusDays(daysThreshold);
        List<Apartment> staleApartments = apartmentRepository.findStaleApartments(threshold);

        if (!staleApartments.isEmpty()) {
            List<Long> ids = staleApartments.stream().map(Apartment::getId).toList();
            apartmentRepository.markAsInactive(ids);
            log.info("Marked {} apartments as inactive", ids.size());
        }

        return staleApartments.size();
    }

    /**
     * Get apartment statistics
     */
    public ApartmentStatistics getApartmentStatistics() {
        try {
            LocalDateTime since = LocalDateTime.now().minusDays(1);

            // Get individual statistics safely
            Long totalApartments = apartmentRepository.getTotalApartmentCount();
            Long newToday = apartmentRepository.getNewApartmentCount(since);
            Double averagePrice = apartmentRepository.getAveragePrice();
            Double minPrice = apartmentRepository.getMinPrice();
            Double maxPrice = apartmentRepository.getMaxPrice();

            // Handle null values safely
            long total = totalApartments != null ? totalApartments : 0L;
            long newTodayCount = newToday != null ? newToday : 0L;
            double avgPrice = averagePrice != null ? averagePrice : 0.0;
            double minPriceValue = minPrice != null ? minPrice : 0.0;
            double maxPriceValue = maxPrice != null ? maxPrice : 0.0;

            return new ApartmentStatistics(total, newTodayCount, avgPrice, minPriceValue, maxPriceValue);

        } catch (Exception e) {
            log.error("Failed to get apartment statistics: {}", e.getMessage(), e);
            // Return default statistics in case of error
            return new ApartmentStatistics(0, 0, 0.0, 0.0, 0.0);
        }
    }

    /**
     * Find apartment by ID with eagerly loaded districts
     */
    public Optional<Apartment> findByIdWithDistricts(Long id) {
        return apartmentRepository.findByIdWithDistricts(id);
    }

    /**
     * Find apartment by ID
     */
    public Optional<Apartment> findById(Long id) {
        return apartmentRepository.findById(id);
    }

    /**
     * Find apartments by district
     */
    public Page<Apartment> findByDistrict(User.PragueDistrict district, Pageable pageable) {
        return apartmentRepository.findByDistrictAndIsActiveTrueOrderByCreatedAtDesc(district, pageable);
    }

    /**
     * Find apartments by flat type
     */
    public Page<Apartment> findByFlatType(User.FlatType flatType, Pageable pageable) {
        return apartmentRepository.findByFlatTypeAndIsActiveTrueOrderByCreatedAtDesc(flatType, pageable);
    }

    /**
     * Find apartments by price range
     */
    public Page<Apartment> findByPriceRange(BigDecimal minPrice, BigDecimal maxPrice, Pageable pageable) {
        return apartmentRepository.findByPricePerMonthBetweenAndIsActiveTrueOrderByPricePerMonthAsc(
                minPrice, maxPrice, pageable);
    }

    /**
     * Find apartments by source
     */
    public Page<Apartment> findBySource(Apartment.ApartmentSource source, Pageable pageable) {
        return apartmentRepository.findBySourceAndIsActiveTrueOrderByCreatedAtDesc(source, pageable);
    }

    /**
     * Get count of active apartments by source
     */
    public List<SourceStats> getActiveApartmentsBySource() {
        return apartmentRepository.countActiveApartmentsBySource()
                .stream()
                .map(result -> new SourceStats(
                        (Apartment.ApartmentSource) result[0],
                        ((Number) result[1]).longValue()))
                .toList();
    }

    /**
     * Find apartments by subdistrict
     */
    public Page<Apartment> findBySubdistrict(String subdistrict, Pageable pageable) {
        return apartmentRepository.findBySubdistrictAndIsActiveTrueOrderByCreatedAtDesc(subdistrict, pageable);
    }

    /**
     * Get count of active apartments by subdistrict
     */
    public List<SubdistrictStats> getActiveApartmentsBySubdistrict() {
        return apartmentRepository.countActiveApartmentsBySubdistrict()
                .stream()
                .map(result -> new SubdistrictStats(
                        (String) result[0],
                        ((Number) result[1]).longValue()))
                .toList();
    }

    // DTOs for statistics
    public record ApartmentStatistics(
            long totalApartments,
            long newToday,
            double averagePrice,
            double minPrice,
            double maxPrice) {
    }

    public record SourceStats(
            Apartment.ApartmentSource source,
            long count) {
    }

    public record SubdistrictStats(
            String subdistrict,
            long count) {
    }

    /**
     * Clean up old apartment notifications (runs daily at 2 AM)
     * Keeps notifications for 30 days
     */
    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void cleanupOldNotifications() {
        try {
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
            apartmentNotificationRepository.deleteOldNotifications(cutoffDate);
            log.info("Cleaned up apartment notifications older than {}", cutoffDate);
        } catch (Exception e) {
            log.error("Failed to cleanup old notifications: {}", e.getMessage());
        }
    }

    public Page<Apartment> findApartmentsByAdvancedUserPreferences(User user,
            Set<Apartment.ApartmentSource> sources, Set<User.PragueDistrict> districts, Set<User.FlatType> flatTypes,
            BigDecimal minPrice, BigDecimal maxPrice, LocalDate fromDate, LocalDate toDate, Pageable pageable) {

        LocalDateTime fromDateTime = fromDate != null ? fromDate.atStartOfDay() : null;
        LocalDateTime toDateTime = toDate != null ? toDate.atTime(23, 59, 59) : null;

        // Use user's preferences as defaults if not specified, but pass null for empty
        // sets
        // so the repository queries can properly handle "all" cases
        if (districts == null || districts.isEmpty()) {
            districts = user.getPreferredDistricts();
            if (districts != null && districts.isEmpty()) {
                districts = null; // Convert empty set to null for "all districts"
            }
        }
        if (flatTypes == null || flatTypes.isEmpty()) {
            flatTypes = user.getPreferredFlatTypes();
            if (flatTypes != null && flatTypes.isEmpty()) {
                flatTypes = null; // Convert empty set to null for "all flat types"
            }
        }
        if (sources == null || (sources != null && sources.isEmpty())) {
            sources = null; // Pass null for "all sources"
        }

        if (minPrice == null && user.getMinPrice() != null) {
            minPrice = BigDecimal.valueOf(user.getMinPrice());
        }
        if (maxPrice == null && user.getMaxPrice() != null) {
            maxPrice = BigDecimal.valueOf(user.getMaxPrice());
        }

        // Set reasonable defaults
        if (minPrice == null) {
            minPrice = BigDecimal.ZERO;
        }
        if (maxPrice == null) {
            maxPrice = BigDecimal.valueOf(100000);
        }

        // For now, use the basic query and apply advanced filtering later if needed
        // This is simpler and avoids the PostgreSQL parameter type inference issues
        return apartmentRepository.findByUserPreferencesWithDistrictsAndDateRange(
                districts, flatTypes, sources, minPrice, maxPrice, fromDateTime, toDateTime, pageable);
    }

    /**
     * Helper method to convert a Set to a PostgreSQL-compatible string
     */
    private String setToPostgresString(Set<String> set) {
        if (set == null || set.isEmpty()) {
            return null;
        }
        return "{" + String.join(",", set) + "}";
    }

    /**
     * Find apartments by advanced filters with all individual filter parameters
     * This method is called from the ScrapingController with explicit filter values
     */
    public Page<Apartment> findApartmentsByAdvancedFilters(User user,
            Set<Apartment.ApartmentSource> sources, Set<User.PragueDistrict> districts, Set<String> subdistricts,
            Set<User.FlatType> flatTypes,
            BigDecimal minPrice, BigDecimal maxPrice, LocalDate fromDate, LocalDate toDate,
            Boolean hasElevator, Boolean hasParking, Boolean hasCellar, Boolean hasBalcony,
            Boolean hasTerrace, Boolean hasGarden, Boolean isFurnished,
            Set<String> energyClasses, Integer minFloor, Integer maxFloor,
            Integer minYearBuilt, Integer maxYearBuilt,
            BigDecimal maxUtilityFees, BigDecimal maxSecurityDeposit, Pageable pageable) {

        LocalDateTime fromDateTime = fromDate != null ? fromDate.atStartOfDay() : null;
        LocalDateTime toDateTime = toDate != null ? toDate.atTime(23, 59, 59) : null;

        // Use user's preferences as defaults if not specified, but pass null for empty
        // sets
        // so the repository queries can properly handle "all" cases
        if (districts == null || districts.isEmpty()) {
            districts = user.getPreferredDistricts();
            if (districts != null && districts.isEmpty()) {
                districts = null; // Convert empty set to null for "all districts"
            }
        }

        // Convert subdistricts to districts and merge with existing districts
        if (subdistricts != null && !subdistricts.isEmpty()) {
            Set<User.PragueDistrict> subdistrictMappedDistricts = new HashSet<>();
            for (String subdistrict : subdistricts) {
                Set<User.PragueDistrict> mappedDistricts = SubdistrictMapping.getDistrictsForSubdistrict(subdistrict);
                subdistrictMappedDistricts.addAll(mappedDistricts);
            }
            // Merge with existing districts - handle null case
            if (districts == null) {
                districts = subdistrictMappedDistricts;
            } else {
                Set<User.PragueDistrict> mergedDistricts = new HashSet<>(districts);
                mergedDistricts.addAll(subdistrictMappedDistricts);
                districts = mergedDistricts;
            }
        }

        if (flatTypes == null || flatTypes.isEmpty()) {
            flatTypes = user.getPreferredFlatTypes();
            if (flatTypes != null && flatTypes.isEmpty()) {
                flatTypes = null; // Convert empty set to null for "all flat types"
            }
        }
        if (sources == null || (sources != null && sources.isEmpty())) {
            sources = null; // Pass null for "all sources"
        }

        if (minPrice == null && user.getMinPrice() != null) {
            minPrice = BigDecimal.valueOf(user.getMinPrice());
        }
        if (maxPrice == null && user.getMaxPrice() != null) {
            maxPrice = BigDecimal.valueOf(user.getMaxPrice());
        }

        // Set reasonable defaults
        if (minPrice == null) {
            minPrice = BigDecimal.ZERO;
        }
        if (maxPrice == null) {
            maxPrice = BigDecimal.valueOf(100000);
        }

        return apartmentRepository.findByUserPreferencesWithDistrictsAndDateRange(
                districts, flatTypes, sources, minPrice, maxPrice, fromDateTime, toDateTime, pageable);
    }

    /**
     * Find apartments by subdistrict with filters
     */
    public Page<Apartment> findBySubdistrictWithFilters(
            String subdistrict,
            Set<User.FlatType> flatTypes,
            Set<Apartment.ApartmentSource> sources,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Pageable pageable) {

        if (subdistrict == null || subdistrict.isEmpty()) {
            // Fall back to regular search if no subdistrict specified
            return apartmentRepository.findByUserPreferences(
                    null,
                    flatTypes,
                    sources,
                    minPrice != null ? minPrice : BigDecimal.ZERO,
                    maxPrice != null ? maxPrice : new BigDecimal(1000000),
                    pageable);
        }

        return apartmentRepository.findBySubdistrictInAddressAndFilters(
                subdistrict,
                flatTypes,
                sources,
                minPrice != null ? minPrice : BigDecimal.ZERO,
                maxPrice != null ? maxPrice : new BigDecimal(1000000),
                pageable);
    }

    /**
     * Get apartment statistics filtered by user preferences with advanced filtering
     */
    @Transactional(readOnly = true)
    public ApartmentStatistics getApartmentStatisticsForUser(User user,
            Boolean hasElevator, Boolean hasParking, Boolean hasCellar,
            Boolean hasBalcony, Boolean hasTerrace, Boolean hasGarden, Boolean isFurnished,
            Set<String> energyClasses, Integer minFloor, Integer maxFloor,
            Integer minYearBuilt, Integer maxYearBuilt, BigDecimal maxUtilityFees,
            BigDecimal maxSecurityDeposit) {
        try {
            LocalDateTime since = LocalDateTime.now().minusDays(1);
            Set<User.PragueDistrict> districtEnums = user.getPreferredDistricts();
            Set<User.FlatType> flatTypeEnums = user.getPreferredFlatTypes();

            // Convert enums to strings for native query
            Set<String> districtsSet = null;
            if (districtEnums != null && !districtEnums.isEmpty()) {
                districtsSet = districtEnums.stream().map(Enum::name).collect(Collectors.toSet());
            }

            Set<String> flatTypesSet = null;
            if (flatTypeEnums != null && !flatTypeEnums.isEmpty()) {
                flatTypesSet = flatTypeEnums.stream().map(Enum::name).collect(Collectors.toSet());
            }

            // Handle empty energy classes
            if (energyClasses != null && energyClasses.isEmpty()) {
                energyClasses = null;
            }

            // Convert Sets to PostgreSQL array format
            String districts = setToPostgresString(districtsSet);
            String flatTypes = setToPostgresString(flatTypesSet);
            String energyClassesStr = setToPostgresString(energyClasses);

            // Flag to check if energyClasses is empty
            boolean energyClassesEmpty = (energyClasses == null || energyClasses.isEmpty());

            BigDecimal minPrice = user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : BigDecimal.ZERO;
            BigDecimal maxPrice = user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice())
                    : new BigDecimal(100000);

            // Convert Integer to BigDecimal for maxUtilityFees and maxSecurityDeposit if
            // they are null but the user has preferences
            if (maxUtilityFees == null && user.getMaxUtilityFees() != null) {
                maxUtilityFees = new BigDecimal(user.getMaxUtilityFees());
            }
            if (maxSecurityDeposit == null && user.getMaxSecurityDeposit() != null) {
                maxSecurityDeposit = new BigDecimal(user.getMaxSecurityDeposit());
            }

            // Ensure BigDecimal values are properly initialized to avoid null pointer
            // exceptions
            if (minPrice == null)
                minPrice = BigDecimal.ZERO;

            // Get filtered statistics with advanced filters
            Long totalApartments = apartmentRepository.countByUserPreferencesWithAdvancedFilters(
                    districts, flatTypes, minPrice, maxPrice,
                    hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                    energyClassesStr, energyClassesEmpty, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                    maxUtilityFees, maxSecurityDeposit);

            // Get other statistics
            // For now, use a simplified approach for new apartments
            Long newToday = 0L;
            try {
                // Try to get the count of new apartments today with advanced filters
                try {
                    newToday = apartmentRepository.countNewApartmentsByUserPreferencesWithAdvancedFilters(
                            districts, flatTypes, minPrice, maxPrice, since,
                            hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                            energyClassesStr, energyClassesEmpty, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                            maxUtilityFees, maxSecurityDeposit);
                } catch (Exception e) {
                    log.warn("Failed to get advanced new apartment count, falling back to basic: {}", e.getMessage());
                    // Fall back to basic count if advanced fails
                    newToday = apartmentRepository.countNewApartmentsByUserPreferences(
                            districtEnums, flatTypeEnums, minPrice, maxPrice, since);
                }
            } catch (Exception e) {
                log.warn("Failed to get new apartment count: {}", e.getMessage());
            }

            // Get price statistics
            Double averagePrice = 0.0;
            Double minPriceValue = 0.0;
            Double maxPriceValue = 0.0;

            try {
                // Try to use advanced filters for price statistics
                try {
                    averagePrice = apartmentRepository.getAveragePriceByUserPreferencesWithAdvancedFilters(
                            districts, flatTypes, minPrice, maxPrice,
                            hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                            energyClassesStr, energyClassesEmpty, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                            maxUtilityFees, maxSecurityDeposit);
                    minPriceValue = apartmentRepository.getMinPriceByUserPreferencesWithAdvancedFilters(
                            districts, flatTypes, minPrice, maxPrice,
                            hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                            energyClassesStr, energyClassesEmpty, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                            maxUtilityFees, maxSecurityDeposit);
                    maxPriceValue = apartmentRepository.getMaxPriceByUserPreferencesWithAdvancedFilters(
                            districts, flatTypes, minPrice, maxPrice,
                            hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                            energyClassesStr, energyClassesEmpty, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                            maxUtilityFees, maxSecurityDeposit);
                } catch (Exception e) {
                    log.warn("Failed to get advanced price statistics, falling back to basic: {}", e.getMessage());
                    // Fall back to basic price statistics if advanced fails
                    averagePrice = apartmentRepository.getAveragePriceByUserPreferences(
                            districtEnums, flatTypeEnums, minPrice, maxPrice);
                    minPriceValue = apartmentRepository.getMinPriceByUserPreferences(
                            districtEnums, flatTypeEnums, minPrice, maxPrice);
                    maxPriceValue = apartmentRepository.getMaxPriceByUserPreferences(
                            districtEnums, flatTypeEnums, minPrice, maxPrice);
                }
            } catch (Exception e) {
                log.warn("Failed to get price statistics: {}", e.getMessage());
            }

            // Handle null values safely
            long total = totalApartments != null ? totalApartments : 0L;
            long newTodayCount = newToday != null ? newToday : 0L;
            double avgPrice = averagePrice != null ? averagePrice : 0.0;
            double minPriceFiltered = minPriceValue != null ? minPriceValue : 0.0;
            double maxPriceFiltered = maxPriceValue != null ? maxPriceValue : 0.0;

            return new ApartmentStatistics(total, newTodayCount, avgPrice, minPriceFiltered, maxPriceFiltered);

        } catch (Exception e) {
            log.error("Failed to get apartment statistics for user: {}", e.getMessage(), e);
            // Return default statistics in case of error
            return new ApartmentStatistics(0, 0, 0.0, 0.0, 0.0);
        }
    }

    /**
     * Get apartment statistics filtered by user preferences (simplified version)
     */
    public ApartmentStatistics getApartmentStatisticsForUser(User user) {
        // Call the enhanced version with null for all advanced filters
        return getApartmentStatisticsForUser(
                user,
                null, // hasElevator
                null, // hasParking
                null, // hasCellar
                null, // hasBalcony
                null, // hasTerrace
                null, // hasGarden
                null, // isFurnished
                null, // energyClasses
                null, // minFloor
                null, // maxFloor
                null, // minYearBuilt
                null, // maxYearBuilt
                null, // maxUtilityFees
                null // maxSecurityDeposit
        );
    }
}