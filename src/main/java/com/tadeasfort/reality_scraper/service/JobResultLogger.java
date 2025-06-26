package com.tadeasfort.reality_scraper.service;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Dedicated logger for scraping job results.
 * Logs to a separate file with concise format for monitoring job performance.
 */
@Service
@Slf4j
public class JobResultLogger {

    private static final Logger jobLogger = LoggerFactory.getLogger(JobResultLogger.class);
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Log the start of a scraping job for a user
     */
    public void logJobStart(Long userId, String userEmail) {
        jobLogger.info("JOB_START - User: {} ({}) - Started at: {}",
                userId, userEmail, LocalDateTime.now().format(FORMATTER));
    }

    /**
     * Log the completion of a scraping job with results per source
     */
    public void logJobComplete(Long userId, String userEmail, Map<String, Integer> sourceResults,
            boolean success, String errorMessage, long durationMs) {
        StringBuilder resultBuilder = new StringBuilder();
        resultBuilder.append("JOB_COMPLETE - User: ").append(userId)
                .append(" (").append(userEmail).append(") - ");

        if (success) {
            resultBuilder.append("SUCCESS - ");
            int totalApartments = sourceResults.values().stream().mapToInt(Integer::intValue).sum();
            resultBuilder.append("Total: ").append(totalApartments).append(" apartments - ");

            // Add per-source breakdown
            sourceResults.entrySet().forEach(
                    entry -> resultBuilder.append(entry.getKey()).append(": ").append(entry.getValue()).append(", "));

            // Remove trailing comma and space
            if (resultBuilder.toString().endsWith(", ")) {
                resultBuilder.setLength(resultBuilder.length() - 2);
            }
        } else {
            resultBuilder.append("FAILED - Error: ").append(errorMessage != null ? errorMessage : "Unknown error");
        }

        resultBuilder.append(" - Duration: ").append(durationMs).append("ms")
                .append(" - Completed at: ").append(LocalDateTime.now().format(FORMATTER));

        jobLogger.info(resultBuilder.toString());
    }

    /**
     * Log individual source scraping results
     */
    public void logSourceResult(Long userId, String source, int newApartments, int updatedApartments,
            int failedApartments, long sourceDurationMs, boolean success, String errorMessage) {
        StringBuilder sourceBuilder = new StringBuilder();
        sourceBuilder.append("SOURCE_RESULT - User: ").append(userId)
                .append(" - Source: ").append(source).append(" - ");

        if (success) {
            sourceBuilder.append("SUCCESS - New: ").append(newApartments)
                    .append(", Updated: ").append(updatedApartments)
                    .append(", Failed: ").append(failedApartments)
                    .append(", Duration: ").append(sourceDurationMs).append("ms");
        } else {
            sourceBuilder.append("FAILED - Error: ").append(errorMessage != null ? errorMessage : "Unknown error")
                    .append(", Duration: ").append(sourceDurationMs).append("ms");
        }

        jobLogger.info(sourceBuilder.toString());
    }

    /**
     * Log when a job is skipped (e.g., due to recent execution or other conditions)
     */
    public void logJobSkipped(Long userId, String userEmail, String reason) {
        jobLogger.info("JOB_SKIPPED - User: {} ({}) - Reason: {} - Time: {}",
                userId, userEmail, reason, LocalDateTime.now().format(FORMATTER));
    }

    /**
     * Log job failure with details
     */
    public void logJobFailed(Long userId, String userEmail, String errorMessage, long durationMs) {
        jobLogger.info("JOB_FAILED - User: {} ({}) - Error: {} - Duration: {}ms - Time: {}",
                userId, userEmail, errorMessage, durationMs, LocalDateTime.now().format(FORMATTER));
    }
}