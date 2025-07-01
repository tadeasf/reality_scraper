package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.config.ScrapingProperties;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.ScrapingJobService;
import com.tadeasfort.reality_scraper.service.StripeService;
import com.tadeasfort.reality_scraper.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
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
    private final StripeService stripeService;

    /**
     * Check if the request is from HTMX
     */
    private boolean isHtmxRequest(HttpServletRequest request) {
        return "true".equals(request.getHeader("HX-Request"));
    }

    /**
     * Create a success message HTML fragment for HTMX responses
     */
    private String createSuccessMessage(String message) {
        return "<div class=\"bg-green-100 dark:bg-green-900/20 border border-green-200 dark:border-green-800 text-green-700 dark:text-green-300 px-4 py-3 mb-4\">"
                +
                "<div class=\"flex\">" +
                "<div class=\"flex-shrink-0\">" +
                "<svg class=\"h-5 w-5 text-green-400\" viewBox=\"0 0 20 20\" fill=\"currentColor\">" +
                "<path fill-rule=\"evenodd\" d=\"M10 18a8 8 0 100-16 8 8 0 000 16zm3.707-9.293a1 1 0 00-1.414-1.414L9 10.586 7.707 9.293a1 1 0 00-1.414 1.414l2 2a1 1 0 001.414 0l4-4z\" clip-rule=\"evenodd\"/>"
                +
                "</svg>" +
                "</div>" +
                "<div class=\"ml-3\">" +
                "<p class=\"text-sm font-medium\">" + message + "</p>" +
                "</div>" +
                "</div>" +
                "</div>";
    }

    /**
     * Create an info message HTML fragment for HTMX responses
     */
    private String createInfoMessage(String message) {
        return "<div class=\"bg-blue-100 dark:bg-blue-900/20 border border-blue-200 dark:border-blue-800 text-blue-700 dark:text-blue-300 px-4 py-3 mb-4\">"
                +
                "<div class=\"flex\">" +
                "<div class=\"flex-shrink-0\">" +
                "<svg class=\"h-5 w-5 text-blue-400\" viewBox=\"0 0 20 20\" fill=\"currentColor\">" +
                "<path fill-rule=\"evenodd\" d=\"M18 10a8 8 0 11-16 0 8 8 0 0116 0zm-7-4a1 1 0 11-2 0 1 1 0 012 0zM9 9a1 1 0 000 2v3a1 1 0 001 1h1a1 1 0 100-2v-3a1 1 0 00-1-1H9z\" clip-rule=\"evenodd\"/>"
                +
                "</svg>" +
                "</div>" +
                "<div class=\"ml-3\">" +
                "<p class=\"text-sm font-medium\">" + message + "</p>" +
                "</div>" +
                "</div>" +
                "</div>";
    }

    /**
     * Create an error message HTML fragment for HTMX responses
     */
    private String createErrorMessage(String message) {
        return "<div class=\"bg-red-100 dark:bg-red-900/20 border border-red-200 dark:border-red-800 text-red-700 dark:text-red-300 px-4 py-3 mb-4\">"
                +
                "<div class=\"flex\">" +
                "<div class=\"flex-shrink-0\">" +
                "<svg class=\"h-5 w-5 text-red-400\" viewBox=\"0 0 20 20\" fill=\"currentColor\">" +
                "<path fill-rule=\"evenodd\" d=\"M10 18a8 8 0 100-16 8 8 0 000 16zM8.707 7.293a1 1 0 00-1.414 1.414L8.586 10l-1.293 1.293a1 1 0 101.414 1.414L10 11.414l1.293 1.293a1 1 0 001.414-1.414L11.414 10l1.293-1.293a1 1 0 00-1.414-1.414L10 8.586 8.707 7.293z\" clip-rule=\"evenodd\"/>"
                +
                "</svg>" +
                "</div>" +
                "<div class=\"ml-3\">" +
                "<p class=\"text-sm font-medium\">" + message + "</p>" +
                "</div>" +
                "</div>" +
                "</div>";
    }

    @GetMapping
    public String dashboard(@AuthenticationPrincipal User user,
            Model model,
            @RequestParam(value = "payment", required = false) String paymentStatus) {
        model.addAttribute("pageTitle", "Dashboard - Najdi Byt");

        // If payment=success parameter is present, add a success message
        if ("success".equals(paymentStatus)) {
            model.addAttribute("successMessage", "Your subscription has been activated successfully!");
            log.info("Payment success detected for user {}", user.getEmail());
        }

        // Always fetch fresh user data from database to get latest subscription status
        // This ensures we have the most up-to-date subscription information after
        // payment
        User freshUserData = userService.findByIdWithPreferences(user.getId())
                .orElse(user);

        // Sync subscription data with Stripe to ensure we have the latest information
        if (freshUserData.getStripeCustomerId() != null) {
            try {
                stripeService.syncUserSubscription(freshUserData);
                // Reload user after sync to get updated subscription data
                freshUserData = userService.findByIdWithPreferences(user.getId())
                        .orElse(freshUserData);
                log.info("Synced subscription data with Stripe for user {}", freshUserData.getEmail());
            } catch (Exception e) {
                log.error("Failed to sync subscription data with Stripe for user {}: {}",
                        freshUserData.getEmail(), e.getMessage());
            }
        }

        // Log subscription status for debugging
        log.info("User {} subscription status: {}, hasActiveSubscription: {}, subscriptionId: {}, periodEnd: {}",
                freshUserData.getEmail(),
                freshUserData.getSubscriptionStatus(),
                freshUserData.hasActiveSubscription(),
                freshUserData.getSubscriptionId(),
                freshUserData.getSubscriptionCurrentPeriodEnd());

        // Add direct portal URL if available
        String directPortalUrl = stripeService.getDirectCustomerPortalUrl();
        if (directPortalUrl != null && !directPortalUrl.isEmpty()) {
            model.addAttribute("directPortalUrl", directPortalUrl);
        }

        model.addAttribute("user", freshUserData);
        model.addAttribute("hasCookieConsent", freshUserData.hasCookieConsent());

        // Add dashboard statistics
        model.addAttribute("hasPreferences",
                freshUserData.getPreferredFlatTypes() != null
                        && !freshUserData.getPreferredFlatTypes().isEmpty());

        return "dashboard/index";
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Profile - Najdi Byt");

        // Fetch fresh user data from database to get latest information
        User freshUserData = userService.findByIdWithPreferences(user.getId())
                .orElse(user);

        // Sync subscription data with Stripe to ensure we have the latest information
        if (freshUserData.getStripeCustomerId() != null) {
            try {
                stripeService.syncUserSubscription(freshUserData);
                // Reload user after sync to get updated subscription data
                freshUserData = userService.findByIdWithPreferences(user.getId())
                        .orElse(freshUserData);
                log.info("Synced subscription data with Stripe for user {}", freshUserData.getEmail());
            } catch (Exception e) {
                log.error("Failed to sync subscription data with Stripe for user {}: {}",
                        freshUserData.getEmail(), e.getMessage());
            }
        }

        // Add direct portal URL if available
        String directPortalUrl = stripeService.getDirectCustomerPortalUrl();
        if (directPortalUrl != null && !directPortalUrl.isEmpty()) {
            model.addAttribute("directPortalUrl", directPortalUrl);
        }

        model.addAttribute("user", freshUserData);
        model.addAttribute("hasCookieConsent", freshUserData.hasCookieConsent());
        return "dashboard/profile";
    }

    @GetMapping("/preferences")
    @Transactional(readOnly = true)
    public String preferences(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Preferences - Najdi Byt");

        // Fetch user with eagerly loaded preferences and additional emails to avoid
        // LazyInitializationException
        User userWithPreferences = userService.findByIdWithPreferencesAndEmails(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);
        model.addAttribute("hasCookieConsent", userWithPreferences.hasCookieConsent());
        model.addAttribute("flatTypes", User.FlatType.values());
        model.addAttribute("districts", User.PragueDistrict.values());
        model.addAttribute("buildingTypes", User.BuildingType.values());
        model.addAttribute("buildingConditions", User.BuildingCondition.values());
        return "dashboard/preferences";
    }

    @PostMapping("/preferences")
    @Transactional
    public Object updatePreferences(@AuthenticationPrincipal User user,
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
            Model model,
            HttpServletRequest request) {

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

            String message;
            boolean isInfoMessage = false;

            if (hasValidPreferences && !scrapingJobService.hasActiveJob(user.getId())) {
                if (!user.isEmailVerified()) {
                    // Don't auto-start for unverified users, but show a helpful message
                    message = "Preferences updated successfully! To start automatic scraping, please verify your email address first.";
                    isInfoMessage = true;
                } else {
                    try {
                        scrapingJobService.scheduleUserScrapingJob(user.getId(),
                                scrapingProperties.getDefaultIntervalHours());
                        log.info("Auto-started scraping job for user {} after preferences update", user.getId());
                        message = "Preferences updated successfully! Automatic apartment scraping has been started (runs every "
                                +
                                scrapingProperties.getDefaultIntervalHours() + " hour" +
                                (scrapingProperties.getDefaultIntervalHours() > 1 ? "s" : "") + ").";
                    } catch (Exception e) {
                        log.warn("Failed to auto-start scraping job for user {}: {}", user.getId(), e.getMessage());
                        message = "Preferences updated successfully! You can manually start scraping from the scraping dashboard.";
                    }
                }
            } else if (hasValidPreferences && scrapingJobService.hasActiveJob(user.getId())) {
                message = "Preferences updated successfully! Your existing scraping job will use the new preferences.";
            } else {
                message = "Preferences updated successfully!";
            }

            // Check if this is an HTMX request
            if (isHtmxRequest(request)) {
                // Return partial HTML response for HTMX
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(isInfoMessage ? createInfoMessage(message) : createSuccessMessage(message));
            } else {
                // Traditional form submission - add message and return full page
                if (isInfoMessage) {
                    model.addAttribute("info", message);
                } else {
                    model.addAttribute("success", message);
                }
            }

        } catch (Exception e) {
            log.error("Failed to update preferences for user {}: {}", user.getId(), e.getMessage(), e);

            if (isHtmxRequest(request)) {
                // Return error response for HTMX
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createErrorMessage("Failed to update preferences: " + e.getMessage()));
            } else {
                // Traditional form submission
                model.addAttribute("error", "Failed to update preferences: " + e.getMessage());
            }
        }

        // For non-HTMX requests or when we need to return the full page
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
    public Object updateProfile(@AuthenticationPrincipal User user,
            @RequestParam("firstName") String firstName,
            @RequestParam("lastName") String lastName,
            @RequestParam("email") String email,
            Model model,
            HttpServletRequest request) {

        try {
            boolean emailChanged = !user.getEmail().equals(email.toLowerCase().trim());
            userService.updateUserProfile(user, firstName, lastName, email);

            String message;
            boolean isInfoMessage = false;

            if (emailChanged) {
                message = "Profile updated! Please check your new email address for verification.";
                isInfoMessage = true;
            } else {
                message = "Profile updated successfully!";
            }

            // Check if this is an HTMX request
            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(isInfoMessage ? createInfoMessage(message) : createSuccessMessage(message));
            } else {
                if (isInfoMessage) {
                    model.addAttribute("info", message);
                } else {
                    model.addAttribute("success", message);
                }
            }

        } catch (Exception e) {
            String errorMessage = "Failed to update profile: " + e.getMessage();

            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createErrorMessage(errorMessage));
            } else {
                model.addAttribute("error", errorMessage);
            }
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

    @PostMapping("/cookie-preferences")
    public Object updateCookiePreferences(@AuthenticationPrincipal User user,
            @RequestParam(value = "cookiePreferences", defaultValue = "false") boolean preferences,
            @RequestParam(value = "cookieAnalytics", defaultValue = "false") boolean analytics,
            @RequestParam(value = "cookieMarketing", defaultValue = "false") boolean marketing,
            Model model,
            HttpServletRequest request) {

        try {
            String clientIp = getClientIpAddress(request);
            String userAgent = request.getHeader("User-Agent");

            user.setCookieConsent(preferences, analytics, marketing, clientIp, userAgent);
            userService.updateUserProfile(user, user.getFirstName(), user.getLastName(), user.getEmail());

            String message = "Cookie preferences updated successfully!";

            // Check if this is an HTMX request
            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createSuccessMessage(message));
            } else {
                model.addAttribute("cookieSuccess", message);
            }

        } catch (Exception e) {
            String errorMessage = "Failed to update cookie preferences: " + e.getMessage();
            log.error("Failed to update cookie preferences for user {}: {}", user.getId(), e.getMessage(), e);

            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createErrorMessage(errorMessage));
            } else {
                model.addAttribute("cookieError", errorMessage);
            }
        }

        model.addAttribute("pageTitle", "Profile - Najdi Byt");
        model.addAttribute("user", user);

        return "dashboard/profile";
    }

    @PostMapping("/revoke-cookie-consent")
    public Object revokeCookieConsent(@AuthenticationPrincipal User user,
            Model model,
            HttpServletRequest request) {

        try {
            user.revokeCookieConsent();
            userService.updateUserProfile(user, user.getFirstName(), user.getLastName(), user.getEmail());

            String message = "Cookie consent revoked successfully! All non-essential cookies have been disabled.";

            // Check if this is an HTMX request
            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createInfoMessage(message));
            } else {
                model.addAttribute("cookieInfo", message);
            }

        } catch (Exception e) {
            String errorMessage = "Failed to revoke cookie consent: " + e.getMessage();
            log.error("Failed to revoke cookie consent for user {}: {}", user.getId(), e.getMessage(), e);

            if (isHtmxRequest(request)) {
                return ResponseEntity.ok()
                        .header("Content-Type", "text/html")
                        .body(createErrorMessage(errorMessage));
            } else {
                model.addAttribute("cookieError", errorMessage);
            }
        }

        model.addAttribute("pageTitle", "Profile - Najdi Byt");
        model.addAttribute("user", user);

        return "dashboard/profile";
    }

    // Helper method to get client IP address
    private String getClientIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty() && !"unknown".equalsIgnoreCase(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty() && !"unknown".equalsIgnoreCase(xRealIp)) {
            return xRealIp;
        }

        return request.getRemoteAddr();
    }
}