package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.EmailService;
import com.tadeasfort.reality_scraper.service.UserService;
import com.tadeasfort.reality_scraper.service.StripeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

@Controller
@RequiredArgsConstructor
@Slf4j
public class MainController {

    private final EmailService emailService;
    private final UserService userService;
    private final StripeService stripeService;

    @GetMapping("/")
    public String home(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Najdi Byt - Find Your Perfect Flat in Prague");

        // Add cookie consent status to model for all users
        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());
        } else {
            model.addAttribute("hasCookieConsent", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "index";
    }

    @GetMapping("/home")
    public String homeAlias(Model model, @AuthenticationPrincipal User user) {
        return home(model, user);
    }

    @GetMapping("/about")
    public String about(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "About - Najdi Byt");

        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());
        } else {
            model.addAttribute("hasCookieConsent", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "about";
    }

    @GetMapping("/contact")
    public String contact(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Contact - Najdi Byt");

        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());
        } else {
            model.addAttribute("hasCookieConsent", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "contact";
    }

    @GetMapping("/privacy")
    public String privacy(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Privacy Policy - Najdi Byt");

        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());
        } else {
            model.addAttribute("hasCookieConsent", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "privacy";
    }

    @GetMapping("/help")
    public String help(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Help Center - Najdi Byt");

        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());
        } else {
            model.addAttribute("hasCookieConsent", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "help";
    }

    @GetMapping("/pricing")
    public String pricing(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Pricing - Najdi Byt");

        if (user != null) {
            model.addAttribute("hasCookieConsent", user.hasCookieConsent());

            // Add user authentication and subscription status
            model.addAttribute("isLoggedIn", true);
            model.addAttribute("hasActiveSubscription", user.hasActiveSubscription());
            model.addAttribute("isTrialEligible",
                    user.getSubscriptionStatus() == User.SubscriptionStatus.NONE && user.isEmailVerified());
            model.addAttribute("isTrialActive", user.isInTrialPeriod());
        } else {
            model.addAttribute("hasCookieConsent", false);

            // Add authentication status for non-logged in users
            model.addAttribute("isLoggedIn", false);
            model.addAttribute("hasActiveSubscription", false);
            model.addAttribute("isTrialEligible", false);
            model.addAttribute("isTrialActive", false);
        }

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "pricing";
    }

    @PostMapping("/help")
    public String submitHelpRequest(
            @RequestParam("name") String name,
            @RequestParam("email") String email,
            @RequestParam("category") String category,
            @RequestParam("subject") String subject,
            @RequestParam("message") String message,
            RedirectAttributes redirectAttributes,
            Model model) {

        try {
            // Send support request email using EmailService
            emailService.sendSupportRequestEmail(name, email, category, subject, message);

            redirectAttributes.addFlashAttribute("success",
                    "Your support request has been submitted successfully! We'll get back to you within 24 hours.");

            return "redirect:/help";

        } catch (Exception e) {
            log.error("Failed to submit support ticket", e);
            model.addAttribute("error",
                    "Failed to submit your request. Please try again or contact us directly at support@tadeasfort.com.");
            model.addAttribute("pageTitle", "Help Center - Reality Scraper");
            return "help";
        }
    }

    // Cookie consent endpoints
    @PostMapping("/cookie-consent")
    public ResponseEntity<Map<String, Object>> saveCookieConsent(
            @RequestParam(value = "preferences", defaultValue = "false") boolean preferences,
            @RequestParam(value = "analytics", defaultValue = "false") boolean analytics,
            @RequestParam(value = "marketing", defaultValue = "false") boolean marketing,
            @AuthenticationPrincipal User user,
            HttpServletRequest request) {

        Map<String, Object> response = new HashMap<>();

        try {
            String clientIp = getClientIpAddress(request);
            String userAgent = request.getHeader("User-Agent");

            if (user != null) {
                // For authenticated users, save to database
                user.setCookieConsent(preferences, analytics, marketing, clientIp, userAgent);
                userService.updateUserProfile(user, user.getFirstName(), user.getLastName(), user.getEmail());
                log.info("Cookie consent saved for user {}: preferences={}, analytics={}, marketing={}",
                        user.getEmail(), preferences, analytics, marketing);
                response.put("userType", "authenticated");
            } else {
                // For anonymous users, we acknowledge receipt but rely on client-side storage
                log.info(
                        "Cookie consent received for anonymous user from IP {}: preferences={}, analytics={}, marketing={}",
                        clientIp, preferences, analytics, marketing);
                response.put("userType", "anonymous");
                response.put("note", "Consent stored client-side for anonymous user");
            }

            response.put("success", true);
            response.put("message", "Cookie preferences saved successfully");
            response.put("preferences", preferences);
            response.put("analytics", analytics);
            response.put("marketing", marketing);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to save cookie consent for user: {}", user != null ? user.getEmail() : "anonymous", e);
            response.put("success", false);
            response.put("message", "Failed to save cookie preferences");
            response.put("userType", user != null ? "authenticated" : "anonymous");
            return ResponseEntity.badRequest().body(response);
        }
    }

    @PostMapping("/cookie-consent/revoke")
    public ResponseEntity<Map<String, Object>> revokeCookieConsent(
            @AuthenticationPrincipal User user) {

        Map<String, Object> response = new HashMap<>();

        try {
            if (user != null) {
                user.revokeCookieConsent();
                userService.updateUserProfile(user, user.getFirstName(), user.getLastName(), user.getEmail());
                log.info("Cookie consent revoked for user {}", user.getEmail());
            }

            response.put("success", true);
            response.put("message", "Cookie consent revoked successfully");

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to revoke cookie consent", e);
            response.put("success", false);
            response.put("message", "Failed to revoke cookie consent");
            return ResponseEntity.badRequest().body(response);
        }
    }

    @PostMapping("/cookie-consent/migrate")
    public ResponseEntity<Map<String, Object>> migrateCookieConsent(
            @RequestParam(value = "preferences", defaultValue = "false") boolean preferences,
            @RequestParam(value = "analytics", defaultValue = "false") boolean analytics,
            @RequestParam(value = "marketing", defaultValue = "false") boolean marketing,
            @RequestParam(value = "timestamp", required = false) String timestamp,
            @AuthenticationPrincipal User user,
            HttpServletRequest request) {

        Map<String, Object> response = new HashMap<>();

        try {
            if (user != null && !user.hasCookieConsent()) {
                // User is authenticated but doesn't have consent in database yet
                String clientIp = getClientIpAddress(request);
                String userAgent = request.getHeader("User-Agent");

                user.setCookieConsent(preferences, analytics, marketing, clientIp, userAgent);
                userService.updateUserProfile(user, user.getFirstName(), user.getLastName(), user.getEmail());

                log.info(
                        "Cookie consent migrated for user {} from localStorage: preferences={}, analytics={}, marketing={}, timestamp={}",
                        user.getEmail(), preferences, analytics, marketing, timestamp);

                response.put("success", true);
                response.put("message", "Cookie consent migrated successfully");
                response.put("migrated", true);
            } else if (user != null) {
                // User already has consent, no migration needed
                response.put("success", true);
                response.put("message", "User already has cookie consent");
                response.put("migrated", false);
            } else {
                // No authenticated user
                response.put("success", false);
                response.put("message", "No authenticated user to migrate consent to");
                response.put("migrated", false);
            }

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to migrate cookie consent for user: {}", user != null ? user.getEmail() : "none", e);
            response.put("success", false);
            response.put("message", "Failed to migrate cookie consent");
            response.put("migrated", false);
            return ResponseEntity.badRequest().body(response);
        }
    }

    @GetMapping("/cookie-consent/status")
    public ResponseEntity<Map<String, Object>> getCookieConsentStatus(
            @AuthenticationPrincipal User user) {

        Map<String, Object> response = new HashMap<>();

        if (user != null && user.hasCookieConsent()) {
            response.put("hasConsent", true);
            response.put("preferences", user.hasPreferencesConsent());
            response.put("analytics", user.hasAnalyticsConsent());
            response.put("marketing", user.hasMarketingConsent());
            response.put("consentDate", user.getCookieConsentDate());
        } else {
            response.put("hasConsent", false);
            response.put("preferences", false);
            response.put("analytics", false);
            response.put("marketing", false);
        }

        return ResponseEntity.ok(response);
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

    @GetMapping("/health/email")
    public ResponseEntity<String> emailHealth() {
        boolean isHealthy = emailService.testEmailConfiguration();
        if (isHealthy) {
            return ResponseEntity.ok("Email configuration is healthy");
        } else {
            return ResponseEntity.status(500).body("Email configuration failed");
        }
    }

    // Add a redirect mapping for subscription management
    @GetMapping("/manage-subscription")
    public String manageSubscription() {
        // Check if we have a direct portal URL configured
        String directPortalUrl = stripeService.getDirectCustomerPortalUrl();
        if (directPortalUrl != null && !directPortalUrl.isEmpty()) {
            return "redirect:" + directPortalUrl;
        }

        // Fall back to the profile page with subscription section
        return "redirect:/dashboard/profile#subscription-management";
    }
}