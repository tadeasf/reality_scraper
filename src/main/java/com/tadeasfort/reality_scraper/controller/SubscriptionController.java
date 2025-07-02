package com.tadeasfort.reality_scraper.controller;

import com.stripe.exception.StripeException;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.StripeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Locale;

@Controller
@RequestMapping("/subscription")
@RequiredArgsConstructor
@Slf4j
public class SubscriptionController {

    private final StripeService stripeService;
    private final MessageSource messageSource;

    /**
     * Create Stripe checkout session for monthly subscription
     */
    @PostMapping("/checkout/monthly")
    public String createMonthlyCheckout(@AuthenticationPrincipal User user,
            RedirectAttributes redirectAttributes) {
        try {
            String checkoutUrl = stripeService.createCheckoutSession(user, false);
            return "redirect:" + checkoutUrl;
        } catch (StripeException e) {
            log.error("Failed to create monthly checkout session for user {}: {}", user.getEmail(), e.getMessage());

            // Get localized error message
            Locale locale = LocaleContextHolder.getLocale();
            String errorMessage = messageSource.getMessage("subscription.checkout.failed", null, locale);

            redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
            return "redirect:/dashboard";
        }
    }

    /**
     * Create Stripe checkout session for yearly subscription
     */
    @PostMapping("/checkout/yearly")
    public String createYearlyCheckout(@AuthenticationPrincipal User user,
            RedirectAttributes redirectAttributes) {
        try {
            String checkoutUrl = stripeService.createCheckoutSession(user, true);
            return "redirect:" + checkoutUrl;
        } catch (StripeException e) {
            log.error("Failed to create yearly checkout session for user {}: {}", user.getEmail(), e.getMessage());

            // Get localized error message
            Locale locale = LocaleContextHolder.getLocale();
            String errorMessage = messageSource.getMessage("subscription.checkout.failed", null, locale);

            redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
            return "redirect:/dashboard";
        }
    }

    /**
     * Create customer portal session for subscription management
     */
    @PostMapping("/manage")
    public String manageSubscription(@AuthenticationPrincipal User user,
            RedirectAttributes redirectAttributes) {
        try {
            // Ensure we have the latest subscription data from Stripe
            stripeService.syncUserSubscription(user);

            String portalUrl = stripeService.createCustomerPortalSession(user);
            return "redirect:" + portalUrl;
        } catch (StripeException e) {
            log.error("Failed to create customer portal session for user {}: {}", user.getEmail(), e.getMessage());

            // Get localized error message
            Locale locale = LocaleContextHolder.getLocale();
            String errorMessage = messageSource.getMessage("subscription.portal.failed", null, locale);

            redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
            return "redirect:/dashboard/profile#subscription-management";
        } catch (IllegalStateException e) {
            log.error("User {} does not have a subscription to manage", user.getEmail());

            // Get localized error message
            Locale locale = LocaleContextHolder.getLocale();
            String errorMessage = messageSource.getMessage("subscription.no.active", null, locale);

            redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
            return "redirect:/dashboard/profile#subscription-management";
        }
    }

    /**
     * Cancel user subscription
     */
    @PostMapping("/cancel")
    public String cancelSubscription(@AuthenticationPrincipal User user,
            RedirectAttributes redirectAttributes) {
        try {
            if (user.getSubscriptionId() == null) {
                // Get localized error message
                Locale locale = LocaleContextHolder.getLocale();
                String errorMessage = messageSource.getMessage("subscription.no.active", null, locale);

                redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
                return "redirect:/dashboard";
            }

            stripeService.cancelSubscription(user);

            // Get localized success message
            Locale locale = LocaleContextHolder.getLocale();
            String successMessage = messageSource.getMessage("subscription.cancel.success", null, locale);

            redirectAttributes.addFlashAttribute("successMessage", successMessage);
            return "redirect:/dashboard";
        } catch (Exception e) {
            log.error("Failed to cancel subscription for user {}: {}", user.getEmail(), e.getMessage());

            // Get localized error message
            Locale locale = LocaleContextHolder.getLocale();
            String errorMessage = messageSource.getMessage("subscription.cancel.failed", null, locale);

            redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
            return "redirect:/dashboard";
        }
    }
}