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
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        log.info("Checking existing scraping jobs on application startup...");
        try {
            // Get all existing job keys from Quartz scheduler
            Set<JobKey> existingJobKeys = scheduler.getJobKeys(GroupMatcher.jobGroupEquals(JOB_GROUP));
            Map<Long, JobKey> userJobMap = new HashMap<>();

            // Map job keys to user IDs
            for (JobKey jobKey : existingJobKeys) {
                String jobName = jobKey.getName();
                if (jobName.startsWith("user-scraping-")) {
                    try {
                        Long userId = Long.parseLong(jobName.substring("user-scraping-".length()));
                        userJobMap.put(userId, jobKey);
                        log.debug("Found existing job for user ID: {}", userId);
                    } catch (NumberFormatException e) {
                        log.warn("Invalid job name format: {}", jobName);
                    }
                }
            }

            log.info("Found {} existing jobs in Quartz scheduler", userJobMap.size());

            // Find users with preferences who should have jobs
            List<com.tadeasfort.reality_scraper.model.User> usersWithPreferences = userService
                    .findUsersWithPreferences();
            log.info("Found {} users with preferences", usersWithPreferences.size());

            int jobsCreated = 0;
            for (com.tadeasfort.reality_scraper.model.User user : usersWithPreferences) {
                // Only create jobs for email-verified users with premium access
                if (user.isEmailVerified() && user.canAccessPremiumFeatures()) {
                    Long userId = user.getId();

                    // Check if job already exists in Quartz
                    if (!userJobMap.containsKey(userId)) {
                        scheduleUserScrapingJob(userId, 1); // Default 1 hour
                        jobsCreated++;
                        log.info("Created scraping job for user: {} ({})", user.getEmail(), userId);
                    } else {
                        // Job exists, retrieve and update Redis info if needed
                        JobKey jobKey = userJobMap.get(userId);
                        updateJobInfoFromQuartz(userId, jobKey);
                        log.debug("Job already exists for user {} - keeping existing schedule", userId);
                    }
                } else if (!user.isEmailVerified()) {
                    log.debug("User {} has preferences but email not verified - skipping job creation",
                            user.getEmail());
                } else if (!user.canAccessPremiumFeatures()) {
                    log.debug("User {} has no premium access - skipping job creation", user.getEmail());
                }
            }

            log.info("Completed initialization of scraping jobs. Created {} new jobs.", jobsCreated);
            logScheduledJobs(); // Log current job status
        } catch (Exception e) {
            log.error("Failed to initialize scraping jobs: {}", e.getMessage(), e);
        }
    }

    /**
     * Update job info in Redis from Quartz scheduler
     */
    private void updateJobInfoFromQuartz(Long userId, JobKey jobKey) {
        try {
            String redisKey = REDIS_KEY_PREFIX + userId;
            ScrapingJobInfo existingInfo = (ScrapingJobInfo) redisTemplate.opsForValue().get(redisKey);

            // If Redis has no info, create it from Quartz
            if (existingInfo == null) {
                List<? extends Trigger> triggers = scheduler.getTriggersOfJob(jobKey);
                if (!triggers.isEmpty()) {
                    Trigger trigger = triggers.get(0);
                    String triggerName = trigger.getKey().getName();

                    // Calculate interval hours
                    int intervalHours = 1; // Default
                    if (trigger instanceof SimpleTrigger) {
                        SimpleTrigger simpleTrigger = (SimpleTrigger) trigger;
                        long intervalMs = simpleTrigger.getRepeatInterval();
                        intervalHours = (int) (intervalMs / (1000 * 60 * 60)); // Convert to hours
                    }

                    // Get next fire time
                    Date nextFireTime = trigger.getNextFireTime();
                    LocalDateTime lastExecution = null;

                    // If next fire time is very soon (within 5 minutes), job probably ran recently
                    // This is an approximation since we don't have the exact last execution time
                    if (nextFireTime != null) {
                        long timeUntilNextFire = nextFireTime.getTime() - System.currentTimeMillis();
                        if (timeUntilNextFire < 300000) { // 5 minutes in milliseconds
                            // Approximate last execution as interval time ago
                            lastExecution = LocalDateTime.now().minusHours(intervalHours);
                        }
                    }

                    // Check if job is paused
                    boolean isActive = true;
                    try {
                        Set<String> pausedTriggerGroups = scheduler.getPausedTriggerGroups();
                        TriggerKey triggerKey = trigger.getKey();
                        isActive = !pausedTriggerGroups.contains(triggerKey.getGroup());
                    } catch (Exception e) {
                        log.debug("Could not check if job is paused: {}", e.getMessage());
                    }

                    ScrapingJobInfo jobInfo = new ScrapingJobInfo(
                            userId,
                            jobKey.getName(),
                            triggerName,
                            intervalHours,
                            LocalDateTime.now(), // We don't know the real creation time
                            lastExecution,
                            isActive);

                    redisTemplate.opsForValue().set(redisKey, jobInfo);
                    log.info("Created job info in Redis for existing job: user={}, interval={}h",
                            userId, intervalHours);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to update job info from Quartz for user {}: {}", userId, e.getMessage());
        }
    }

    /**
     * Get the next scheduled execution time for a job
     */
    public LocalDateTime getNextExecutionTime(Long userId) {
        try {
            String jobName = "user-scraping-" + userId;
            JobKey jobKey = new JobKey(jobName, JOB_GROUP);

            if (scheduler.checkExists(jobKey)) {
                List<? extends Trigger> triggers = scheduler.getTriggersOfJob(jobKey);
                if (!triggers.isEmpty()) {
                    Date nextFireTime = triggers.get(0).getNextFireTime();
                    if (nextFireTime != null) {
                        return LocalDateTime.ofInstant(nextFireTime.toInstant(), java.time.ZoneId.systemDefault());
                    }
                }
            }
            return null;
        } catch (SchedulerException e) {
            log.error("Error getting next execution time for user {}: {}", userId, e.getMessage());
            return null;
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
                    .storeDurably() // Make job durable so it persists even when no triggers
                    .build();

            // Create trigger - run every intervalHours
            // Use MISFIRE_INSTRUCTION_RESCHEDULE_NEXT_WITH_REMAINING_COUNT to prevent
            // immediate execution on restart
            Trigger trigger = TriggerBuilder.newTrigger()
                    .withIdentity(triggerName, TRIGGER_GROUP)
                    .startNow()
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                            .withIntervalInHours(intervalHours)
                            .repeatForever()
                            .withMisfireHandlingInstructionNextWithRemainingCount())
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

                // Set next execution time
                LocalDateTime nextExecution = getNextExecutionTime(userId);
                if (nextExecution != null) {
                    jobInfo.setNextExecution(nextExecution);
                }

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
                // Update next execution time from Quartz
                LocalDateTime nextExecution = getNextExecutionTime(userId);
                if (nextExecution != null) {
                    jobInfo.setNextExecution(nextExecution);
                }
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
                LocalDateTime nextExecution = null;
                try {
                    TriggerKey triggerKey = new TriggerKey(triggerName, TRIGGER_GROUP);
                    Trigger trigger = scheduler.getTrigger(triggerKey);
                    if (trigger instanceof SimpleTrigger) {
                        SimpleTrigger simpleTrigger = (SimpleTrigger) trigger;
                        long intervalMs = simpleTrigger.getRepeatInterval();
                        intervalHours = (int) (intervalMs / (1000 * 60 * 60)); // Convert to hours
                    }

                    // Get next fire time
                    Date nextFireTime = trigger.getNextFireTime();
                    if (nextFireTime != null) {
                        nextExecution = LocalDateTime.ofInstant(nextFireTime.toInstant(),
                                java.time.ZoneId.systemDefault());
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

                // Set next execution time if available
                fallbackInfo.setNextExecution(nextExecution);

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
            boolean hasPreferences = (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty())
                    ||
                    (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty());
            if (hasPreferences && !hasActiveJob(userId)) {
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
        private LocalDateTime nextExecution;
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

        public LocalDateTime getNextExecution() {
            return nextExecution;
        }

        public void setNextExecution(LocalDateTime nextExecution) {
            this.nextExecution = nextExecution;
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