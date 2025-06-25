package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.ApartmentNotification;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentNotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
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

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        JobDataMap dataMap = context.getJobDetail().getJobDataMap();
        Long userId = dataMap.getLong("userId");

        log.info("Starting scraping job for user {}", userId);

        try {
            // Get user with preferences and additional emails
            User user = userService.findByIdWithPreferencesAndEmails(userId)
                    .orElseThrow(() -> new JobExecutionException("User not found: " + userId));

            if (!user.isEnabled() || !user.isEmailVerified()) {
                log.warn("User {} is disabled or email not verified, skipping scraping", userId);
                return;
            }

            // Check if user has preferences set
            if ((user.getPreferredDistricts() == null || user.getPreferredDistricts().isEmpty()) &&
                    (user.getPreferredFlatTypes() == null || user.getPreferredFlatTypes().isEmpty())) {
                log.warn("User {} has no preferences set, skipping scraping", userId);
                return;
            }

            // Perform scraping
            int newApartments = apartmentService.scrapeApartmentsForUser(user);

            // Update job execution info
            scrapingJobService.updateLastExecution(userId, LocalDateTime.now(), true);

            // Send notification email if new apartments found and notifications enabled
            if (newApartments > 0 && user.isNotificationsEnabled()) {
                sendNewApartmentsNotification(user, newApartments);
            }

            log.info("Completed scraping job for user {}: {} new apartments found", userId, newApartments);

        } catch (Exception e) {
            log.error("Error executing scraping job for user {}: {}", userId, e.getMessage(), e);

            // Update job execution info with failure
            scrapingJobService.updateLastExecution(userId, LocalDateTime.now(), false);

            throw new JobExecutionException("Scraping job failed for user " + userId, e);
        }
    }

    private void sendNewApartmentsNotification(User user, int newApartments) {
        try {
            log.info("Sending email notification to {} about {} new apartments", user.getEmail(), newApartments);

            // Get all apartments that match user preferences
            // We'll send notifications for the newly scraped apartments
            List<Apartment> matchingApartments = apartmentService.findApartmentsByUserPreferences(user,
                    org.springframework.data.domain.PageRequest.of(0, 100)).getContent();

            if (matchingApartments.isEmpty()) {
                log.debug("No apartments found matching user preferences for user {}", user.getEmail());
                return;
            }

            // Filter out apartments that have already been sent to this user
            Set<Long> sentApartmentIds = apartmentNotificationRepository.findSentApartmentIdsByUser(user);
            List<Apartment> unsentApartments = matchingApartments.stream()
                    .filter(apartment -> !sentApartmentIds.contains(apartment.getId()))
                    .collect(Collectors.toList());

            if (unsentApartments.isEmpty()) {
                log.debug("All matching apartments have already been sent to user {}", user.getEmail());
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
}