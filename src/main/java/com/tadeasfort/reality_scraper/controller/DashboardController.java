package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@Controller
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final UserService userService;

    @GetMapping
    public String dashboard(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Dashboard - Reality Scraper");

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
        model.addAttribute("pageTitle", "Profile - Reality Scraper");
        model.addAttribute("user", user);
        return "dashboard/profile";
    }

    @GetMapping("/preferences")
    public String preferences(@AuthenticationPrincipal User user, Model model) {
        model.addAttribute("pageTitle", "Preferences - Reality Scraper");

        // Fetch user with eagerly loaded preferences to avoid
        // LazyInitializationException
        User userWithPreferences = userService.findByIdWithPreferences(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);
        model.addAttribute("flatTypes", User.FlatType.values());
        model.addAttribute("districts", User.PragueDistrict.values());
        return "dashboard/preferences";
    }

    @PostMapping("/preferences")
    public String updatePreferences(@AuthenticationPrincipal User user,
            @RequestParam(value = "flatTypes", required = false) Set<User.FlatType> flatTypes,
            @RequestParam(value = "districts", required = false) Set<User.PragueDistrict> districts,
            @RequestParam(value = "minPrice", required = false) Integer minPrice,
            @RequestParam(value = "maxPrice", required = false) Integer maxPrice,
            @RequestParam(value = "notificationsEnabled", defaultValue = "false") boolean notificationsEnabled,
            Model model) {

        try {
            userService.updateUserPreferences(user, flatTypes, districts, minPrice, maxPrice, notificationsEnabled);
            model.addAttribute("success", "Preferences updated successfully!");
        } catch (Exception e) {
            model.addAttribute("error", "Failed to update preferences: " + e.getMessage());
        }

        model.addAttribute("pageTitle", "Preferences - Reality Scraper");

        // Fetch updated user with eagerly loaded preferences
        User userWithPreferences = userService.findByIdWithPreferences(user.getId())
                .orElse(user);

        model.addAttribute("user", userWithPreferences);
        model.addAttribute("flatTypes", User.FlatType.values());
        model.addAttribute("districts", User.PragueDistrict.values());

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

        model.addAttribute("pageTitle", "Profile - Reality Scraper");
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
            model.addAttribute("pageTitle", "Profile - Reality Scraper");
            model.addAttribute("user", user);
            return "dashboard/profile";
        }

        if (newPassword.length() < 8) {
            model.addAttribute("passwordError", "Password must be at least 8 characters long.");
            model.addAttribute("pageTitle", "Profile - Reality Scraper");
            model.addAttribute("user", user);
            return "dashboard/profile";
        }

        try {
            userService.changePassword(user, currentPassword, newPassword);
            model.addAttribute("passwordSuccess", "Password changed successfully!");
        } catch (Exception e) {
            model.addAttribute("passwordError", "Failed to change password: " + e.getMessage());
        }

        model.addAttribute("pageTitle", "Profile - Reality Scraper");
        model.addAttribute("user", user);

        return "dashboard/profile";
    }
}