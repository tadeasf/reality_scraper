package com.tadeasfort.reality_scraper.controller;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.Subscription;
import com.stripe.net.Webhook;
import com.tadeasfort.reality_scraper.service.StripeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/webhook/stripe")
@RequiredArgsConstructor
@Slf4j
public class StripeWebhookController {

    private final StripeService stripeService;

    @PostMapping
    public ResponseEntity<String> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String sigHeader) {

        Event event;

        try {
            // Verify webhook signature
            event = Webhook.constructEvent(payload, sigHeader, stripeService.getWebhookSecret());
        } catch (SignatureVerificationException e) {
            log.error("Invalid Stripe webhook signature: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid signature");
        }

        // Handle the event asynchronously to ensure quick response
        try {
            handleEventAsync(event);
            return ResponseEntity.ok("Success");
        } catch (Exception e) {
            log.error("Error processing Stripe webhook event {}: {}", event.getType(), e.getMessage(), e);
            // Still return 200 to prevent Stripe from retrying
            return ResponseEntity.ok("Error logged");
        }
    }

    private void handleEventAsync(Event event) {
        log.info("Processing Stripe webhook event: {}", event.getType());

        switch (event.getType()) {
            case "customer.subscription.created":
            case "customer.subscription.updated":
                handleSubscriptionEvent(event);
                break;
            case "customer.subscription.deleted":
                handleSubscriptionDeleted(event);
                break;
            case "invoice.payment_succeeded":
                log.info("Payment succeeded for subscription");
                break;
            case "invoice.payment_failed":
                log.warn("Payment failed for subscription");
                break;
            default:
                log.info("Unhandled event type: {}", event.getType());
        }
    }

    private void handleSubscriptionEvent(Event event) {
        try {
            Subscription subscription = (Subscription) event.getDataObjectDeserializer().getObject().orElse(null);
            if (subscription != null) {
                stripeService.updateUserSubscription(subscription.getCustomer(), subscription);
            }
        } catch (Exception e) {
            log.error("Error handling subscription event: {}", e.getMessage(), e);
        }
    }

    private void handleSubscriptionDeleted(Event event) {
        try {
            Subscription subscription = (Subscription) event.getDataObjectDeserializer().getObject().orElse(null);
            if (subscription != null) {
                stripeService.cancelUserSubscription(subscription.getCustomer());
            }
        } catch (Exception e) {
            log.error("Error handling subscription deletion: {}", e.getMessage(), e);
        }
    }
}