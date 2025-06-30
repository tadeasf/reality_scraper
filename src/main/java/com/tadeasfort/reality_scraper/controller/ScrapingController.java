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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.HashSet;

@Controller
@RequestMapping("/dashboard/scraping")
@RequiredArgsConstructor
@Slf4j
public class ScrapingController {

    private final ApartmentService apartmentService;
    private final ScrapingJobService scrapingJobService;
    private final MessageSource messageSource;
    private final UserService userService;
    // Available sources (only those with implemented scrapers)
    private static final Set<Apartment.ApartmentSource> AVAILABLE_SOURCES = Set.of(
            Apartment.ApartmentSource.SREALITY,
            Apartment.ApartmentSource.BEZREALITKY,
            Apartment.ApartmentSource.EREALITY,
            Apartment.ApartmentSource.REALITYIDNES,
            Apartment.ApartmentSource.BYTY_CZ);

    /**
     * Show scraping dashboard
     */
    @GetMapping
    @Transactional(readOnly = true)
    public String scrapingDashboard(Model model, @AuthenticationPrincipal User authenticatedUser,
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

        // Check if user is null (might happen if session expired)
        if (authenticatedUser == null) {
            model.addAttribute("errorMessage",
                    messageSource.getMessage("error.session.expired", null,
                            "Your session has expired. Please log in again.", LocaleContextHolder.getLocale()));
            return "redirect:/auth/login";
        }

        try {
            // Fetch user with eagerly loaded preferences to avoid
            // LazyInitializationException
            User user = userService.findByIdWithPreferences(authenticatedUser.getId())
                    .orElse(authenticatedUser);

            // Check if the user has any preferences
            boolean hasPreferences = (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty())
                    || (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty());

            // Convert Integer values to BigDecimal if needed
            if (maxUtilityFees == null && user.getMaxUtilityFees() != null) {
                maxUtilityFees = new BigDecimal(user.getMaxUtilityFees());
            }
            if (maxSecurityDeposit == null && user.getMaxSecurityDeposit() != null) {
                maxSecurityDeposit = new BigDecimal(user.getMaxSecurityDeposit());
            }

            // Get statistics - use user-specific statistics if user has preferences
            ApartmentService.ApartmentStatistics stats;
            if (hasPreferences) {
                // Use advanced filtering for statistics to match the displayed apartments
                stats = apartmentService.getApartmentStatisticsForUser(
                        user,
                        hasElevator, hasParking, hasCellar,
                        hasBalcony, hasTerrace, hasGarden, isFurnished,
                        energyClasses, minFloor, maxFloor,
                        minYearBuilt, maxYearBuilt, maxUtilityFees,
                        maxSecurityDeposit);
            } else {
                // No preferences, show global statistics
                stats = apartmentService.getApartmentStatistics();
            }

            // Add authentication status variables to prevent template errors
            boolean isAuthenticated = user != null;
            boolean isEmailVerified = user != null && user.isEmailVerified();

            // Check if user has active job
            boolean hasActiveJob = scrapingJobService.hasActiveJob(user.getId());

            // Get job info
            ScrapingJobService.ScrapingJobInfo jobInfo = scrapingJobService.getUserJobInfo(user.getId());

            // Apply default filters based on user preferences if no filters are explicitly
            // set
            boolean hasExplicitFilters = sources != null || districts != null || subdistricts != null ||
                    flatTypes != null || minPrice != null || maxPrice != null ||
                    fromDate != null || toDate != null || hasElevator != null ||
                    hasParking != null || hasCellar != null || hasBalcony != null ||
                    hasTerrace != null || hasGarden != null || isFurnished != null ||
                    energyClasses != null || minFloor != null || maxFloor != null ||
                    minYearBuilt != null || maxYearBuilt != null || maxUtilityFees != null ||
                    maxSecurityDeposit != null;

            if (!hasExplicitFilters && hasPreferences) {
                // Set default filters based on user preferences
                if (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty()) {
                    districts = user.getPreferredDistricts();
                }
                if (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty()) {
                    flatTypes = user.getPreferredFlatTypes();
                }
                if (user.getMinPrice() != null) {
                    minPrice = BigDecimal.valueOf(user.getMinPrice());
                }
                if (user.getMaxPrice() != null) {
                    maxPrice = BigDecimal.valueOf(user.getMaxPrice());
                }

                // Set default time range to last run if available
                if (jobInfo != null && jobInfo.getLastExecution() != null) {
                    fromDate = jobInfo.getLastExecution().toLocalDate();
                    toDate = LocalDate.now();
                } else {
                    // If no last run, show last week
                    fromDate = LocalDate.now().minusWeeks(1);
                    toDate = LocalDate.now();
                }

                // Apply user's amenity preferences
                if (user.getRequiresElevator() != null && user.getRequiresElevator()) {
                    hasElevator = true;
                }
                if (user.getRequiresParking() != null && user.getRequiresParking()) {
                    hasParking = true;
                }
                if (user.getRequiresCellar() != null && user.getRequiresCellar()) {
                    hasCellar = true;
                }
                if (user.getRequiresBalcony() != null && user.getRequiresBalcony()) {
                    hasBalcony = true;
                }
                if (user.getRequiresTerrace() != null && user.getRequiresTerrace()) {
                    hasTerrace = true;
                }
                if (user.getRequiresGarden() != null && user.getRequiresGarden()) {
                    hasGarden = true;
                }
                if (user.getRequiresFurnished() != null && user.getRequiresFurnished()) {
                    isFurnished = true;
                }

                // Apply user's building preferences
                if (user.getMinFloor() != null) {
                    minFloor = user.getMinFloor();
                }
                if (user.getMaxFloor() != null) {
                    maxFloor = user.getMaxFloor();
                }
                if (user.getMinYearBuilt() != null) {
                    minYearBuilt = user.getMinYearBuilt();
                }
                if (user.getMaxYearBuilt() != null) {
                    maxYearBuilt = user.getMaxYearBuilt();
                }
                if (user.getMaxUtilityFees() != null) {
                    maxUtilityFees = BigDecimal.valueOf(user.getMaxUtilityFees());
                }
                if (user.getMaxSecurityDeposit() != null) {
                    maxSecurityDeposit = BigDecimal.valueOf(user.getMaxSecurityDeposit());
                }

                // Apply user's energy class preferences
                if (user.getPreferredEnergyClasses() != null && !user.getPreferredEnergyClasses().isEmpty()) {
                    energyClasses = new HashSet<>(user.getPreferredEnergyClasses());
                }

                // Set default sources to available ones
                sources = AVAILABLE_SOURCES;
            }

            // Filter out non-existent sources if any were provided
            if (sources != null) {
                sources = sources.stream()
                        .filter(AVAILABLE_SOURCES::contains)
                        .collect(Collectors.toSet());
            }

            // Set up pagination
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

            // Apply filters
            Page<Apartment> apartments = null;

            // First check if we're filtering by subdistricts
            if (subdistricts != null && !subdistricts.isEmpty()) {
                // Use the first subdistrict for now - we could enhance this later to search for
                // multiple
                String subdistrict = subdistricts.iterator().next();
                apartments = apartmentService.findBySubdistrictWithFilters(
                        subdistrict,
                        flatTypes,
                        sources,
                        minPrice,
                        maxPrice,
                        pageable);
            }
            // Otherwise use advanced filters that preserve all user selections
            else {
                apartments = apartmentService.findApartmentsByAdvancedUserPreferences(
                        user,
                        sources,
                        districts,
                        flatTypes,
                        minPrice,
                        maxPrice,
                        fromDate,
                        toDate,
                        pageable);
            }

            // Apply post-filtering for amenities and other filters
            // Create final variables for lambda expressions
            final Boolean finalHasElevator = hasElevator;
            final Boolean finalHasParking = hasParking;
            final Boolean finalHasCellar = hasCellar;
            final Boolean finalHasBalcony = hasBalcony;
            final Boolean finalHasTerrace = hasTerrace;
            final Boolean finalHasGarden = hasGarden;
            final Boolean finalIsFurnished = isFurnished;
            final Set<String> finalEnergyClasses = energyClasses;
            final Integer finalMinFloor = minFloor;
            final Integer finalMaxFloor = maxFloor;
            final Integer finalMinYearBuilt = minYearBuilt;
            final Integer finalMaxYearBuilt = maxYearBuilt;
            final BigDecimal finalMaxUtilityFees = maxUtilityFees;
            final BigDecimal finalMaxSecurityDeposit = maxSecurityDeposit;

            if (apartments != null && (finalHasElevator != null || finalHasParking != null || finalHasCellar != null ||
                    finalHasBalcony != null || finalHasTerrace != null || finalHasGarden != null
                    || finalIsFurnished != null
                    ||
                    finalEnergyClasses != null || finalMinFloor != null || finalMaxFloor != null ||
                    finalMinYearBuilt != null || finalMaxYearBuilt != null ||
                    finalMaxUtilityFees != null || finalMaxSecurityDeposit != null)) {

                List<Apartment> filteredContent = apartments.getContent().stream()
                        .filter(a -> finalHasElevator == null
                                || a.getElevator() != null && a.getElevator().equals(finalHasElevator))
                        .filter(a -> finalHasParking == null
                                || a.getParking() != null && a.getParking().equals(finalHasParking))
                        .filter(a -> finalHasCellar == null
                                || a.getCellar() != null && a.getCellar().equals(finalHasCellar))
                        .filter(a -> finalHasBalcony == null
                                || a.getBalcony() != null && a.getBalcony().equals(finalHasBalcony))
                        .filter(a -> finalHasTerrace == null
                                || a.getTerrace() != null && a.getTerrace().equals(finalHasTerrace))
                        .filter(a -> finalHasGarden == null
                                || a.getGarden() != null && a.getGarden().equals(finalHasGarden))
                        .filter(a -> finalIsFurnished == null
                                || a.getFurnished() != null && a.getFurnished().equals(finalIsFurnished))
                        .filter(a -> finalEnergyClasses == null || a.getEnergyClass() != null &&
                                finalEnergyClasses.contains(a.getEnergyClass()))
                        .filter(a -> finalMinFloor == null
                                || a.getFloorNumber() != null && a.getFloorNumber() >= finalMinFloor)
                        .filter(a -> finalMaxFloor == null
                                || a.getFloorNumber() != null && a.getFloorNumber() <= finalMaxFloor)
                        .filter(a -> finalMinYearBuilt == null
                                || a.getYearBuilt() != null && a.getYearBuilt() >= finalMinYearBuilt)
                        .filter(a -> finalMaxYearBuilt == null
                                || a.getYearBuilt() != null && a.getYearBuilt() <= finalMaxYearBuilt)
                        .filter(a -> finalMaxUtilityFees == null || a.getUtilityFees() == null ||
                                a.getUtilityFees().compareTo(finalMaxUtilityFees) <= 0)
                        .filter(a -> finalMaxSecurityDeposit == null || a.getSecurityDeposit() == null ||
                                a.getSecurityDeposit().compareTo(finalMaxSecurityDeposit) <= 0)
                        .collect(Collectors.toList());

                // Create a new page with filtered content
                apartments = new org.springframework.data.domain.PageImpl<>(filteredContent, pageable,
                        filteredContent.size());
            }

            // Prepare model attributes
            model.addAttribute("isAuthenticated", isAuthenticated);
            model.addAttribute("isEmailVerified", isEmailVerified);
            model.addAttribute("hasPreferences", hasPreferences);
            model.addAttribute("hasActiveJob", hasActiveJob);
            model.addAttribute("jobInfo", jobInfo);
            model.addAttribute("stats", stats);
            model.addAttribute("apartments", apartments);

            // Add filter values to model
            model.addAttribute("selectedDistricts", districts);
            model.addAttribute("selectedSubdistricts", subdistricts);
            model.addAttribute("selectedFlatTypes", flatTypes);
            model.addAttribute("selectedSources", sources);
            model.addAttribute("minPrice", minPrice);
            model.addAttribute("maxPrice", maxPrice);
            model.addAttribute("fromDate", fromDate);
            model.addAttribute("toDate", toDate);

            // Add amenity filters to model
            model.addAttribute("hasElevator", hasElevator);
            model.addAttribute("hasParking", hasParking);
            model.addAttribute("hasCellar", hasCellar);
            model.addAttribute("hasBalcony", hasBalcony);
            model.addAttribute("hasTerrace", hasTerrace);
            model.addAttribute("hasGarden", hasGarden);
            model.addAttribute("isFurnished", isFurnished);

            // Add enum values for dropdowns (only available sources)
            model.addAttribute("allDistricts", User.PragueDistrict.values());
            model.addAttribute("allFlatTypes", User.FlatType.values());
            model.addAttribute("allSources", AVAILABLE_SOURCES);

            // Add all known subdistricts for filtering
            model.addAttribute("allSubdistricts", SubdistrictMapping.getSubdistrictMapping().keySet().stream()
                    .sorted()
                    .collect(Collectors.toList()));

            return "dashboard/scraping/index";
        } catch (Exception e) {
            log.error("Failed to load scraping dashboard: {}", e.getMessage(), e);

            // Set essential model attributes to prevent template errors
            model.addAttribute("isAuthenticated", true);
            model.addAttribute("isEmailVerified", authenticatedUser != null && authenticatedUser.isEmailVerified());
            model.addAttribute("hasPreferences", false); // Default to false on error
            model.addAttribute("hasActiveJob", false);
            model.addAttribute("jobInfo", null);
            model.addAttribute("stats", new ApartmentService.ApartmentStatistics(0, 0, 0.0, 0.0, 0.0));
            model.addAttribute("apartments", org.springframework.data.domain.Page.empty());

            // Add enum values for dropdowns
            model.addAttribute("allDistricts", User.PragueDistrict.values());
            model.addAttribute("allFlatTypes", User.FlatType.values());
            model.addAttribute("allSources", AVAILABLE_SOURCES);
            model.addAttribute("allSubdistricts", SubdistrictMapping.getSubdistrictMapping().keySet().stream()
                    .sorted()
                    .collect(Collectors.toList()));

            model.addAttribute("errorMessage", "Failed to load scraping dashboard: " + e.getMessage());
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

        // Check if user is null (might happen if session expired)
        if (user == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    messageSource.getMessage("error.session.expired", null,
                            "Your session has expired. Please log in again.", LocaleContextHolder.getLocale()));
            return "redirect:/auth/login";
        }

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

        // Check if user is null (might happen if session expired)
        if (user == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    messageSource.getMessage("error.session.expired", null,
                            "Your session has expired. Please log in again.", LocaleContextHolder.getLocale()));
            return "redirect:/auth/login";
        }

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

        // Check if user is null (might happen if session expired)
        if (user == null) {
            model.addAttribute("errorMessage",
                    messageSource.getMessage("error.session.expired", null,
                            "Your session has expired. Please log in again.", LocaleContextHolder.getLocale()));
            return "redirect:/auth/login";
        }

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
    public ApartmentService.ApartmentStatistics getScrapingStats(
            @AuthenticationPrincipal User authenticatedUser,
            @RequestParam(required = false) Boolean hasElevator,
            @RequestParam(required = false) Boolean hasParking,
            @RequestParam(required = false) Boolean hasCellar,
            @RequestParam(required = false) Boolean hasBalcony,
            @RequestParam(required = false) Boolean hasTerrace,
            @RequestParam(required = false) Boolean hasGarden,
            @RequestParam(required = false) Boolean isFurnished,
            @RequestParam(required = false) Set<String> energyClasses,
            @RequestParam(required = false) Integer minFloor,
            @RequestParam(required = false) Integer maxFloor,
            @RequestParam(required = false) Integer minYearBuilt,
            @RequestParam(required = false) Integer maxYearBuilt,
            @RequestParam(required = false) BigDecimal maxUtilityFees,
            @RequestParam(required = false) BigDecimal maxSecurityDeposit) {

        if (authenticatedUser != null) {
            // Fetch user with eagerly loaded preferences to avoid
            // LazyInitializationException
            User user = userService.findByIdWithPreferences(authenticatedUser.getId())
                    .orElse(authenticatedUser);

            if (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty()) {
                // Convert Integer values to BigDecimal if needed
                if (maxUtilityFees == null && user.getMaxUtilityFees() != null) {
                    maxUtilityFees = new BigDecimal(user.getMaxUtilityFees());
                }
                if (maxSecurityDeposit == null && user.getMaxSecurityDeposit() != null) {
                    maxSecurityDeposit = new BigDecimal(user.getMaxSecurityDeposit());
                }

                try {
                    // User is authenticated and has preferences, return user-specific stats
                    return apartmentService.getApartmentStatisticsForUser(
                            user,
                            hasElevator,
                            hasParking,
                            hasCellar,
                            hasBalcony,
                            hasTerrace,
                            hasGarden,
                            isFurnished,
                            energyClasses,
                            minFloor,
                            maxFloor,
                            minYearBuilt,
                            maxYearBuilt,
                            maxUtilityFees,
                            maxSecurityDeposit);
                } catch (Exception e) {
                    log.error("Error getting apartment statistics: {}", e.getMessage(), e);
                    // Return empty stats on error
                    return new ApartmentService.ApartmentStatistics(0, 0, 0.0, 0.0, 0.0);
                }
            }
        }

        // No user or no preferences, return general stats
        return apartmentService.getApartmentStatistics();
    }

    /**
     * Update scraping interval
     */
    @PostMapping("/update-interval")
    public String updateScrapingInterval(@AuthenticationPrincipal User user,
            @RequestParam int intervalHours,
            RedirectAttributes redirectAttributes) {

        // Check if user is null (might happen if session expired)
        if (user == null) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    messageSource.getMessage("error.session.expired", null,
                            "Your session has expired. Please log in again.", LocaleContextHolder.getLocale()));
            return "redirect:/auth/login";
        }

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