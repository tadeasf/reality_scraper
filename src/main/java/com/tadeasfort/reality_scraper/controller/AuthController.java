package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.dto.LoginDto;
import com.tadeasfort.reality_scraper.dto.PasswordResetDto;
import com.tadeasfort.reality_scraper.dto.RegistrationDto;
import com.tadeasfort.reality_scraper.service.UserService;
import io.github.wimdeblauwe.htmx.spring.boot.mvc.HxRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;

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

        model.addAttribute("pageTitle", "Login - Reality Scraper");
        model.addAttribute("loginDto", new LoginDto());

        if (error != null) {
            if (message != null && !message.trim().isEmpty()) {
                model.addAttribute("error", message);
            } else {
                model.addAttribute("error", "Invalid email or password. Please try again.");
            }
        }
        if (logout != null) {
            model.addAttribute("message", "You have been logged out successfully.");
        }
        if (verified != null) {
            model.addAttribute("success", "Email verified successfully! You can now log in.");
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

        model.addAttribute("pageTitle", "Register - Reality Scraper");
        model.addAttribute("registrationDto", new RegistrationDto());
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
            if (isHtmxRequest) {
                model.addAttribute("registrationDto", registrationDto);
                return new ModelAndView("auth/register :: registration-form");
            } else {
                model.addAttribute("pageTitle", "Register - Reality Scraper");
                return new ModelAndView("auth/register");
            }
        }

        try {
            userService.registerUser(registrationDto);

            if (isHtmxRequest) {
                // For HTMX requests, use HX-Redirect header to trigger client-side redirect
                response.setHeader("HX-Redirect",
                        "/auth/login?success=Registration successful! Please check your email to verify your account before signing in.");
                return new ModelAndView();
            } else {
                redirectAttributes.addFlashAttribute("success",
                        "Registration successful! Please check your email to verify your account before signing in.");
                return new ModelAndView("redirect:/auth/login");
            }
        } catch (Exception e) {
            log.error("Registration failed", e);
            model.addAttribute("error", e.getMessage());

            if (isHtmxRequest) {
                model.addAttribute("registrationDto", registrationDto);
                return new ModelAndView("auth/register :: registration-form");
            } else {
                model.addAttribute("pageTitle", "Register - Reality Scraper");
                return new ModelAndView("auth/register");
            }
        }
    }

    @GetMapping("/register-success")
    public String registerSuccessPage(Model model) {
        model.addAttribute("pageTitle", "Registration Successful - Reality Scraper");
        return "auth/register-success";
    }

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam("token") String token,
            Model model,
            RedirectAttributes redirectAttributes) {

        try {
            boolean verified = userService.verifyEmail(token);
            if (verified) {
                redirectAttributes.addFlashAttribute("verified", "true");
                return "redirect:/auth/login";
            } else {
                model.addAttribute("error", "Invalid or expired verification token.");
                model.addAttribute("pageTitle", "Email Verification Failed - Reality Scraper");
                return "auth/verify-error";
            }
        } catch (Exception e) {
            log.error("Email verification failed", e);
            model.addAttribute("error", "Email verification failed. Please try again.");
            model.addAttribute("pageTitle", "Email Verification Failed - Reality Scraper");
            return "auth/verify-error";
        }
    }

    @PostMapping("/resend-verification")
    @HxRequest
    public ModelAndView resendVerification(@RequestParam("email") String email, Model model) {
        try {
            userService.resendVerificationEmail(email);
            model.addAttribute("success", "Verification email sent! Please check your inbox.");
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
        model.addAttribute("pageTitle", "Password Reset Sent - Reality Scraper");

        if (success != null) {
            model.addAttribute("success", success);
        }

        return "auth/forgot-password-success";
    }

    @GetMapping("/reset-password")
    public String resetPasswordPage(@RequestParam("token") String token, Model model) {
        model.addAttribute("pageTitle", "Reset Password - Reality Scraper");
        model.addAttribute("token", token);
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
                redirectAttributes.addFlashAttribute("success", "Password reset successfully! You can now log in.");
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
}