package com.tadeasfort.reality_scraper.controller;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionSchedule;
import com.stripe.model.checkout.Session;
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
            log.info("Received valid Stripe webhook event: {}", event.getType());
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

        // Get the event data object
        EventDataObjectDeserializer dataObjectDeserializer = event.getDataObjectDeserializer();

        if (!dataObjectDeserializer.getObject().isPresent()) {
            log.warn("Could not deserialize event data object for event type: {}", event.getType());
            return;
        }

        switch (event.getType()) {
            case "customer.subscription.created":
                handleSubscriptionCreated(event);
                break;
            case "customer.subscription.updated":
                handleSubscriptionUpdated(event);
                break;
            case "customer.subscription.deleted":
                handleSubscriptionDeleted(event);
                break;
            case "checkout.session.completed":
                handleCheckoutSessionCompleted(event);
                break;
            case "invoice.payment_succeeded":
                log.info("Payment succeeded for invoice: {}", event.getId());
                break;
            case "invoice.payment_failed":
                log.warn("Payment failed for invoice: {}", event.getId());
                break;
            default:
                log.info("Unhandled event type: {}", event.getType());
        }
    }

    private void handleCheckoutSessionCompleted(Event event) {
        try {
            Session session = (Session) event.getDataObjectDeserializer().getObject().orElse(null);
            if (session != null && "subscription".equals(session.getMode())) {
                log.info("Checkout session completed for subscription: {}", session.getSubscription());
                // The subscription will be handled by the subscription.created event
            }
        } catch (Exception e) {
            log.error("Error handling checkout session completed: {}", e.getMessage(), e);
        }
    }

    private void handleSubscriptionCreated(Event event) {
        try {
            Subscription subscription = (Subscription) event.getDataObjectDeserializer().getObject().orElse(null);
            if (subscription != null) {
                log.info("Subscription created: id={}, customer={}, status={}",
                        subscription.getId(), subscription.getCustomer(), subscription.getStatus());
                stripeService.updateUserSubscription(subscription.getCustomer(), subscription);
            }
        } catch (Exception e) {
            log.error("Error handling subscription created: {}", e.getMessage(), e);
        }
    }

    private void handleSubscriptionUpdated(Event event) {
        try {
            Subscription subscription = (Subscription) event.getDataObjectDeserializer().getObject().orElse(null);
            if (subscription != null) {
                log.info("Subscription updated: id={}, customer={}, status={}",
                        subscription.getId(), subscription.getCustomer(), subscription.getStatus());
                stripeService.updateUserSubscription(subscription.getCustomer(), subscription);
            }
        } catch (Exception e) {
            log.error("Error handling subscription updated: {}", e.getMessage(), e);
        }
    }

    private void handleSubscriptionDeleted(Event event) {
        try {
            Subscription subscription = (Subscription) event.getDataObjectDeserializer().getObject().orElse(null);
            if (subscription != null) {
                log.info("Subscription deleted: id={}, customer={}",
                        subscription.getId(), subscription.getCustomer());
                stripeService.cancelUserSubscription(subscription.getCustomer());
            }
        } catch (Exception e) {
            log.error("Error handling subscription deletion: {}", e.getMessage(), e);
        }
    }
}