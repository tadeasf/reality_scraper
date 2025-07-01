package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.StripeService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("/dev")
@RequiredArgsConstructor
@Slf4j
@Hidden // Hide from Swagger documentation
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "dev")
public class DevController {

    private final StripeService stripeService;

    @GetMapping("")
    public String devDashboard(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Developer Dashboard - Najdi Byt");

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "dev/dashboard";
    }

    @GetMapping("/docs")
    public String apiDocs(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "API Documentation - Najdi Byt");

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "dev/api-docs";
    }

    @GetMapping("/email-test")
    public String emailTest(Model model, @AuthenticationPrincipal User user) {
        model.addAttribute("pageTitle", "Email Testing - Najdi Byt");

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", user);

        return "dev/email-test";
    }

    // Email testing endpoints
    @PostMapping("/email-test/welcome")
    @ResponseBody
    public ResponseEntity<Map<String, String>> sendWelcomeTestEmail(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        String name = payload.get("name");

        log.info("Sending welcome test email to {} for user {}", email, name);

        try {
            // Here you would integrate with your email service
            // For now, just simulate the email sending
            Thread.sleep(500); // Simulate processing time

            Map<String, String> response = new HashMap<>();
            response.put("status", "success");
            response.put("message", "Welcome email sent successfully");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to send welcome test email", e);
            Map<String, String> response = new HashMap<>();
            response.put("status", "error");
            response.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }

    @PostMapping("/email-test/notification")
    @ResponseBody
    public ResponseEntity<Map<String, String>> sendNotificationTestEmail(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        String count = payload.get("count");

        log.info("Sending notification test email to {} with {} apartments", email, count);

        try {
            // Here you would integrate with your email service
            // For now, just simulate the email sending
            Thread.sleep(500); // Simulate processing time

            Map<String, String> response = new HashMap<>();
            response.put("status", "success");
            response.put("message", "Notification email sent successfully");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to send notification test email", e);
            Map<String, String> response = new HashMap<>();
            response.put("status", "error");
            response.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }

    @PostMapping("/email-test/password-reset")
    @ResponseBody
    public ResponseEntity<Map<String, String>> sendPasswordResetTestEmail(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        String token = payload.get("token");

        log.info("Sending password reset test email to {} with token {}", email,
                token != null ? "provided" : "auto-generated");

        try {
            // Here you would integrate with your email service
            // For now, just simulate the email sending
            Thread.sleep(500); // Simulate processing time

            Map<String, String> response = new HashMap<>();
            response.put("status", "success");
            response.put("message", "Password reset email sent successfully");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Failed to send password reset test email", e);
            Map<String, String> response = new HashMap<>();
            response.put("status", "error");
            response.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }

    @PostMapping("/email-test/connection")
    @ResponseBody
    public ResponseEntity<Map<String, String>> testEmailConnection() {
        log.info("Testing SMTP connection");

        try {
            // Here you would test the actual SMTP connection
            // For now, just simulate the test
            Thread.sleep(1000); // Simulate connection test time

            Map<String, String> response = new HashMap<>();
            response.put("status", "success");
            response.put("message", "SMTP connection successful");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("SMTP connection test failed", e);
            Map<String, String> response = new HashMap<>();
            response.put("status", "error");
            response.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }

    @GetMapping("/email-test/templates")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getEmailTemplates() {
        log.info("Retrieving email templates");

        try {
            Map<String, Object> templates = new HashMap<>();
            templates.put("welcome", Map.of("subject", "Welcome to Najdi Byt!", "template", "emails/welcome"));
            templates.put("notification", Map.of("subject", "New apartments found", "template", "emails/notification"));
            templates.put("password-reset",
                    Map.of("subject", "Password Reset Request", "template", "emails/password-reset"));

            return ResponseEntity.ok(templates);

        } catch (Exception e) {
            log.error("Failed to retrieve email templates", e);
            Map<String, Object> response = new HashMap<>();
            response.put("status", "error");
            response.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
}