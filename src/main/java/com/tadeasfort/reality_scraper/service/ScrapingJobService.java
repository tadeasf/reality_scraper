package com.tadeasfort.reality_scraper.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ScrapingJobService {

    private final Scheduler scheduler;
    private final RedisTemplate<String, Object> redisTemplate;
    private final UserService userService;

    private static final String JOB_GROUP = "scraping-jobs";
    private static final String TRIGGER_GROUP = "scraping-triggers";
    private static final String REDIS_KEY_PREFIX = "scraping:job:";

    /**
     * Initialize jobs for existing users on application startup
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void initializeExistingUserJobs() {
        log.info("Initializing scraping jobs for existing users...");
        try {
            List<com.tadeasfort.reality_scraper.model.User> usersWithPreferences = userService
                    .findUsersWithPreferences();
            log.info("Found {} users with preferences", usersWithPreferences.size());

            int jobsCreated = 0;
            for (com.tadeasfort.reality_scraper.model.User user : usersWithPreferences) {
                // Check if this is a test user
                boolean isTestUser = user.getEmail().matches("test_\\d+@example\\.com");

                // Only create jobs for email-verified users or test users
                if ((user.isEmailVerified() || isTestUser) && !hasActiveJob(user.getId())) {
                    scheduleUserScrapingJob(user.getId(), 1); // Default 1 hour
                    jobsCreated++;
                    log.info("Auto-created scraping job for user: {} ({})", user.getEmail(), user.getId());
                } else if (!user.isEmailVerified() && !isTestUser) {
                    log.debug("User {} has preferences but email not verified - skipping job creation",
                            user.getEmail());
                } else {
                    log.debug("User {} already has an active scraping job", user.getEmail());
                }
            }

            log.info("Completed initialization of scraping jobs. Created {} new jobs.", jobsCreated);
            logScheduledJobs(); // Log current job status
        } catch (Exception e) {
            log.error("Failed to initialize scraping jobs: {}", e.getMessage(), e);
        }
    }

    /**
     * Schedule scraping job for user
     */
    public synchronized void scheduleUserScrapingJob(Long userId, int intervalHours) {
        try {
            String jobName = "user-scraping-" + userId;
            String triggerName = "user-scraping-trigger-" + userId;

            log.info("Scheduling scraping job for user {} with {} hour interval", userId, intervalHours);

            // First, remove any existing job for this user to prevent duplicates
            try {
                JobKey existingJobKey = new JobKey(jobName, JOB_GROUP);
                if (scheduler.checkExists(existingJobKey)) {
                    log.info("Removing existing job for user {} before creating new one", userId);
                    scheduler.deleteJob(existingJobKey);
                }
            } catch (SchedulerException e) {
                log.warn("Failed to check/remove existing job for user {}: {}", userId, e.getMessage());
            }

            // Create job detail
            JobDetail job = JobBuilder.newJob(UserScrapingJob.class)
                    .withIdentity(jobName, JOB_GROUP)
                    .usingJobData("userId", userId)
                    .build();

            // Create trigger - run every intervalHours
            Trigger trigger = TriggerBuilder.newTrigger()
                    .withIdentity(triggerName, TRIGGER_GROUP)
                    .startNow()
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                            .withIntervalInHours(intervalHours)
                            .repeatForever())
                    .build();

            // Schedule the job
            scheduler.scheduleJob(job, trigger);

            // Store job info in Redis for tracking
            try {
                String redisKey = REDIS_KEY_PREFIX + userId;
                ScrapingJobInfo jobInfo = new ScrapingJobInfo(
                        userId,
                        jobName,
                        triggerName,
                        intervalHours,
                        LocalDateTime.now(),
                        null,
                        true);
                redisTemplate.opsForValue().set(redisKey, jobInfo);
            } catch (Exception e) {
                log.warn("Failed to store job info in Redis for user {}: {}", userId, e.getMessage());
                // Continue without Redis - job scheduling still works
            }

            log.info("Successfully scheduled scraping job for user {} with interval {} hours", userId, intervalHours);

        } catch (SchedulerException e) {
            log.error("Failed to schedule scraping job for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to schedule job", e);
        }
    }

    /**
     * Update user scraping job interval
     */
    public void updateUserScrapingJobInterval(Long userId, int newIntervalHours) {
        try {
            log.info("Updating scraping job interval for user {} to {} hours", userId, newIntervalHours);

            // Remove existing job
            removeUserScrapingJob(userId);

            // Schedule new job with updated interval
            scheduleUserScrapingJob(userId, newIntervalHours);

            log.info("Successfully updated scraping job interval for user {} to {} hours", userId, newIntervalHours);

        } catch (Exception e) {
            log.error("Failed to update scraping job for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to update job", e);
        }
    }

    /**
     * Remove user scraping job
     */
    public void removeUserScrapingJob(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);

            if (scheduler.checkExists(jobKey)) {
                scheduler.deleteJob(jobKey);
                log.info("Removed scraping job for user {}", userId);
            } else {
                log.debug("No scraping job found to remove for user {}", userId);
            }

            // Remove from Redis
            String redisKey = REDIS_KEY_PREFIX + userId;
            redisTemplate.delete(redisKey);

        } catch (SchedulerException e) {
            log.error("Failed to remove scraping job for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to remove job", e);
        }
    }

    /**
     * Pause user scraping job
     */
    public void pauseUserScrapingJob(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);

            if (scheduler.checkExists(jobKey)) {
                scheduler.pauseJob(jobKey);

                // Update Redis info
                String redisKey = REDIS_KEY_PREFIX + userId;
                ScrapingJobInfo jobInfo = (ScrapingJobInfo) redisTemplate.opsForValue().get(redisKey);
                if (jobInfo != null) {
                    jobInfo.setActive(false);
                    redisTemplate.opsForValue().set(redisKey, jobInfo);
                }

                log.info("Paused scraping job for user {}", userId);
            } else {
                log.warn("No scraping job found to pause for user {}", userId);
            }

        } catch (SchedulerException e) {
            log.error("Failed to pause scraping job for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to pause job", e);
        }
    }

    /**
     * Resume user scraping job
     */
    public void resumeUserScrapingJob(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);

            if (scheduler.checkExists(jobKey)) {
                scheduler.resumeJob(jobKey);

                // Update Redis info
                String redisKey = REDIS_KEY_PREFIX + userId;
                ScrapingJobInfo jobInfo = (ScrapingJobInfo) redisTemplate.opsForValue().get(redisKey);
                if (jobInfo != null) {
                    jobInfo.setActive(true);
                    redisTemplate.opsForValue().set(redisKey, jobInfo);
                }

                log.info("Resumed scraping job for user {}", userId);
            } else {
                log.warn("No scraping job found to resume for user {}", userId);
            }

        } catch (SchedulerException e) {
            log.error("Failed to resume scraping job for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to resume job", e);
        }
    }

    /**
     * Get job info for user
     */
    public ScrapingJobInfo getUserJobInfo(Long userId) {
        try {
            String redisKey = REDIS_KEY_PREFIX + userId;
            ScrapingJobInfo jobInfo = (ScrapingJobInfo) redisTemplate.opsForValue().get(redisKey);

            // If Redis has the info, return it
            if (jobInfo != null) {
                return jobInfo;
            }

            // Fallback: if Redis doesn't have info but job exists in Quartz, create minimal
            // info
            if (hasActiveJob(userId)) {
                log.info("Creating fallback job info for user {} (Redis lookup failed but job exists)", userId);
                String jobName = "user-scraping-" + userId;
                String triggerName = "user-scraping-trigger-" + userId;

                // Try to get interval from trigger if possible
                int intervalHours = 1; // Default
                try {
                    TriggerKey triggerKey = new TriggerKey(triggerName, TRIGGER_GROUP);
                    Trigger trigger = scheduler.getTrigger(triggerKey);
                    if (trigger instanceof SimpleTrigger) {
                        SimpleTrigger simpleTrigger = (SimpleTrigger) trigger;
                        long intervalMs = simpleTrigger.getRepeatInterval();
                        intervalHours = (int) (intervalMs / (1000 * 60 * 60)); // Convert to hours
                    }
                } catch (Exception e) {
                    log.debug("Could not retrieve interval from trigger for user {}: {}", userId, e.getMessage());
                }

                ScrapingJobInfo fallbackInfo = new ScrapingJobInfo(
                        userId,
                        jobName,
                        triggerName,
                        intervalHours,
                        LocalDateTime.now(), // We don't know the real creation time
                        null, // We don't know the last execution
                        true);

                // Try to store it back in Redis for future use
                try {
                    redisTemplate.opsForValue().set(redisKey, fallbackInfo);
                    log.debug("Stored fallback job info in Redis for user {}", userId);
                } catch (Exception redisException) {
                    log.debug("Could not store fallback job info in Redis for user {}: {}", userId,
                            redisException.getMessage());
                }

                return fallbackInfo;
            }

            return null;
        } catch (Exception e) {
            log.warn("Failed to get job info from Redis for user {}: {}", userId, e.getMessage());

            // Even if Redis fails completely, try the fallback approach
            if (hasActiveJob(userId)) {
                log.info("Redis completely failed, creating minimal fallback job info for user {}", userId);
                String jobName = "user-scraping-" + userId;
                String triggerName = "user-scraping-trigger-" + userId;

                return new ScrapingJobInfo(
                        userId,
                        jobName,
                        triggerName,
                        1, // Default interval
                        LocalDateTime.now(),
                        null,
                        true);
            }

            return null;
        }
    }

    /**
     * Update last execution time for user job
     */
    public void updateLastExecution(Long userId, LocalDateTime lastExecution, boolean successful) {
        try {
            String redisKey = REDIS_KEY_PREFIX + userId;
            ScrapingJobInfo jobInfo = (ScrapingJobInfo) redisTemplate.opsForValue().get(redisKey);

            if (jobInfo != null) {
                jobInfo.setLastExecution(lastExecution);
                jobInfo.setLastExecutionSuccessful(successful);
                redisTemplate.opsForValue().set(redisKey, jobInfo);

                log.debug("Updated last execution for user {}: {} (successful: {})",
                        userId, lastExecution, successful);
            }
        } catch (Exception e) {
            log.warn("Failed to update job execution info in Redis for user {}: {}", userId, e.getMessage());
            // Continue without Redis - this is not critical for job execution
        }
    }

    /**
     * Check if user has active scraping job
     */
    public boolean hasActiveJob(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);
            boolean exists = scheduler.checkExists(jobKey);
            log.debug("Checking if job exists for user {}: {}", userId, exists);
            return exists;
        } catch (SchedulerException e) {
            log.error("Error checking if job exists for user {}: {}", userId, e.getMessage());
            return false;
        }
    }

    /**
     * Trigger immediate scraping for user
     */
    public void triggerImmediateScraping(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);

            if (scheduler.checkExists(jobKey)) {
                scheduler.triggerJob(jobKey);
                log.info("Triggered immediate scraping for user {}", userId);
            } else {
                log.warn("No scraping job exists for user {} to trigger", userId);
                throw new RuntimeException("No active scraping job found for user " + userId);
            }

        } catch (SchedulerException e) {
            log.error("Failed to trigger immediate scraping for user {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Failed to trigger job", e);
        }
    }

    /**
     * Get all scheduled jobs info
     */
    public void logScheduledJobs() {
        try {
            List<String> jobGroups = scheduler.getJobGroupNames();
            log.info("Current job groups: {}", jobGroups);

            for (String groupName : jobGroups) {
                for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals(groupName))) {
                    List<? extends Trigger> triggers = scheduler.getTriggersOfJob(jobKey);

                    log.info("Job: {} in group: {}, triggers: {}",
                            jobKey.getName(), groupName, triggers.size());
                }
            }
        } catch (SchedulerException e) {
            log.error("Failed to log scheduled jobs: {}", e.getMessage());
        }
    }

    @EventListener
    public void handleUserEmailVerified(UserEmailVerifiedEvent event) {
        Long userId = event.getUserId();
        userService.findByIdWithPreferencesAndEmails(userId).ifPresent(user -> {
            // Check if this is a test user
            boolean isTestUser = user.getEmail().matches("test_\\d+@example\\.com");

            boolean hasPreferences = (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty())
                    ||
                    (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty());
            if (hasPreferences && !hasActiveJob(userId) && (user.isEmailVerified() || isTestUser)) {
                scheduleUserScrapingJob(userId, 1); // Default interval: 1 hour
                log.info("[Event] Scheduled scraping job for user {} after email verification.", user.getEmail());
            }
        });
    }

    // Job info DTO
    public static class ScrapingJobInfo {
        private Long userId;
        private String jobName;
        private String triggerName;
        private int intervalHours;
        private LocalDateTime createdAt;
        private LocalDateTime lastExecution;
        private boolean active;
        private boolean lastExecutionSuccessful = true;

        public ScrapingJobInfo() {
        }

        public ScrapingJobInfo(Long userId, String jobName, String triggerName, int intervalHours,
                LocalDateTime createdAt, LocalDateTime lastExecution, boolean active) {
            this.userId = userId;
            this.jobName = jobName;
            this.triggerName = triggerName;
            this.intervalHours = intervalHours;
            this.createdAt = createdAt;
            this.lastExecution = lastExecution;
            this.active = active;
        }

        // Getters and setters
        public Long getUserId() {
            return userId;
        }

        public void setUserId(Long userId) {
            this.userId = userId;
        }

        public String getJobName() {
            return jobName;
        }

        public void setJobName(String jobName) {
            this.jobName = jobName;
        }

        public String getTriggerName() {
            return triggerName;
        }

        public void setTriggerName(String triggerName) {
            this.triggerName = triggerName;
        }

        public int getIntervalHours() {
            return intervalHours;
        }

        public void setIntervalHours(int intervalHours) {
            this.intervalHours = intervalHours;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
        }

        public LocalDateTime getLastExecution() {
            return lastExecution;
        }

        public void setLastExecution(LocalDateTime lastExecution) {
            this.lastExecution = lastExecution;
        }

        public boolean isActive() {
            return active;
        }

        public void setActive(boolean active) {
            this.active = active;
        }

        public boolean isLastExecutionSuccessful() {
            return lastExecutionSuccessful;
        }

        public void setLastExecutionSuccessful(boolean lastExecutionSuccessful) {
            this.lastExecutionSuccessful = lastExecutionSuccessful;
        }
    }
}