package com.tadeasfort.reality_scraper.controller;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/dev")
@RequiredArgsConstructor
@Slf4j
@Hidden // Hide from Swagger documentation
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "dev")
public class DevController {

    @GetMapping("/docs")
    public String apiDocs(Model model) {
        model.addAttribute("pageTitle", "API Documentation - Reality Scraper");
        return "dev/api-docs";
    }

    @GetMapping("/email-test")
    public String emailTest(Model model) {
        model.addAttribute("pageTitle", "Email Testing - Reality Scraper");
        return "dev/email-test";
    }
}