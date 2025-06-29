package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import com.tadeasfort.reality_scraper.service.ApartmentService;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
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

@Controller
@RequestMapping("/dashboard/scraping")
@RequiredArgsConstructor
@Slf4j
public class ScrapingController {

    private final ApartmentService apartmentService;
    private final ScrapingJobService scrapingJobService;
    private final MessageSource messageSource;
    private final ApartmentRepository apartmentRepository;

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

        // Add authentication status variables to prevent template errors
        boolean isAuthenticated = user != null;
        boolean isEmailVerified = user != null && user.isEmailVerified();

        // Check if user is null (might happen if session expired or authentication
        // issue)
        if (user == null) {
            // Add user to model as null to prevent template errors
            model.addAttribute("user", null);
            model.addAttribute("isAuthenticated", false);
            model.addAttribute("isEmailVerified", false);
            model.addAttribute("hasPreferences", false);
            model.addAttribute("hasActiveJob", false);
            model.addAttribute("jobInfo", null);
            model.addAttribute("stats", apartmentService.getApartmentStatistics());

            // Add enum values for dropdowns
            model.addAttribute("allDistricts", User.PragueDistrict.values());
            model.addAttribute("allFlatTypes", User.FlatType.values());
            model.addAttribute("allSources", Apartment.ApartmentSource.values());

            // Add all known subdistricts for filtering
            model.addAttribute("allSubdistricts", SubdistrictMapping.getSubdistrictMapping().keySet().stream()
                    .sorted()
                    .collect(Collectors.toList()));

            return "dashboard/scraping/index";
        }

        // Check if user has preferences
        boolean hasPreferences = user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty() ||
                user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty();

        // Check if user has active job
        boolean hasActiveJob = scrapingJobService.hasActiveJob(user.getId());

        // Get job info
        ScrapingJobService.ScrapingJobInfo jobInfo = scrapingJobService.getUserJobInfo(user.getId());

        // Get statistics
        ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatistics();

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
        // Then check if we have date filters
        else if (fromDate != null || toDate != null) {
            // Create a user with the specified filters for the method call
            User filterUser = new User();
            filterUser.setPreferredDistricts(districts);
            filterUser.setPreferredFlatTypes(flatTypes);

            apartments = apartmentService.findApartmentsByUserPreferencesWithDistrictsAndSourcesAndDateRange(
                    filterUser,
                    sources,
                    districts,
                    flatTypes,
                    minPrice != null ? minPrice : BigDecimal.ZERO,
                    maxPrice != null ? maxPrice : new BigDecimal(1000000),
                    fromDate,
                    toDate,
                    pageable);
        }
        // Otherwise use standard filters
        else {
            apartments = apartmentRepository.findByUserPreferences(
                    districts,
                    flatTypes,
                    sources,
                    minPrice != null ? minPrice : BigDecimal.ZERO,
                    maxPrice != null ? maxPrice : new BigDecimal(1000000),
                    pageable);
        }

        // Apply post-filtering for amenities and other filters
        if (apartments != null && (hasElevator != null || hasParking != null || hasCellar != null ||
                hasBalcony != null || hasTerrace != null || hasGarden != null || isFurnished != null ||
                energyClasses != null || minFloor != null || maxFloor != null ||
                minYearBuilt != null || maxYearBuilt != null ||
                maxUtilityFees != null || maxSecurityDeposit != null)) {

            List<Apartment> filteredContent = apartments.getContent().stream()
                    .filter(a -> hasElevator == null || a.getElevator() != null && a.getElevator() == hasElevator)
                    .filter(a -> hasParking == null || a.getParking() != null && a.getParking() == hasParking)
                    .filter(a -> hasCellar == null || a.getCellar() != null && a.getCellar() == hasCellar)
                    .filter(a -> hasBalcony == null || a.getBalcony() != null && a.getBalcony() == hasBalcony)
                    .filter(a -> hasTerrace == null || a.getTerrace() != null && a.getTerrace() == hasTerrace)
                    .filter(a -> hasGarden == null || a.getGarden() != null && a.getGarden() == hasGarden)
                    .filter(a -> isFurnished == null || a.getFurnished() != null && a.getFurnished() == isFurnished)
                    .filter(a -> energyClasses == null || a.getEnergyClass() != null &&
                            energyClasses.contains(a.getEnergyClass()))
                    .filter(a -> minFloor == null || a.getFloorNumber() != null && a.getFloorNumber() >= minFloor)
                    .filter(a -> maxFloor == null || a.getFloorNumber() != null && a.getFloorNumber() <= maxFloor)
                    .filter(a -> minYearBuilt == null || a.getYearBuilt() != null && a.getYearBuilt() >= minYearBuilt)
                    .filter(a -> maxYearBuilt == null || a.getYearBuilt() != null && a.getYearBuilt() <= maxYearBuilt)
                    .filter(a -> maxUtilityFees == null || a.getUtilityFees() == null ||
                            a.getUtilityFees().compareTo(maxUtilityFees) <= 0)
                    .filter(a -> maxSecurityDeposit == null || a.getSecurityDeposit() == null ||
                            a.getSecurityDeposit().compareTo(maxSecurityDeposit) <= 0)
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

        // Add enum values for dropdowns
        model.addAttribute("allDistricts", User.PragueDistrict.values());
        model.addAttribute("allFlatTypes", User.FlatType.values());
        model.addAttribute("allSources", Apartment.ApartmentSource.values());

        // Add all known subdistricts for filtering
        model.addAttribute("allSubdistricts", SubdistrictMapping.getSubdistrictMapping().keySet().stream()
                .sorted()
                .collect(Collectors.toList()));

        return "dashboard/scraping/index";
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