package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.ApartmentNotification;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentNotificationRepository;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserScrapingJob implements Job {

    private final UserService userService;
    private final ApartmentService apartmentService;
    private final ScrapingJobService scrapingJobService;
    private final EmailService emailService;
    private final ApartmentNotificationRepository apartmentNotificationRepository;
    private final ApartmentRepository apartmentRepository;
    private final JobResultLogger jobResultLogger;

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        JobDataMap dataMap = context.getJobDetail().getJobDataMap();
        Long userId = dataMap.getLong("userId");
        long startTime = System.currentTimeMillis();

        log.info("Starting scraping job for user {}", userId);

        try {
            // Get user with preferences and additional emails
            User user = userService.findByIdWithPreferencesAndEmails(userId)
                    .orElseThrow(() -> new JobExecutionException("User not found: " + userId));

            // Check if this is a misfire that should be skipped
            ScrapingJobService.ScrapingJobInfo jobInfo = scrapingJobService.getUserJobInfo(userId);
            if (jobInfo != null && jobInfo.getLastExecution() != null) {
                LocalDateTime lastExecution = jobInfo.getLastExecution();
                LocalDateTime now = LocalDateTime.now();
                long minutesSinceLastRun = java.time.Duration.between(lastExecution, now).toMinutes();

                // If job ran less than half the interval ago (minimum 30 minutes), skip
                // execution
                int minIntervalMinutes = Math.max(30, jobInfo.getIntervalHours() * 30); // Half the interval, minimum 30
                                                                                        // min

                if (minutesSinceLastRun < minIntervalMinutes) {
                    log.info("Skipping job execution for user {} - last ran {} minutes ago (minimum interval: {})",
                            userId, minutesSinceLastRun, minIntervalMinutes);
                    jobResultLogger.logJobSkipped(userId, user.getEmail(),
                            "Job ran recently (" + minutesSinceLastRun + " minutes ago)");
                    return;
                }
            }

            // Log job start
            jobResultLogger.logJobStart(userId, user.getEmail());

            if (!user.isEnabled() || !user.isEmailVerified()) {
                log.warn("User {} is disabled or email not verified, skipping scraping", userId);
                jobResultLogger.logJobSkipped(userId, user.getEmail(), "User disabled or email not verified");
                return;
            }

            // Allow scraping even if user has no specific preferences - this will scrape
            // all apartments
            // Only skip if user explicitly disabled scraping (which we don't have a flag
            // for yet)
            log.info("Starting scraping for user {} with preferences: districts={}, flatTypes={}",
                    userId,
                    user.getPreferredDistricts() != null ? user.getPreferredDistricts().size() : "all",
                    user.getPreferredFlatTypes() != null ? user.getPreferredFlatTypes().size() : "all");

            // Perform scraping and get results per source
            Map<String, Integer> sourceResults = apartmentService.scrapeApartmentsForUserWithResults(user);
            int totalNewApartments = sourceResults.values().stream().mapToInt(Integer::intValue).sum();

            // Update job execution info
            scrapingJobService.updateLastExecution(userId, LocalDateTime.now(), true);

            // Log successful completion
            long duration = System.currentTimeMillis() - startTime;
            jobResultLogger.logJobComplete(userId, user.getEmail(), sourceResults, true, null, duration);

            // Send notification email if new apartments found and notifications enabled
            if (totalNewApartments > 0 && user.isNotificationsEnabled()) {
                sendNewApartmentsNotification(user, totalNewApartments);
            }

            log.info("Completed scraping job for user {}: {} new apartments found", userId, totalNewApartments);

        } catch (Exception e) {
            log.error("Error executing scraping job for user {}: {}", userId, e.getMessage(), e);

            // Update job execution info with failure
            scrapingJobService.updateLastExecution(userId, LocalDateTime.now(), false);

            // Log job failure
            long duration = System.currentTimeMillis() - startTime;
            User user = userService.findById(userId).orElse(null);
            String userEmail = user != null ? user.getEmail() : "unknown";
            jobResultLogger.logJobFailed(userId, userEmail, e.getMessage(), duration);

            throw new JobExecutionException("Scraping job failed for user " + userId, e);
        }
    }

    private void sendNewApartmentsNotification(User user, int newApartments) {
        try {
            log.info("Sending email notification to {} about {} new apartments", user.getEmail(), newApartments);

            // Get all recently created apartments (last 2 hours to be safe) with districts
            // eagerly loaded
            LocalDateTime recentTime = LocalDateTime.now().minusHours(2);
            List<Apartment> recentApartments = apartmentRepository
                    .findByCreatedAtAfterAndIsActiveTrueWithDistricts(recentTime);

            log.debug("Found {} recently created apartments in total", recentApartments.size());

            // Filter by user preferences in code for better debugging
            List<Apartment> matchingApartments = recentApartments.stream()
                    .filter(apartment -> apartmentMatchesUserPreferences(apartment, user))
                    .collect(Collectors.toList());

            log.debug("Found {} recently created apartments matching user preferences for user {}",
                    matchingApartments.size(), user.getEmail());

            if (matchingApartments.isEmpty()) {
                log.debug("No recently created apartments found matching user preferences for user {}",
                        user.getEmail());
                return;
            }

            // Filter out apartments that have already been sent to this user
            Set<Long> sentApartmentIds = apartmentNotificationRepository.findSentApartmentIdsByUser(user);
            List<Apartment> unsentApartments = matchingApartments.stream()
                    .filter(apartment -> !sentApartmentIds.contains(apartment.getId()))
                    .collect(Collectors.toList());

            log.debug("After filtering already sent apartments, {} unsent apartments remain for user {}",
                    unsentApartments.size(), user.getEmail());

            if (unsentApartments.isEmpty()) {
                log.debug("All recently created matching apartments have already been sent to user {}",
                        user.getEmail());
                return;
            }

            // Send email with only new, unsent apartments
            emailService.sendNewApartmentsEmail(user, unsentApartments);

            // Mark apartments as sent to this user
            List<ApartmentNotification> notifications = unsentApartments.stream()
                    .map(apartment -> new ApartmentNotification(user, apartment))
                    .collect(Collectors.toList());
            apartmentNotificationRepository.saveAll(notifications);

            log.info("Successfully sent email notification to {} about {} new apartments",
                    user.getEmail(), unsentApartments.size());

        } catch (Exception e) {
            log.error("Failed to send new apartments notification to user {}: {}", user.getId(), e.getMessage());
            // Don't throw exception here as scraping was successful
        }
    }

    private boolean apartmentMatchesUserPreferences(Apartment apartment, User user) {
        // Check districts - use new multiple districts support
        if (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty()) {
            if (!apartment.hasAnyDistrict(user.getPreferredDistricts())) {
                log.debug("Apartment {} doesn't match district preference. Apartment districts: {}, User districts: {}",
                        apartment.getId(), apartment.getDistrictsDisplay(), user.getPreferredDistricts());
                return false;
            }
        }

        // Check flat types
        if (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty()) {
            if (apartment.getFlatType() == null || !user.getPreferredFlatTypes().contains(apartment.getFlatType())) {
                log.debug("Apartment {} doesn't match flat type preference. Apartment type: {}, User types: {}",
                        apartment.getId(), apartment.getFlatType(), user.getPreferredFlatTypes());
                return false;
            }
        }

        // Check price range
        if (apartment.getPricePerMonth() == null) {
            log.debug("Apartment {} has no price, excluding from notification", apartment.getId());
            return false;
        }

        BigDecimal minPrice = user.getMinPrice() != null ? new BigDecimal(user.getMinPrice()) : BigDecimal.ZERO;
        BigDecimal maxPrice = user.getMaxPrice() != null ? new BigDecimal(user.getMaxPrice()) : new BigDecimal(100000);

        if (apartment.getPricePerMonth().compareTo(minPrice) < 0 ||
                apartment.getPricePerMonth().compareTo(maxPrice) > 0) {
            log.debug("Apartment {} doesn't match price preference. Apartment price: {}, User range: {} - {}",
                    apartment.getId(), apartment.getPricePerMonth(), minPrice, maxPrice);
            return false;
        }

        log.debug("Apartment {} matches all user preferences", apartment.getId());
        return true;
    }
}