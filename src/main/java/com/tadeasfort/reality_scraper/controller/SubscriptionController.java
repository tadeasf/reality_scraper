package com.tadeasfort.reality_scraper.controller;

import com.stripe.exception.StripeException;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.StripeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/subscription")
@RequiredArgsConstructor
@Slf4j
public class SubscriptionController {

    private final StripeService stripeService;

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
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to create checkout session. Please try again.");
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
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to create checkout session. Please try again.");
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
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to access subscription management. Please try again.");
            return "redirect:/dashboard/profile#subscription-management";
        } catch (IllegalStateException e) {
            log.error("User {} does not have a subscription to manage", user.getEmail());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "You don't have an active subscription to manage.");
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
                redirectAttributes.addFlashAttribute("errorMessage", "No active subscription found to cancel.");
                return "redirect:/dashboard";
            }

            stripeService.cancelSubscription(user);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Your subscription has been canceled. You will still have access until the end of your current billing period.");
            return "redirect:/dashboard";
        } catch (Exception e) {
            log.error("Failed to cancel subscription for user {}: {}", user.getEmail(), e.getMessage());
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Failed to cancel subscription. Please try again or contact support.");
            return "redirect:/dashboard";
        }
    }
}