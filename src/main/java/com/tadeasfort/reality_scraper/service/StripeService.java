package com.tadeasfort.reality_scraper.service;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.CustomerCollection;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionCollection;
import com.stripe.model.checkout.Session;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.SubscriptionListParams;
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
import java.util.Optional;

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

    @Value("${stripe.portal.return.url}")
    private String portalReturnUrl;

    @Value("${stripe.portal.direct.url}")
    private String portalDirectUrl;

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
                .setReturnUrl(portalReturnUrl)
                .build();

        com.stripe.model.billingportal.Session session = com.stripe.model.billingportal.Session.create(params);

        log.info("Created customer portal session for user {}", user.getEmail());
        return session.getUrl();
    }

    /**
     * Create customer portal session with advanced configuration
     * This provides more options for subscription management
     */
    public String createAdvancedCustomerPortalSession(User user) throws StripeException {
        if (user.getStripeCustomerId() == null) {
            throw new IllegalStateException("User does not have a Stripe customer ID");
        }

        // Create the session with basic configuration
        com.stripe.param.billingportal.SessionCreateParams params = com.stripe.param.billingportal.SessionCreateParams
                .builder()
                .setCustomer(user.getStripeCustomerId())
                .setReturnUrl(portalReturnUrl)
                .build();

        com.stripe.model.billingportal.Session session = com.stripe.model.billingportal.Session.create(params);

        log.info("Created advanced customer portal session for user {}", user.getEmail());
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
        } else if (status == User.SubscriptionStatus.TRIAL) {
            // For trial subscriptions, set trial end date if available
            if (subscription.getTrialEnd() != null) {
                user.setTrialEndDate(
                        LocalDateTime.ofInstant(
                                Instant.ofEpochSecond(subscription.getTrialEnd()),
                                java.time.ZoneId.systemDefault()));
            }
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
        switch (stripeStatus) {
            case "active":
                return User.SubscriptionStatus.ACTIVE;
            case "past_due":
                return User.SubscriptionStatus.PAST_DUE;
            case "canceled":
                return User.SubscriptionStatus.CANCELED;
            case "unpaid":
                return User.SubscriptionStatus.UNPAID;
            case "incomplete":
                return User.SubscriptionStatus.INCOMPLETE;
            case "incomplete_expired":
                return User.SubscriptionStatus.INCOMPLETE_EXPIRED;
            case "trialing":
                return User.SubscriptionStatus.TRIAL;
            default:
                return User.SubscriptionStatus.NONE;
        }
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

    /**
     * Retrieve subscription details for a user
     * This can be used to sync subscription data from Stripe to our database
     */
    @Transactional
    public Optional<Subscription> retrieveSubscription(User user) {
        try {
            // First check if we already have a subscription ID
            if (user.getSubscriptionId() != null) {
                try {
                    Subscription subscription = Subscription.retrieve(user.getSubscriptionId());
                    return Optional.of(subscription);
                } catch (StripeException e) {
                    log.warn("Failed to retrieve subscription by ID for user {}: {}", user.getEmail(), e.getMessage());
                    // Continue to try other methods
                }
            }

            // If we have a customer ID but no subscription ID, look up subscriptions for
            // the customer
            if (user.getStripeCustomerId() != null) {
                try {
                    SubscriptionListParams params = SubscriptionListParams.builder()
                            .setCustomer(user.getStripeCustomerId())
                            .setStatus(SubscriptionListParams.Status.ALL)
                            .setLimit(1L)
                            .build();

                    SubscriptionCollection subscriptions = Subscription.list(params);

                    if (!subscriptions.getData().isEmpty()) {
                        Subscription subscription = subscriptions.getData().get(0);

                        // Update user with subscription details
                        updateUserSubscription(user.getStripeCustomerId(), subscription);

                        return Optional.of(subscription);
                    }
                } catch (StripeException e) {
                    log.error("Failed to list subscriptions for user {}: {}", user.getEmail(), e.getMessage());
                }
            }

            return Optional.empty();
        } catch (Exception e) {
            log.error("Error retrieving subscription for user {}: {}", user.getEmail(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Sync user subscription data with Stripe
     * This method can be called periodically or when we need to ensure subscription
     * data is up to date
     */
    @Transactional
    public void syncUserSubscription(User user) {
        try {
            Optional<Subscription> subscriptionOpt = retrieveSubscription(user);

            if (subscriptionOpt.isPresent()) {
                Subscription subscription = subscriptionOpt.get();
                updateUserSubscription(user.getStripeCustomerId(), subscription);
                log.info("Synced subscription data for user {}: status={}, id={}",
                        user.getEmail(), subscription.getStatus(), subscription.getId());
            } else if (user.getSubscriptionStatus() != User.SubscriptionStatus.NONE &&
                    user.getSubscriptionStatus() != User.SubscriptionStatus.CANCELED) {
                // If we couldn't find a subscription but user has subscription status, reset it
                log.warn("No subscription found for user {} with status {}, resetting subscription data",
                        user.getEmail(), user.getSubscriptionStatus());

                // Only reset if not in TRIAL status (which might be our internal trial)
                if (user.getSubscriptionStatus() != User.SubscriptionStatus.TRIAL || user.getSubscriptionId() != null) {
                    user.setSubscriptionStatus(User.SubscriptionStatus.NONE);
                    user.setSubscriptionId(null);
                    user.setSubscriptionCurrentPeriodEnd(null);
                    user.setSubscriptionPriceId(null);
                    userRepository.save(user);
                }
            }
        } catch (Exception e) {
            log.error("Error syncing subscription for user {}: {}", user.getEmail(), e.getMessage());
        }
    }

    /**
     * Get direct customer portal URL if configured
     */
    public String getDirectCustomerPortalUrl() {
        return portalDirectUrl != null && !portalDirectUrl.isEmpty() ? portalDirectUrl : null;
    }
}