package com.tadeasfort.reality_scraper.controller;

import java.time.LocalDateTime;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin API", description = "Endpoints for administrative tasks")
public class AdminController {

    private final UserService userService;
    private final MessageSource messageSource;

    /**
     * Admin dashboard
     */
    @GetMapping
    public String adminDashboard(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Admin Dashboard - Reality Scraper");
        model.addAttribute("user", user);
        return "admin/dashboard";
    }

    /**
     * Grant free subscription to a user
     */
    @Operation(summary = "Grant free subscription", description = "Grants a free premium subscription to a user by email")
    @PostMapping("/grant-subscription")
    @ResponseBody
    public ResponseEntity<?> grantFreeSubscription(
            @RequestParam("email") String email,
            @RequestParam(value = "months", defaultValue = "1") int months,
            @AuthenticationPrincipal User admin) {

        log.info("Admin {} attempting to grant {} month(s) free subscription to {}",
                admin.getEmail(), months, email);

        try {
            boolean granted = userService.grantFreeSubscription(email, months);

            if (granted) {
                String message = messageSource.getMessage("admin.subscription.granted",
                        new Object[] { email, months }, LocaleContextHolder.getLocale());

                log.info("Free subscription granted: {} month(s) for {}", months, email);
                return ResponseEntity.ok().body(new SubscriptionResponse(true, message));
            } else {
                String message = messageSource.getMessage("admin.subscription.user.not.found",
                        new Object[] { email }, LocaleContextHolder.getLocale());

                log.warn("Free subscription not granted - user not found: {}", email);
                return ResponseEntity.badRequest().body(new SubscriptionResponse(false, message));
            }
        } catch (Exception e) {
            log.error("Error granting free subscription to {}: {}", email, e.getMessage(), e);

            String message = messageSource.getMessage("admin.subscription.error",
                    null, LocaleContextHolder.getLocale());
            return ResponseEntity.internalServerError()
                    .body(new SubscriptionResponse(false, message + ": " + e.getMessage()));
        }
    }

    /**
     * Response object for subscription operations
     */
    private record SubscriptionResponse(boolean success, String message) {
    }
}