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
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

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
    public String scrapingDashboard(Model model, @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Set<Apartment.ApartmentSource> sources,
            @RequestParam(required = false) Set<User.PragueDistrict> districts,
            @RequestParam(required = false) Set<User.FlatType> flatTypes,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate toDate) {

        try {
            // Get user with preferences for filtering
            User userWithPrefs = userService.findByIdWithPreferencesAndEmails(user.getId())
                    .orElse(user);

            // Get job info
            ScrapingJobService.ScrapingJobInfo jobInfo = scrapingJobService.getUserJobInfo(user.getId());
            boolean hasActiveJob = scrapingJobService.hasActiveJob(user.getId());

            // Set default date range if not specified
            if (fromDate == null && toDate == null && jobInfo != null && jobInfo.getLastExecution() != null) {
                // Default to last run
                fromDate = jobInfo.getLastExecution().toLocalDate();
                toDate = LocalDate.now();
            } else if (fromDate == null && toDate == null) {
                // Default to last week if no last run
                fromDate = LocalDate.now().minusWeeks(1);
                toDate = LocalDate.now();
            }

            // Apply user's default filters if no specific filters are provided
            if (districts == null || districts.isEmpty()) {
                districts = userWithPrefs.getPreferredDistricts();
            }
            if (flatTypes == null || flatTypes.isEmpty()) {
                flatTypes = userWithPrefs.getPreferredFlatTypes();
            }
            if (minPrice == null && userWithPrefs.getMinPrice() != null) {
                minPrice = BigDecimal.valueOf(userWithPrefs.getMinPrice());
            }
            if (maxPrice == null && userWithPrefs.getMaxPrice() != null) {
                maxPrice = BigDecimal.valueOf(userWithPrefs.getMaxPrice());
            }

            // Set reasonable defaults for price range if still null
            if (minPrice == null) {
                minPrice = BigDecimal.ZERO;
            }
            if (maxPrice == null) {
                maxPrice = BigDecimal.valueOf(100000); // 100k CZK
            }

            // Get apartments with filtering
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
            Page<Apartment> apartments = apartmentService
                    .findApartmentsByUserPreferencesWithDistrictsAndSourcesAndDateRange(
                            userWithPrefs, sources, districts, flatTypes, minPrice, maxPrice, fromDate, toDate,
                            pageable);

            // Get all available values for filters
            List<Apartment.ApartmentSource> availableSources = Arrays.asList(Apartment.ApartmentSource.values());
            List<User.PragueDistrict> allDistricts = Arrays.asList(User.PragueDistrict.values());
            List<User.FlatType> allFlatTypes = Arrays.asList(User.FlatType.values());

            // Get statistics
            ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatistics();

            // Add attributes to model
            model.addAttribute("user", userWithPrefs);
            model.addAttribute("jobInfo", jobInfo);
            model.addAttribute("hasActiveJob", hasActiveJob);
            model.addAttribute("apartments", apartments);
            model.addAttribute("stats", stats);

            // Filter options
            model.addAttribute("availableSources", availableSources);
            model.addAttribute("allDistricts", allDistricts);
            model.addAttribute("allFlatTypes", allFlatTypes);

            // Selected filters
            model.addAttribute("selectedSources", sources);
            model.addAttribute("selectedDistricts", districts);
            model.addAttribute("selectedFlatTypes", flatTypes);
            model.addAttribute("selectedMinPrice", minPrice);
            model.addAttribute("selectedMaxPrice", maxPrice);
            model.addAttribute("selectedFromDate", fromDate);
            model.addAttribute("selectedToDate", toDate);

            return "dashboard/scraping/index";

        } catch (Exception e) {
            log.error("Error loading scraping dashboard for user {}: {}", user.getId(), e.getMessage(), e);

            // For SQL parameter errors, provide a more specific message
            if (e.getMessage().contains("could not determine data type of parameter")) {
                model.addAttribute("errorMessage",
                        "Database query error. Please try refreshing the page or contact support if the issue persists.");
            } else {
                model.addAttribute("errorMessage", "Unable to load scraping dashboard. Please try again.");
            }

            // Provide minimal model attributes so the page can still render
            model.addAttribute("user", user);
            model.addAttribute("jobInfo", null);
            model.addAttribute("hasActiveJob", false);
            model.addAttribute("apartments", Page.empty(PageRequest.of(0, 20)));
            model.addAttribute("stats", new ApartmentService.ApartmentStatistics(0, 0, 0.0, 0.0, 0.0));

            // Filter options for empty state
            model.addAttribute("availableSources", Arrays.asList(Apartment.ApartmentSource.values()));
            model.addAttribute("allDistricts", Arrays.asList(User.PragueDistrict.values()));
            model.addAttribute("allFlatTypes", Arrays.asList(User.FlatType.values()));

            // Empty selected filters
            model.addAttribute("selectedSources", null);
            model.addAttribute("selectedDistricts", null);
            model.addAttribute("selectedFlatTypes", null);
            model.addAttribute("selectedMinPrice", BigDecimal.ZERO);
            model.addAttribute("selectedMaxPrice", BigDecimal.valueOf(100000));
            model.addAttribute("selectedFromDate", LocalDate.now().minusWeeks(1));
            model.addAttribute("selectedToDate", LocalDate.now());

            return "dashboard/scraping/index";
        }
    }

    /**
     * Start scraping job for user
     */
    @PostMapping("/start")
    public String startScrapingJob(@AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int intervalHours,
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