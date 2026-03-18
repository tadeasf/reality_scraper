package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.dto.LoginDto;
import com.tadeasfort.reality_scraper.dto.PasswordResetDto;
import com.tadeasfort.reality_scraper.dto.RegistrationDto;
import com.tadeasfort.reality_scraper.service.UserService;
import com.tadeasfort.reality_scraper.service.StripeService;
import io.github.wimdeblauwe.htmx.spring.boot.mvc.HxRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;
    private final StripeService stripeService;
    private final MessageSource messageSource;

    @GetMapping("/login")
    public String loginPage(@RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "message", required = false) String message,
            @RequestParam(value = "logout", required = false) String logout,
            @RequestParam(value = "verified", required = false) String verified,
            @RequestParam(value = "success", required = false) String success,
            Model model, Authentication authentication) {

        // Redirect logged-in users to dashboard (except when logging out)
        if (authentication != null && authentication.isAuthenticated() &&
                !authentication.getName().equals("anonymousUser") && logout == null) {
            return "redirect:/dashboard";
        }

        model.addAttribute("pageTitle", "Login - Najdi Byt");
        model.addAttribute("loginDto", new LoginDto());

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", null); // No authenticated user on login page

        if (error != null) {
            if (message != null && !message.trim().isEmpty()) {
                model.addAttribute("error", message);
            } else {
                String errorMessage = messageSource.getMessage("auth.login.invalid", null,
                        LocaleContextHolder.getLocale());
                model.addAttribute("error", errorMessage);
            }
        }
        if (logout != null) {
            String logoutMessage = messageSource.getMessage("auth.login.logout", null, LocaleContextHolder.getLocale());
            model.addAttribute("message", logoutMessage);
        }
        if (verified != null) {
            String verifiedMessage = messageSource.getMessage("auth.verify.success", null,
                    LocaleContextHolder.getLocale());
            model.addAttribute("success", verifiedMessage);
        }
        if (success != null) {
            model.addAttribute("success", success);
        }

        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Model model, Authentication authentication) {
        // Redirect logged-in users to dashboard
        if (authentication != null && authentication.isAuthenticated() &&
                !authentication.getName().equals("anonymousUser")) {
            return "redirect:/dashboard";
        }

        model.addAttribute("pageTitle", "Register - Najdi Byt");
        model.addAttribute("registrationDto", new RegistrationDto());

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", null); // No authenticated user on register page

        return "auth/register";
    }

    @PostMapping("/register")
    public ModelAndView register(@Valid @ModelAttribute RegistrationDto registrationDto,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request,
            HttpServletResponse response) {

        boolean isHtmxRequest = request.getHeader("HX-Request") != null;

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Register - Najdi Byt");
            if (isHtmxRequest) {
                return new ModelAndView("auth/register :: registration-form");
            } else {
                return new ModelAndView("auth/register");
            }
        }

        try {
            userService.registerUser(registrationDto);

            String successMessage = messageSource.getMessage("auth.register.success", null,
                    LocaleContextHolder.getLocale());

            if (isHtmxRequest) {
                // For HTMX requests, use HX-Redirect header to trigger client-side redirect
                response.setHeader("HX-Redirect",
                        "/auth/login?success=" + java.net.URLEncoder.encode(successMessage, "UTF-8"));
                return null; // Return null to prevent further template processing
            } else {
                redirectAttributes.addFlashAttribute("success", successMessage);
                return new ModelAndView("redirect:/auth/login");
            }

        } catch (Exception e) {
            log.error("Registration failed for {}: {}", registrationDto.getEmail(), e.getMessage());
            model.addAttribute("error", e.getMessage());
            model.addAttribute("pageTitle", "Register - Najdi Byt");

            if (isHtmxRequest) {
                return new ModelAndView("auth/register :: registration-form");
            } else {
                return new ModelAndView("auth/register");
            }
        }
    }

    @GetMapping("/logout")
    public String logout() {
        return "auth/logout";
    }

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam("token") String token,
            Model model,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request,
            HttpServletResponse response) {

        try {
            boolean verified = userService.verifyEmail(token);
            if (verified) {
                // Update the authentication context if user is currently logged in
                Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
                if (currentAuth != null && currentAuth.isAuthenticated() &&
                        !currentAuth.getName().equals("anonymousUser")) {

                    // Refresh the user data in the authentication context
                    com.tadeasfort.reality_scraper.model.User updatedUser = userService
                            .findByEmail(currentAuth.getName()).orElse(null);
                    if (updatedUser != null) {
                        Authentication newAuth = new UsernamePasswordAuthenticationToken(
                                updatedUser,
                                currentAuth.getCredentials(),
                                currentAuth.getAuthorities());
                        SecurityContextHolder.getContext().setAuthentication(newAuth);

                        // Update the session
                        HttpSession session = request.getSession(false);
                        if (session != null) {
                            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                                    SecurityContextHolder.getContext());
                        }
                    }
                }

                redirectAttributes.addFlashAttribute("verified", "true");
                return "redirect:/auth/login";
            } else {
                model.addAttribute("error", "Invalid or expired verification token.");
                model.addAttribute("pageTitle", "Email Verification Failed - Reality Scraper");

                // Add directPortalUrl for subscription management
                model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
                model.addAttribute("user", null);

                return "auth/verify-error";
            }
        } catch (Exception e) {
            log.error("Email verification failed", e);
            model.addAttribute("error", "Email verification failed. Please try again.");
            model.addAttribute("pageTitle", "Email Verification Failed - Reality Scraper");

            // Add directPortalUrl for subscription management
            model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
            model.addAttribute("user", null);

            return "auth/verify-error";
        }
    }

    @PostMapping("/resend-verification")
    @HxRequest
    public ModelAndView resendVerification(@RequestParam("email") String email, Model model) {
        try {
            userService.resendVerificationEmail(email);
            String successMessage = messageSource.getMessage("auth.verify.email.sent", null,
                    LocaleContextHolder.getLocale());
            model.addAttribute("success", successMessage);
            return new ModelAndView("fragments/messages :: success-message");
        } catch (Exception e) {
            log.error("Failed to resend verification email", e);
            model.addAttribute("error", e.getMessage());
            return new ModelAndView("fragments/messages :: error-message");
        }
    }

    @GetMapping("/forgot-password")
    public String forgotPasswordPage(Model model) {
        model.addAttribute("pageTitle", "Forgot Password - Reality Scraper");
        model.addAttribute("passwordResetDto", new PasswordResetDto());

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", null);

        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public ModelAndView forgotPassword(@Valid @ModelAttribute PasswordResetDto passwordResetDto,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request,
            HttpServletResponse response) {

        boolean isHtmxRequest = request.getHeader("HX-Request") != null;

        if (bindingResult.hasErrors()) {
            if (isHtmxRequest) {
                model.addAttribute("passwordResetDto", passwordResetDto);
                return new ModelAndView("auth/forgot-password :: reset-form");
            } else {
                model.addAttribute("pageTitle", "Forgot Password - Reality Scraper");
                return new ModelAndView("auth/forgot-password");
            }
        }

        try {
            userService.initiatePasswordReset(passwordResetDto.getEmail());
            if (isHtmxRequest) {
                // For HTMX requests, use HX-Redirect header to trigger client-side redirect
                response.setHeader("HX-Redirect",
                        "/auth/forgot-password-success?success=If an account with that email exists, you will receive a password reset link.");
                return new ModelAndView();
            } else {
                redirectAttributes.addFlashAttribute("success",
                        "If an account with that email exists, you will receive a password reset link.");
                return new ModelAndView("redirect:/auth/forgot-password-success");
            }
        } catch (Exception e) {
            log.error("Password reset failed", e);
            model.addAttribute("error", "An error occurred. Please try again.");

            if (isHtmxRequest) {
                model.addAttribute("passwordResetDto", passwordResetDto);
                return new ModelAndView("auth/forgot-password :: reset-form");
            } else {
                model.addAttribute("pageTitle", "Forgot Password - Reality Scraper");
                return new ModelAndView("auth/forgot-password");
            }
        }
    }

    @GetMapping("/forgot-password-success")
    public String forgotPasswordSuccessPage(@RequestParam(value = "success", required = false) String success,
            Model model) {
        model.addAttribute("pageTitle", "Password Reset Email Sent - Reality Scraper");

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", null);

        if (success != null) {
            model.addAttribute("success", success);
        }

        return "auth/forgot-password-success";
    }

    @GetMapping("/reset-password")
    public String resetPasswordPage(@RequestParam("token") String token, Model model) {
        model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
        model.addAttribute("token", token);

        // Add directPortalUrl for subscription management
        model.addAttribute("directPortalUrl", stripeService.getDirectCustomerPortalUrl());
        model.addAttribute("user", null);

        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String resetPassword(@RequestParam("token") String token,
            @RequestParam("newPassword") String newPassword,
            @RequestParam("confirmPassword") String confirmPassword,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match.");
            model.addAttribute("token", token);
            model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
            return "auth/reset-password";
        }

        if (newPassword.length() < 8) {
            model.addAttribute("error", "Password must be at least 8 characters long.");
            model.addAttribute("token", token);
            model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
            return "auth/reset-password";
        }

        try {
            boolean reset = userService.resetPassword(token, newPassword);
            if (reset) {
                String successMessage = messageSource.getMessage("auth.reset.success", null,
                        LocaleContextHolder.getLocale());
                redirectAttributes.addFlashAttribute("success", successMessage);
                return "redirect:/auth/login";
            } else {
                model.addAttribute("error", "Invalid or expired password reset token.");
                model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
                return "auth/reset-password-error";
            }
        } catch (Exception e) {
            log.error("Password reset failed", e);
            model.addAttribute("error", "Password reset failed. Please try again.");
            model.addAttribute("token", token);
            model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
            return "auth/reset-password";
        }
    }

    @PostMapping("/login")
    public ModelAndView processLogin(@Valid @ModelAttribute LoginDto loginDto,
            BindingResult bindingResult,
            Model model,
            HttpServletRequest request,
            HttpServletResponse response) {

        boolean isHtmxRequest = request.getHeader("HX-Request") != null;

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Login - Najdi Byt");
            if (isHtmxRequest) {
                return new ModelAndView("auth/login :: login-form");
            } else {
                return new ModelAndView("auth/login");
            }
        }

        // Let Spring Security handle the actual authentication
        // This method should not interfere with Spring Security's authentication
        // process
        // If we reach here during an HTMX request, it means authentication will be
        // handled by Spring Security

        if (isHtmxRequest) {
            // Return empty response for HTMX - Spring Security will handle the redirect
            return new ModelAndView();
        }

        return new ModelAndView("auth/login");
    }
}