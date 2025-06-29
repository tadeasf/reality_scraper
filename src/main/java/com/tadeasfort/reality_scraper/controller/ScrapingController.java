package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.ApartmentService;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
import com.tadeasfort.reality_scraper.service.UserService;
import com.tadeasfort.reality_scraper.util.SubdistrictMapping;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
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
    private final MessageSource messageSource;

    /**
     * Show scraping dashboard
     */
    @GetMapping
    @Transactional(readOnly = true)
    public String scrapingDashboard(Model model, @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Set<Apartment.ApartmentSource> sources,
            @RequestParam(required = false) Set<User.PragueDistrict> districts,
            @RequestParam(required = false) Set<String> subdistricts,
            @RequestParam(required = false) Set<User.FlatType> flatTypes,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate toDate,
            // New amenity filters
            @RequestParam(required = false) Boolean hasElevator,
            @RequestParam(required = false) Boolean hasParking,
            @RequestParam(required = false) Boolean hasCellar,
            @RequestParam(required = false) Boolean hasBalcony,
            @RequestParam(required = false) Boolean hasTerrace,
            @RequestParam(required = false) Boolean hasGarden,
            @RequestParam(required = false) Boolean isFurnished,
            // New building and financial filters
            @RequestParam(required = false) Set<String> energyClasses,
            @RequestParam(required = false) Integer minFloor,
            @RequestParam(required = false) Integer maxFloor,
            @RequestParam(required = false) Integer minYearBuilt,
            @RequestParam(required = false) Integer maxYearBuilt,
            @RequestParam(required = false) BigDecimal maxUtilityFees,
            @RequestParam(required = false) BigDecimal maxSecurityDeposit) {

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
            // If no sources specified, default to all available sources
            if (sources == null || sources.isEmpty()) {
                sources = Set.of(
                        Apartment.ApartmentSource.SREALITY,
                        Apartment.ApartmentSource.BEZREALITKY,
                        Apartment.ApartmentSource.EREALITY,
                        Apartment.ApartmentSource.REALITYIDNES,
                        Apartment.ApartmentSource.BYTY_CZ);
            }
            if (minPrice == null && userWithPrefs.getMinPrice() != null) {
                minPrice = BigDecimal.valueOf(userWithPrefs.getMinPrice());
            }
            if (maxPrice == null && userWithPrefs.getMaxPrice() != null) {
                maxPrice = BigDecimal.valueOf(userWithPrefs.getMaxPrice());
            }

            // Apply user's amenity preferences if not specified
            if (hasElevator == null && userWithPrefs.getRequiresElevator() != null
                    && userWithPrefs.getRequiresElevator()) {
                hasElevator = true;
            }
            if (hasParking == null && userWithPrefs.getRequiresParking() != null
                    && userWithPrefs.getRequiresParking()) {
                hasParking = true;
            }
            if (hasCellar == null && userWithPrefs.getRequiresCellar() != null && userWithPrefs.getRequiresCellar()) {
                hasCellar = true;
            }
            if (hasBalcony == null && userWithPrefs.getRequiresBalcony() != null
                    && userWithPrefs.getRequiresBalcony()) {
                hasBalcony = true;
            }
            if (hasTerrace == null && userWithPrefs.getRequiresTerrace() != null
                    && userWithPrefs.getRequiresTerrace()) {
                hasTerrace = true;
            }
            if (hasGarden == null && userWithPrefs.getRequiresGarden() != null && userWithPrefs.getRequiresGarden()) {
                hasGarden = true;
            }
            if (isFurnished == null && userWithPrefs.getRequiresFurnished() != null
                    && userWithPrefs.getRequiresFurnished()) {
                isFurnished = true;
            }

            // Apply user's building and financial preferences if not specified
            if (energyClasses == null || energyClasses.isEmpty()) {
                energyClasses = userWithPrefs.getPreferredEnergyClasses();
            }
            if (minFloor == null && userWithPrefs.getMinFloor() != null) {
                minFloor = userWithPrefs.getMinFloor();
            }
            if (maxFloor == null && userWithPrefs.getMaxFloor() != null) {
                maxFloor = userWithPrefs.getMaxFloor();
            }
            if (minYearBuilt == null && userWithPrefs.getMinYearBuilt() != null) {
                minYearBuilt = userWithPrefs.getMinYearBuilt();
            }
            if (maxYearBuilt == null && userWithPrefs.getMaxYearBuilt() != null) {
                maxYearBuilt = userWithPrefs.getMaxYearBuilt();
            }
            if (maxUtilityFees == null && userWithPrefs.getMaxUtilityFees() != null) {
                maxUtilityFees = BigDecimal.valueOf(userWithPrefs.getMaxUtilityFees());
            }
            if (maxSecurityDeposit == null && userWithPrefs.getMaxSecurityDeposit() != null) {
                maxSecurityDeposit = BigDecimal.valueOf(userWithPrefs.getMaxSecurityDeposit());
            }

            // Set reasonable defaults for price range if still null
            if (minPrice == null) {
                minPrice = BigDecimal.ZERO;
            }
            if (maxPrice == null) {
                maxPrice = BigDecimal.valueOf(100000); // 100k CZK
            }

            // Get apartments with enhanced filtering
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
            Page<Apartment> apartments = apartmentService
                    .findApartmentsByAdvancedFilters(
                            userWithPrefs, sources, districts, subdistricts, flatTypes, minPrice, maxPrice, fromDate,
                            toDate,
                            hasElevator, hasParking, hasCellar, hasBalcony, hasTerrace, hasGarden, isFurnished,
                            energyClasses, minFloor, maxFloor, minYearBuilt, maxYearBuilt,
                            maxUtilityFees, maxSecurityDeposit, pageable);

            // Get all available values for filters - only include sources we have scrapers
            // for
            List<Apartment.ApartmentSource> availableSources = Arrays.asList(
                    Apartment.ApartmentSource.SREALITY,
                    Apartment.ApartmentSource.BEZREALITKY,
                    Apartment.ApartmentSource.EREALITY,
                    Apartment.ApartmentSource.REALITYIDNES,
                    Apartment.ApartmentSource.BYTY_CZ);
            List<User.PragueDistrict> allDistricts = Arrays.asList(User.PragueDistrict.values());
            List<User.FlatType> allFlatTypes = Arrays.asList(User.FlatType.values());
            List<String> allSubdistricts = SubdistrictMapping.getSubdistrictMapping().keySet().stream().sorted()
                    .toList();

            // Get statistics
            ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatistics();

            // Check if user has valid preferences
            boolean hasPreferences = (userWithPrefs.getPreferredFlatTypes() != null
                    && !userWithPrefs.getPreferredFlatTypes().isEmpty()) ||
                    (userWithPrefs.getPreferredDistricts() != null && !userWithPrefs.getPreferredDistricts().isEmpty());

            // Add attributes to model
            model.addAttribute("user", userWithPrefs);
            model.addAttribute("hasCookieConsent", userWithPrefs.hasCookieConsent());
            model.addAttribute("hasPreferences", hasPreferences);
            model.addAttribute("jobInfo", jobInfo);
            model.addAttribute("hasActiveJob", hasActiveJob);
            model.addAttribute("apartments", apartments);
            model.addAttribute("stats", stats);

            // Filter options
            model.addAttribute("availableSources", availableSources);
            model.addAttribute("allDistricts", allDistricts);
            model.addAttribute("allFlatTypes", allFlatTypes);
            model.addAttribute("allSubdistricts", allSubdistricts);

            // Selected filters
            model.addAttribute("selectedSources", sources);
            model.addAttribute("selectedDistricts", districts);
            model.addAttribute("selectedSubdistricts", subdistricts);
            model.addAttribute("selectedFlatTypes", flatTypes);
            model.addAttribute("selectedMinPrice", minPrice);
            model.addAttribute("selectedMaxPrice", maxPrice);
            model.addAttribute("selectedFromDate", fromDate);
            model.addAttribute("selectedToDate", toDate);

            // Add new filter attributes
            model.addAttribute("selectedHasElevator", hasElevator);
            model.addAttribute("selectedHasParking", hasParking);
            model.addAttribute("selectedHasCellar", hasCellar);
            model.addAttribute("selectedHasBalcony", hasBalcony);
            model.addAttribute("selectedHasTerrace", hasTerrace);
            model.addAttribute("selectedHasGarden", hasGarden);
            model.addAttribute("selectedIsFurnished", isFurnished);
            model.addAttribute("selectedEnergyClasses", energyClasses);
            model.addAttribute("selectedMinFloor", minFloor);
            model.addAttribute("selectedMaxFloor", maxFloor);
            model.addAttribute("selectedMinYearBuilt", minYearBuilt);
            model.addAttribute("selectedMaxYearBuilt", maxYearBuilt);
            model.addAttribute("selectedMaxUtilityFees", maxUtilityFees);
            model.addAttribute("selectedMaxSecurityDeposit", maxSecurityDeposit);

            return "dashboard/scraping/index";

        } catch (Exception e) {
            log.error("Error loading scraping dashboard for user {}: {}", user.getId(), e.getMessage(), e);
            model.addAttribute("error", "Failed to load scraping dashboard: " + e.getMessage());
            return "dashboard/scraping/index";
        }
    }

    /**
     * Start scraping job for user
     */
    @PostMapping("/start")
    @Transactional(readOnly = true)
    public String startScrapingJob(@AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int intervalHours,
            RedirectAttributes redirectAttributes) {

        try {
            // Check if user email is verified
            if (!user.isEmailVerified()) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        messageSource.getMessage("subscription.error.email.not.verified", null,
                                LocaleContextHolder.getLocale()));
                return "redirect:/dashboard/scraping";
            }

            // Check if user has active subscription or trial
            if (!user.canAccessPremiumFeatures()) {
                redirectAttributes.addFlashAttribute("errorMessage",
                        messageSource.getMessage("subscription.error.premium.required", null,
                                LocaleContextHolder.getLocale()));
                return "redirect:/dashboard";
            }

            // Allow starting scraping even without specific preferences - will scrape all
            // apartments

            scrapingJobService.scheduleUserScrapingJob(user.getId(), intervalHours);
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("subscription.success.job.started", new Object[] { intervalHours },
                            LocaleContextHolder.getLocale()));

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
            redirectAttributes.addFlashAttribute("successMessage",
                    messageSource.getMessage("subscription.success.job.stopped", null,
                            LocaleContextHolder.getLocale()));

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
        model.addAttribute("hasCookieConsent", user.hasCookieConsent());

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
                    messageSource.getMessage("subscription.success.interval.updated", new Object[] { intervalHours },
                            LocaleContextHolder.getLocale()));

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