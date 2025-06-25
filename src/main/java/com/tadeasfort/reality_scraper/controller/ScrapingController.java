package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.ApartmentService;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
import com.tadeasfort.reality_scraper.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/dashboard/scraping")
@RequiredArgsConstructor
@Slf4j
public class ScrapingController {

    private final ApartmentService apartmentService;
    private final ScrapingJobService scrapingJobService;
    private final UserService userService;

    /**
     * Show scraping dashboard
     */
    @GetMapping
    public String scrapingDashboard(Model model, Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        // Get user's apartments
        Pageable pageable = PageRequest.of(page, size);
        Page<Apartment> apartments = apartmentService.findApartmentsByUserPreferences(user, pageable);

        // Get job info
        ScrapingJobService.ScrapingJobInfo jobInfo = scrapingJobService.getUserJobInfo(user.getId());

        // Get statistics
        ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatistics();

        model.addAttribute("apartments", apartments);
        model.addAttribute("jobInfo", jobInfo);
        model.addAttribute("stats", stats);
        model.addAttribute("hasActiveJob", scrapingJobService.hasActiveJob(user.getId()));

        return "dashboard/scraping/index";
    }

    /**
     * Start scraping job for user
     */
    @PostMapping("/start")
    public String startScrapingJob(Authentication authentication,
            @RequestParam(defaultValue = "6") int intervalHours,
            RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            // Check if user email is verified
            if (!user.isEmailVerified()) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Please verify your email address before starting automatic scraping. Check your inbox for the verification link.");
                return "redirect:/dashboard/scraping";
            }

            // Check if user has preferences set
            User userWithPrefs = userService.findByIdWithPreferences(user.getId())
                    .orElseThrow(() -> new RuntimeException("User not found"));

            if ((userWithPrefs.getPreferredDistricts() == null || userWithPrefs.getPreferredDistricts().isEmpty()) &&
                    (userWithPrefs.getPreferredFlatTypes() == null
                            || userWithPrefs.getPreferredFlatTypes().isEmpty())) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "Please set your preferences first before starting scraping.");
                return "redirect:/dashboard/preferences";
            }

            scrapingJobService.scheduleUserScrapingJob(user.getId(), intervalHours);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Scraping job started successfully! It will run every " + intervalHours + " hours.");

        } catch (Exception e) {
            log.error("Failed to start scraping job for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to start scraping job: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }

    /**
     * Stop scraping job for user
     */
    @PostMapping("/stop")
    public String stopScrapingJob(Authentication authentication, RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            scrapingJobService.removeUserScrapingJob(user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Scraping job stopped successfully.");

        } catch (Exception e) {
            log.error("Failed to stop scraping job for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to stop scraping job: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }

    /**
     * Pause scraping job for user
     */
    @PostMapping("/pause")
    public String pauseScrapingJob(Authentication authentication, RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            scrapingJobService.pauseUserScrapingJob(user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Scraping job paused successfully.");

        } catch (Exception e) {
            log.error("Failed to pause scraping job for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to pause scraping job: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }

    /**
     * Resume scraping job for user
     */
    @PostMapping("/resume")
    public String resumeScrapingJob(Authentication authentication, RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            scrapingJobService.resumeUserScrapingJob(user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Scraping job resumed successfully.");

        } catch (Exception e) {
            log.error("Failed to resume scraping job for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to resume scraping job: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }

    /**
     * Trigger immediate scraping
     */
    @PostMapping("/run-now")
    public String runScrapingNow(Authentication authentication, RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            scrapingJobService.triggerImmediateScraping(user.getId());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Scraping job triggered successfully. Check back in a few minutes for results.");

        } catch (Exception e) {
            log.error("Failed to trigger scraping for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to trigger scraping: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }

    /**
     * View apartment details
     */
    @GetMapping("/apartment/{id}")
    public String viewApartment(@PathVariable Long id, Model model, Authentication authentication) {

        Apartment apartment = apartmentService.findById(id)
                .orElseThrow(() -> new RuntimeException("Apartment not found"));

        model.addAttribute("apartment", apartment);

        return "dashboard/scraping/apartment-details";
    }

    /**
     * Get scraping statistics (AJAX endpoint)
     */
    @GetMapping("/stats")
    @ResponseBody
    public ApartmentService.ApartmentStatistics getScrapingStats() {
        return apartmentService.getApartmentStatistics();
    }

    /**
     * Update scraping interval
     */
    @PostMapping("/update-interval")
    public String updateScrapingInterval(Authentication authentication,
            @RequestParam int intervalHours,
            RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));

        try {
            scrapingJobService.updateUserScrapingJobInterval(user.getId(), intervalHours);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Scraping interval updated to " + intervalHours + " hours.");

        } catch (Exception e) {
            log.error("Failed to update scraping interval for user {}: {}", user.getId(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to update scraping interval: " + e.getMessage());
        }

        return "redirect:/dashboard/scraping";
    }
}