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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApartmentService {

    private final ApartmentRepository apartmentRepository;
    private final ApartmentNotificationRepository apartmentNotificationRepository;
    private final SrealityScraper srealityScraper;

    /**
     * Scrape apartments based on user preferences
     */
    @Transactional
    public int scrapeApartmentsForUser(User user) {
        try {
            // Build search URL based on user preferences
            String searchUrl = srealityScraper.buildSearchUrl(
                    user.getPreferredDistricts(),
                    user.getPreferredFlatTypes(),
                    user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : null,
                    user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : null);

            log.info("Scraping apartments for user {} with URL: {}", user.getEmail(), searchUrl);

            // Scrape apartments
            List<Apartment> scrapedApartments = srealityScraper.scrapeApartments(searchUrl);

            int newApartments = 0;
            int updatedApartments = 0;

            for (Apartment apartment : scrapedApartments) {
                if (saveOrUpdateApartment(apartment)) {
                    newApartments++;
                } else {
                    updatedApartments++;
                }
            }

            log.info("Scraping completed for user {}: {} new, {} updated apartments",
                    user.getEmail(), newApartments, updatedApartments);

            return newApartments;

        } catch (IOException e) {
            log.error("Failed to scrape apartments for user {}: {}", user.getEmail(), e.getMessage());
            throw new RuntimeException("Scraping failed", e);
        }
    }

    /**
     * Save or update apartment (returns true if new, false if updated)
     */
    @Transactional
    public boolean saveOrUpdateApartment(Apartment apartment) {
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

        // Update scraped data for debugging
        existing.setScrapedData(scraped.getScrapedData());

        // Ensure apartment is marked as active
        existing.setIsActive(true);
    }

    /**
     * Find apartments matching user preferences
     */
    public Page<Apartment> findApartmentsByUserPreferences(User user, Pageable pageable) {
        return apartmentRepository.findByUserPreferences(
                user.getPreferredDistricts(),
                user.getPreferredFlatTypes(),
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
}