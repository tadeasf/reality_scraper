package com.tadeasfort.reality_scraper.service;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.CustomerCollection;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeService {

    private final UserRepository userRepository;

    @Value("${stripe.api.key}")
    private String stripeApiKey;

    @Value("${stripe.webhook.secret}")
    private String webhookSecret;

    @Value("${stripe.price.monthly.id}")
    private String monthlyPriceId;

    @Value("${stripe.price.yearly.id}")
    private String yearlyPriceId;

    @Value("${stripe.success.url}")
    private String successUrl;

    @Value("${stripe.cancel.url}")
    private String cancelUrl;

    @PostConstruct
    public void init() {
        Stripe.apiKey = stripeApiKey;
    }

    /**
     * Create or get Stripe customer for user
     */
    @Transactional
    public String getOrCreateStripeCustomer(User user) throws StripeException {
        // If user already has a Stripe customer ID, return it
        if (user.getStripeCustomerId() != null) {
            return user.getStripeCustomerId();
        }

        // Check if a customer with this email already exists in Stripe
        Map<String, Object> customerParams = new HashMap<>();
        customerParams.put("email", user.getEmail());
        customerParams.put("limit", 1);

        CustomerCollection customers = Customer.list(customerParams);

        if (!customers.getData().isEmpty()) {
            // Found existing customer with this email
            Customer existingCustomer = customers.getData().get(0);

            // Update the user with this customer ID
            user.setStripeCustomerId(existingCustomer.getId());
            userRepository.save(user);

            log.info("Associated existing Stripe customer {} with user {}", existingCustomer.getId(), user.getEmail());
            return existingCustomer.getId();
        }

        // No existing customer found, create a new one
        CustomerCreateParams params = CustomerCreateParams.builder()
                .setEmail(user.getEmail())
                .setName(user.getFullName())
                .putMetadata("user_id", user.getId().toString())
                .build();

        Customer customer = Customer.create(params);

        user.setStripeCustomerId(customer.getId());
        userRepository.save(user);

        log.info("Created Stripe customer {} for user {}", customer.getId(), user.getEmail());
        return customer.getId();
    }

    /**
     * Create checkout session for subscription
     */
    public String createCheckoutSession(User user, boolean isYearly) throws StripeException {
        String customerId = getOrCreateStripeCustomer(user);
        String priceId = isYearly ? yearlyPriceId : monthlyPriceId;

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setCustomer(customerId)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setPrice(priceId)
                                .setQuantity(1L)
                                .build())
                .setAllowPromotionCodes(true)
                .putMetadata("user_id", user.getId().toString())
                .build();

        Session session = Session.create(params);
        log.info("Created checkout session {} for user {}", session.getId(), user.getEmail());

        return session.getUrl();
    }

    /**
     * Create customer portal session for subscription management
     */
    public String createCustomerPortalSession(User user) throws StripeException {
        if (user.getStripeCustomerId() == null) {
            throw new IllegalStateException("User does not have a Stripe customer ID");
        }

        com.stripe.param.billingportal.SessionCreateParams params = com.stripe.param.billingportal.SessionCreateParams
                .builder()
                .setCustomer(user.getStripeCustomerId())
                .setReturnUrl(successUrl)
                .build();

        com.stripe.model.billingportal.Session session = com.stripe.model.billingportal.Session.create(params);

        log.info("Created customer portal session for user {}", user.getEmail());
        return session.getUrl();
    }

    /**
     * Update user subscription status from Stripe webhook
     */
    @Transactional
    public void updateUserSubscription(String customerId, Subscription subscription) {
        User user = userRepository.findByStripeCustomerId(customerId)
                .orElseThrow(() -> new RuntimeException("User not found for Stripe customer: " + customerId));

        // Map Stripe subscription status to our enum
        User.SubscriptionStatus status = mapStripeStatus(subscription.getStatus());

        // Update all subscription-related fields
        user.setSubscriptionStatus(status);
        user.setSubscriptionId(subscription.getId());

        // Set current period end (when subscription will renew)
        if (subscription.getCurrentPeriodEnd() != null) {
            user.setSubscriptionCurrentPeriodEnd(
                    LocalDateTime.ofInstant(
                            Instant.ofEpochSecond(subscription.getCurrentPeriodEnd()),
                            java.time.ZoneId.systemDefault()));
        }

        // Set price ID from subscription items
        if (!subscription.getItems().getData().isEmpty()) {
            user.setSubscriptionPriceId(subscription.getItems().getData().get(0).getPrice().getId());
        }

        // For active subscriptions, ensure trial end date is null to avoid confusion
        if (status == User.SubscriptionStatus.ACTIVE) {
            user.setTrialEndDate(null);
        }

        userRepository.save(user);
        log.info("Updated subscription for user {} to status {} with renewal date {}",
                user.getEmail(),
                status,
                user.getSubscriptionCurrentPeriodEnd());
    }

    /**
     * Cancel user subscription
     */
    @Transactional
    public void cancelUserSubscription(String customerId) {
        User user = userRepository.findByStripeCustomerId(customerId)
                .orElseThrow(() -> new RuntimeException("User not found for Stripe customer: " + customerId));

        user.setSubscriptionStatus(User.SubscriptionStatus.CANCELED);
        user.setSubscriptionId(null);
        user.setSubscriptionCurrentPeriodEnd(null);
        user.setSubscriptionPriceId(null);

        userRepository.save(user);
        log.info("Canceled subscription for user {}", user.getEmail());
    }

    /**
     * Map Stripe subscription status to our enum
     */
    private User.SubscriptionStatus mapStripeStatus(String stripeStatus) {
        return switch (stripeStatus) {
            case "active" -> User.SubscriptionStatus.ACTIVE;
            case "past_due" -> User.SubscriptionStatus.PAST_DUE;
            case "canceled" -> User.SubscriptionStatus.CANCELED;
            case "unpaid" -> User.SubscriptionStatus.UNPAID;
            case "incomplete" -> User.SubscriptionStatus.INCOMPLETE;
            case "incomplete_expired" -> User.SubscriptionStatus.INCOMPLETE_EXPIRED;
            case "trialing" -> User.SubscriptionStatus.TRIAL;
            default -> User.SubscriptionStatus.NONE;
        };
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    /**
     * Cancel subscription for user
     */
    @Transactional
    public void cancelSubscription(User user) throws StripeException {
        if (user.getSubscriptionId() == null) {
            throw new IllegalStateException("User does not have an active subscription");
        }

        Subscription subscription = Subscription.retrieve(user.getSubscriptionId());
        subscription.cancel();

        // We don't immediately update user's subscription status to CANCELED
        // The webhook will handle this when Stripe confirms the cancellation
        // This ensures proper synchronization with Stripe's state
        log.info("Requested cancellation for subscription {} of user {}", user.getSubscriptionId(), user.getEmail());
    }
}