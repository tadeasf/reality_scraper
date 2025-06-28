package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.config.ScrapingProperties;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
import com.tadeasfort.reality_scraper.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/dashboard")
@RequiredArgsConstructor
@Slf4j
public class DashboardController {

    private final UserService userService;
    private final ScrapingJobService scrapingJobService;
    private final ScrapingProperties scrapingProperties;

    @GetMapping
    public String dashboard(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Dashboard - Najdi Byt");

        // Fetch user with eagerly loaded preferences to avoid
        // LazyInitializationException
        User userWithPreferences = userService.findByIdWithPreferences(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);

        // Add dashboard statistics
        model.addAttribute("hasPreferences",
                userWithPreferences.getPreferredFlatTypes() != null
                        && !userWithPreferences.getPreferredFlatTypes().isEmpty());

        return "dashboard/index";
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Profile - Najdi Byt");
        // Use the authenticated user directly to get the most current verification
        // status
        // The @AuthenticationPrincipal user should have the most recent state
        model.addAttribute("user", user);
        return "dashboard/profile";
    }

    @GetMapping("/preferences")
    public String preferences(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Preferences - Najdi Byt");

        // Fetch user with eagerly loaded preferences and additional emails to avoid
        // LazyInitializationException
        User userWithPreferences = userService.findByIdWithPreferencesAndEmails(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);
        model.addAttribute("flatTypes", User.FlatType.values());
        model.addAttribute("districts", User.PragueDistrict.values());
        model.addAttribute("buildingTypes", User.BuildingType.values());
        model.addAttribute("buildingConditions", User.BuildingCondition.values());
        return "dashboard/preferences";
    }

    @PostMapping("/preferences")
    public String updatePreferences(@AuthenticationPrincipal User user,
            @RequestParam(value = "flatTypes", required = false) Set<User.FlatType> flatTypes,
            @RequestParam(value = "districts", required = false) Set<User.PragueDistrict> districts,
            @RequestParam(value = "minPrice", required = false) Integer minPrice,
            @RequestParam(value = "maxPrice", required = false) Integer maxPrice,
            @RequestParam(value = "notificationsEnabled", defaultValue = "false") boolean notificationsEnabled,
            @RequestParam(value = "additionalEmails", required = false) String additionalEmailsText,
            // Amenity preferences
            @RequestParam(value = "requiresElevator", required = false) Boolean requiresElevator,
            @RequestParam(value = "requiresParking", required = false) Boolean requiresParking,
            @RequestParam(value = "requiresCellar", required = false) Boolean requiresCellar,
            @RequestParam(value = "requiresBalcony", required = false) Boolean requiresBalcony,
            @RequestParam(value = "requiresTerrace", required = false) Boolean requiresTerrace,
            @RequestParam(value = "requiresGarden", required = false) Boolean requiresGarden,
            @RequestParam(value = "requiresFurnished", required = false) Boolean requiresFurnished,
            // Building preferences
            @RequestParam(value = "preferredBuildingTypes", required = false) Set<String> preferredBuildingTypes,
            @RequestParam(value = "preferredBuildingConditions", required = false) Set<String> preferredBuildingConditions,
            @RequestParam(value = "minYearBuilt", required = false) Integer minYearBuilt,
            @RequestParam(value = "maxYearBuilt", required = false) Integer maxYearBuilt,
            // Floor preferences
            @RequestParam(value = "minFloor", required = false) Integer minFloor,
            @RequestParam(value = "maxFloor", required = false) Integer maxFloor,
            // Financial preferences
            @RequestParam(value = "maxUtilityFees", required = false) Integer maxUtilityFees,
            @RequestParam(value = "maxSecurityDeposit", required = false) Integer maxSecurityDeposit,
            // Energy efficiency preferences
            @RequestParam(value = "preferredEnergyClasses", required = false) Set<String> preferredEnergyClasses,
            Model model) {

        try {
            // Convert additional emails text to Set
            Set<String> additionalEmails = null;
            if (additionalEmailsText != null && !additionalEmailsText.trim().isEmpty()) {
                additionalEmails = Arrays.stream(additionalEmailsText.split("\\n"))
                        .map(String::trim)
                        .filter(email -> !email.isEmpty())
                        .collect(Collectors.toSet());
            }

            // Use the new advanced preferences update method
            userService.updateUserPreferencesAdvanced(user, flatTypes, districts, minPrice, maxPrice,
                    notificationsEnabled,
                    additionalEmails, requiresElevator, requiresParking, requiresCellar, requiresBalcony,
                    requiresTerrace, requiresGarden, requiresFurnished, preferredBuildingTypes,
                    preferredBuildingConditions, minYearBuilt, maxYearBuilt, minFloor, maxFloor,
                    maxUtilityFees, maxSecurityDeposit, preferredEnergyClasses);

            // Auto-start scraping job if user has valid preferences and doesn't already
            // have an active job
            boolean hasValidPreferences = (flatTypes != null && !flatTypes.isEmpty()) ||
                    (districts != null && !districts.isEmpty());

            if (hasValidPreferences && !scrapingJobService.hasActiveJob(user.getId())) {
                if (!user.isEmailVerified()) {
                    // Don't auto-start for unverified users, but show a helpful message
                    model.addAttribute("info",
                            "Preferences updated successfully! To start automatic scraping, please verify your email address first.");
                } else {
                    try {
                        scrapingJobService.scheduleUserScrapingJob(user.getId(),
                                scrapingProperties.getDefaultIntervalHours());
                        log.info("Auto-started scraping job for user {} after preferences update", user.getId());
                        model.addAttribute("success",
                                "Preferences updated successfully! Automatic apartment scraping has been started (runs every "
                                        +
                                        scrapingProperties.getDefaultIntervalHours() + " hour" +
                                        (scrapingProperties.getDefaultIntervalHours() > 1 ? "s" : "") + ").");
                    } catch (Exception e) {
                        log.warn("Failed to auto-start scraping job for user {}: {}", user.getId(), e.getMessage());
                        model.addAttribute("success",
                                "Preferences updated successfully! You can manually start scraping from the scraping dashboard.");
                    }
                }
            } else if (hasValidPreferences && scrapingJobService.hasActiveJob(user.getId())) {
                model.addAttribute("success",
                        "Preferences updated successfully! Your existing scraping job will use the new preferences.");
            } else {
                model.addAttribute("success", "Preferences updated successfully!");
            }

        } catch (Exception e) {
            model.addAttribute("error", "Failed to update preferences: " + e.getMessage());
        }

        model.addAttribute("pageTitle", "Preferences - Najdi Byt");

        // Fetch updated user with eagerly loaded preferences and additional emails
        User userWithPreferences = userService.findByIdWithPreferencesAndEmails(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);
        model.addAttribute("flatTypes", User.FlatType.values());
        model.addAttribute("districts", User.PragueDistrict.values());
        model.addAttribute("buildingTypes", User.BuildingType.values());
        model.addAttribute("buildingConditions", User.BuildingCondition.values());

        return "dashboard/preferences";
    }

    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal User user,
            @RequestParam("firstName") String firstName,
            @RequestParam("lastName") String lastName,
            @RequestParam("email") String email,
            Model model) {

        try {
            userService.updateUserProfile(user, firstName, lastName, email);
            if (!user.getEmail().equals(email.toLowerCase().trim())) {
                model.addAttribute("info", "Profile updated! Please check your new email address for verification.");
            } else {
                model.addAttribute("success", "Profile updated successfully!");
            }
        } catch (Exception e) {
            model.addAttribute("error", "Failed to update profile: " + e.getMessage());
        }

        model.addAttribute("pageTitle", "Profile - Najdi Byt");
        model.addAttribute("user", user);

        return "dashboard/profile";
    }

    @PostMapping("/change-password")
    public String changePassword(@AuthenticationPrincipal User user,
            @RequestParam("currentPassword") String currentPassword,
            @RequestParam("newPassword") String newPassword,
            @RequestParam("confirmPassword") String confirmPassword,
            Model model) {

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("passwordError", "New passwords do not match.");
            model.addAttribute("pageTitle", "Profile - Najdi Byt");
            model.addAttribute("user", user);
            return "dashboard/profile";
        }

        if (newPassword.length() < 8) {
            model.addAttribute("passwordError", "Password must be at least 8 characters long.");
            model.addAttribute("pageTitle", "Profile - Najdi Byt");
            model.addAttribute("user", user);
            return "dashboard/profile";
        }

        try {
            userService.changePassword(user, currentPassword, newPassword);
            model.addAttribute("passwordSuccess", "Password changed successfully!");
        } catch (Exception e) {
            model.addAttribute("passwordError", "Failed to change password: " + e.getMessage());
        }

        model.addAttribute("pageTitle", "Profile - Najdi Byt");
        model.addAttribute("user", user);

        return "dashboard/profile";
    }
}