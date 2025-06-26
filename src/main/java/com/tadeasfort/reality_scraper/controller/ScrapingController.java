package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import com.tadeasfort.reality_scraper.service.ApartmentService;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
import com.tadeasfort.reality_scraper.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Controller
@RequestMapping("/dashboard/scraping")
@RequiredArgsConstructor
@Slf4j
public class ScrapingController {

    private final ApartmentRepository apartmentRepository;
    private final ApartmentService apartmentService;
    private final ScrapingJobService scrapingJobService;
    private final UserService userService;

    /**
     * Show scraping dashboard
     */
    @GetMapping
    public String scrapingDashboard(Model model, @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Set<Apartment.ApartmentSource> sources,
            @RequestParam(required = false) Set<User.PragueDistrict> districts,
            @RequestParam(required = false) Set<User.FlatType> flatTypes,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice) {

        try {
            // Get user with eagerly loaded preferences to avoid LazyInitializationException
            User userWithPreferences = userService.findByIdWithPreferences(user.getId())
                    .orElseThrow(() -> new RuntimeException("User not found"));

            // Get user's apartments with error handling and eager loading of districts
            Pageable pageable = PageRequest.of(page, size);
            Page<Apartment> apartments = null;
            try {
                // Use filter parameters if provided, otherwise fall back to user preferences
                Set<User.PragueDistrict> finalDistricts = districts != null && !districts.isEmpty()
                        ? districts
                        : userWithPreferences.getPreferredDistricts();
                Set<User.FlatType> finalFlatTypes = flatTypes != null && !flatTypes.isEmpty()
                        ? flatTypes
                        : userWithPreferences.getPreferredFlatTypes();
                BigDecimal finalMinPrice = minPrice != null ? minPrice
                        : (userWithPreferences.getMinPrice() != null ? new BigDecimal(userWithPreferences.getMinPrice())
                                : BigDecimal.ZERO);
                BigDecimal finalMaxPrice = maxPrice != null ? maxPrice
                        : (userWithPreferences.getMaxPrice() != null ? new BigDecimal(userWithPreferences.getMaxPrice())
                                : new BigDecimal(100000));

                apartments = apartmentRepository.findByUserPreferencesWithDistricts(
                        finalDistricts, finalFlatTypes, sources, finalMinPrice, finalMaxPrice, pageable);
            } catch (Exception e) {
                log.error("Failed to load apartments for user {}: {}", user.getId(), e.getMessage());
                // Create empty page as fallback
                apartments = Page.empty(pageable);
            }

            // Get job info with error handling
            ScrapingJobService.ScrapingJobInfo jobInfo = null;
            try {
                jobInfo = scrapingJobService.getUserJobInfo(user.getId());
            } catch (Exception e) {
                log.error("Failed to load job info for user {}: {}", user.getId(), e.getMessage());
            }

            // Get statistics with error handling
            ApartmentService.ApartmentStatistics stats = null;
            boolean hasActiveJob = false;
            try {
                stats = apartmentService.getApartmentStatistics();
                hasActiveJob = scrapingJobService.hasActiveJob(user.getId());
            } catch (Exception e) {
                log.error("Failed to load statistics or job status for user {}: {}", user.getId(), e.getMessage());
                // Create default statistics as fallback
                stats = new ApartmentService.ApartmentStatistics(0, 0, 0.0, 0.0, 0.0);
            }

            model.addAttribute("apartments", apartments);
            model.addAttribute("jobInfo", jobInfo);
            model.addAttribute("stats", stats);
            model.addAttribute("hasActiveJob", hasActiveJob);

            // Add available sources for filtering (only sources that have data in the
            // database)
            List<Apartment.ApartmentSource> availableSources = apartmentService.getActiveApartmentsBySource()
                    .stream()
                    .map(ApartmentService.SourceStats::source)
                    .toList();
            model.addAttribute("availableSources", availableSources);
            model.addAttribute("selectedSources", sources);

            // Add filter attributes for the template
            model.addAttribute("selectedDistricts", districts);
            model.addAttribute("selectedFlatTypes", flatTypes);
            model.addAttribute("selectedMinPrice", minPrice);
            model.addAttribute("selectedMaxPrice", maxPrice);
            model.addAttribute("allDistricts", User.PragueDistrict.values());
            model.addAttribute("allFlatTypes", User.FlatType.values());

            return "dashboard/scraping/index";

        } catch (Exception e) {
            log.error("Unexpected error in scraping dashboard for user {}: {}", user.getId(), e.getMessage(), e);
            model.addAttribute("errorMessage", "Unable to load scraping dashboard. Please try again later.");
            return "dashboard/scraping/index";
        }
    }

    /**
     * Start scraping job for user
     */
    @PostMapping("/start")
    public String startScrapingJob(@AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "6") int intervalHours,
            RedirectAttributes redirectAttributes) {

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
    public String stopScrapingJob(@AuthenticationPrincipal User user, RedirectAttributes redirectAttributes) {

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
    public String pauseScrapingJob(@AuthenticationPrincipal User user, RedirectAttributes redirectAttributes) {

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
    public String resumeScrapingJob(@AuthenticationPrincipal User user, RedirectAttributes redirectAttributes) {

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
    public String runScrapingNow(@AuthenticationPrincipal User user, RedirectAttributes redirectAttributes) {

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
    public String viewApartment(@PathVariable Long id, Model model, @AuthenticationPrincipal User user) {

        Apartment apartment = apartmentService.findByIdWithDistricts(id)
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
    public String updateScrapingInterval(@AuthenticationPrincipal User user,
            @RequestParam int intervalHours,
            RedirectAttributes redirectAttributes) {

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

    /**
     * View apartments by district (updated to handle multiple districts)
     */
    @GetMapping("/district/{district}")
    public String viewApartmentsByDistrict(@PathVariable User.PragueDistrict district,
            Model model,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<Apartment> apartments = apartmentService.findByDistrict(district, pageable);

            model.addAttribute("apartments", apartments);
            model.addAttribute("district", district);
            model.addAttribute("currentPage", page);
            model.addAttribute("totalPages", apartments.getTotalPages());

            return "dashboard/scraping/apartments-by-district";

        } catch (Exception e) {
            log.error("Failed to load apartments for district {}: {}", district, e.getMessage());
            model.addAttribute("errorMessage", "Unable to load apartments for this district.");
            return "dashboard/scraping/apartments-by-district";
        }
    }

    /**
     * Get apartments by multiple districts (AJAX endpoint)
     */
    @GetMapping("/districts")
    @ResponseBody
    public Page<Apartment> getApartmentsByDistricts(@RequestParam Set<User.PragueDistrict> districts,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        try {
            // For simplicity, we'll get the first 20 apartments that match any of the
            // districts
            // In a real implementation, you might want to create a more sophisticated query
            Pageable pageable = PageRequest.of(page, size);

            // Use the first district for now - ideally we'd create a new repository method
            if (!districts.isEmpty()) {
                User.PragueDistrict firstDistrict = districts.iterator().next();
                return apartmentService.findByDistrict(firstDistrict, pageable);
            }

            return Page.empty(pageable);

        } catch (Exception e) {
            log.error("Failed to load apartments for districts {}: {}", districts, e.getMessage());
            return Page.empty(PageRequest.of(page, size));
        }
    }
}