package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@Slf4j
public class MainController {

    private final EmailService emailService;

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("pageTitle", "Najdi Byt - Find Your Perfect Flat in Prague");
        return "index";
    }

    @GetMapping("/home")
    public String homeAlias(Model model) {
        return home(model);
    }

    @GetMapping("/about")
    public String about(Model model) {
        model.addAttribute("pageTitle", "About - Najdi Byt");
        return "about";
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        model.addAttribute("pageTitle", "Contact - Najdi Byt");
        return "contact";
    }

    @GetMapping("/privacy")
    public String privacy(Model model) {
        model.addAttribute("pageTitle", "Privacy Policy - Najdi Byt");
        return "privacy";
    }

    @GetMapping("/help")
    public String help(Model model) {
        model.addAttribute("pageTitle", "Help Center - Najdi Byt");
        return "help";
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

    @GetMapping("/health/email")
    public ResponseEntity<String> emailHealth() {
        boolean isHealthy = emailService.testEmailConfiguration();
        if (isHealthy) {
            return ResponseEntity.ok("Email configuration is healthy");
        } else {
            return ResponseEntity.status(500).body("Email configuration failed");
        }
    }
}