package com.tadeasfort.reality_scraper.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@EqualsAndHashCode(of = "id")
@ToString(exclude = { "preferredFlatTypes", "preferredDistricts", "additionalEmails", "preferredBuildingTypes",
        "preferredBuildingConditions", "preferredEnergyClasses" })
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    @Email(message = "Please provide a valid email address")
    @NotBlank(message = "Email is required")
    private String email;

    @Column(nullable = false)
    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters long")
    private String password;

    @Column(name = "first_name")
    @NotBlank(message = "First name is required")
    private String firstName;

    @Column(name = "last_name")
    @NotBlank(message = "Last name is required")
    private String lastName;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "account_non_expired", nullable = false)
    private boolean accountNonExpired = true;

    @Column(name = "account_non_locked", nullable = false)
    private boolean accountNonLocked = true;

    @Column(name = "credentials_non_expired", nullable = false)
    private boolean credentialsNonExpired = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.USER;

    // Basic flat preferences
    @ElementCollection(targetClass = FlatType.class, fetch = FetchType.EAGER)
    @Enumerated(EnumType.STRING)
    @CollectionTable(name = "user_flat_types", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "flat_type")
    private Set<FlatType> preferredFlatTypes;

    @ElementCollection(targetClass = PragueDistrict.class, fetch = FetchType.EAGER)
    @Enumerated(EnumType.STRING)
    @CollectionTable(name = "user_districts", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "district")
    private Set<PragueDistrict> preferredDistricts;

    @Column(name = "min_price")
    private Integer minPrice;

    @Column(name = "max_price")
    private Integer maxPrice;

    // Amenity preferences
    @Column(name = "requires_elevator")
    private Boolean requiresElevator;

    @Column(name = "requires_parking")
    private Boolean requiresParking;

    @Column(name = "requires_cellar")
    private Boolean requiresCellar;

    @Column(name = "requires_balcony")
    private Boolean requiresBalcony;

    @Column(name = "requires_terrace")
    private Boolean requiresTerrace;

    @Column(name = "requires_garden")
    private Boolean requiresGarden;

    @Column(name = "requires_furnished")
    private Boolean requiresFurnished;

    // Building preferences
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_building_types", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "building_type", length = 100)
    private Set<String> preferredBuildingTypes = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_building_conditions", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "building_condition", length = 100)
    private Set<String> preferredBuildingConditions = new HashSet<>();

    @Column(name = "min_year_built")
    private Integer minYearBuilt;

    @Column(name = "max_year_built")
    private Integer maxYearBuilt;

    // Floor preferences
    @Column(name = "min_floor")
    private Integer minFloor;

    @Column(name = "max_floor")
    private Integer maxFloor;

    // Financial preferences
    @Column(name = "max_utility_fees")
    private Integer maxUtilityFees;

    @Column(name = "max_security_deposit")
    private Integer maxSecurityDeposit;

    // Energy efficiency preferences
    @ElementCollection(fetch = FetchType.EAGER)
    @Enumerated(EnumType.STRING)
    @CollectionTable(name = "user_preferred_energy_classes", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "energy_class")
    private Set<String> preferredEnergyClasses = new HashSet<>();

    @Column(name = "notifications_enabled", nullable = false)
    private boolean notificationsEnabled = true;

    @ElementCollection
    @CollectionTable(name = "user_additional_emails", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "email", length = 100)
    private Set<String> additionalEmails = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // Cookie consent fields
    @Column(name = "cookie_consent_given")
    private Boolean cookieConsentGiven = false;

    @Column(name = "cookie_consent_date")
    private LocalDateTime cookieConsentDate;

    @Column(name = "cookie_preferences_consent")
    private Boolean cookiePreferencesConsent = false;

    @Column(name = "cookie_analytics_consent")
    private Boolean cookieAnalyticsConsent = false;

    @Column(name = "cookie_marketing_consent")
    private Boolean cookieMarketingConsent = false;

    @Column(name = "cookie_consent_ip")
    private String cookieConsentIp;

    @Column(name = "cookie_consent_user_agent")
    private String cookieConsentUserAgent;

    // Subscription fields
    @Column(name = "stripe_customer_id")
    private String stripeCustomerId;

    @Column(name = "subscription_status")
    @Enumerated(EnumType.STRING)
    private SubscriptionStatus subscriptionStatus = SubscriptionStatus.NONE;

    @Column(name = "subscription_id")
    private String subscriptionId;

    @Column(name = "trial_end_date")
    private LocalDateTime trialEndDate;

    @Column(name = "subscription_current_period_end")
    private LocalDateTime subscriptionCurrentPeriodEnd;

    @Column(name = "subscription_price_id")
    private String subscriptionPriceId;

    // UserDetails implementation
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return accountNonExpired;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return credentialsNonExpired;
    }

    @Override
    public boolean isEnabled() {
        // Allow login even without email verification
        // Email verification is checked separately for scraping job eligibility
        return enabled;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    // Helper methods for amenity preferences
    public boolean hasAmenityRequirements() {
        return (requiresElevator != null && requiresElevator) ||
                (requiresParking != null && requiresParking) ||
                (requiresCellar != null && requiresCellar) ||
                (requiresBalcony != null && requiresBalcony) ||
                (requiresTerrace != null && requiresTerrace) ||
                (requiresGarden != null && requiresGarden) ||
                (requiresFurnished != null && requiresFurnished);
    }

    public boolean hasBuildingRequirements() {
        return (preferredBuildingTypes != null && !preferredBuildingTypes.isEmpty()) ||
                (preferredBuildingConditions != null && !preferredBuildingConditions.isEmpty()) ||
                minYearBuilt != null || maxYearBuilt != null;
    }

    public boolean hasFloorRequirements() {
        return minFloor != null || maxFloor != null;
    }

    public boolean hasFinancialRequirements() {
        return maxUtilityFees != null || maxSecurityDeposit != null;
    }

    public boolean hasEnergyRequirements() {
        return preferredEnergyClasses != null && !preferredEnergyClasses.isEmpty();
    }

    // Subscription helper methods
    public boolean hasActiveSubscription() {
        return subscriptionStatus == SubscriptionStatus.ACTIVE ||
                subscriptionStatus == SubscriptionStatus.TRIAL;
    }

    public boolean isInTrialPeriod() {
        return subscriptionStatus == SubscriptionStatus.TRIAL &&
                trialEndDate != null &&
                LocalDateTime.now().isBefore(trialEndDate);
    }

    public boolean hasTrialExpired() {
        return trialEndDate != null && LocalDateTime.now().isAfter(trialEndDate);
    }

    public void startTrial() {
        this.subscriptionStatus = SubscriptionStatus.TRIAL;
        this.trialEndDate = LocalDateTime.now().plusHours(24); // 24-hour trial
    }

    public boolean canAccessPremiumFeatures() {
        return hasActiveSubscription() || isInTrialPeriod();
    }

    public long getTrialHoursRemaining() {
        if (trialEndDate == null || hasTrialExpired()) {
            return 0;
        }
        return java.time.Duration.between(LocalDateTime.now(), trialEndDate).toHours();
    }

    public enum Role {
        USER, ADMIN
    }

    public enum SubscriptionStatus {
        NONE, // No subscription
        TRIAL, // In free trial period
        ACTIVE, // Active paid subscription
        PAST_DUE, // Payment failed, subscription past due
        CANCELED, // Subscription canceled
        UNPAID, // Subscription unpaid
        INCOMPLETE, // Subscription incomplete (payment action required)
        INCOMPLETE_EXPIRED // Subscription expired during setup
    }

    public enum FlatType {
        ONE_ROOM("1+0"), ONE_PLUS_KK("1+kk"), ONE_PLUS_ONE("1+1"),
        TWO_PLUS_KK("2+kk"), TWO_PLUS_ONE("2+1"),
        THREE_PLUS_KK("3+kk"), THREE_PLUS_ONE("3+1"),
        FOUR_PLUS_KK("4+kk"), FOUR_PLUS_ONE("4+1"),
        FIVE_PLUS_KK("5+kk"), FIVE_PLUS_ONE("5+1"),
        SIX_PLUS("6+");

        private final String display;

        FlatType(String display) {
            this.display = display;
        }

        public String getDisplay() {
            return display;
        }
    }

    public enum PragueDistrict {
        PRAGUE_1("Praha 1"), PRAGUE_2("Praha 2"), PRAGUE_3("Praha 3"),
        PRAGUE_4("Praha 4"), PRAGUE_5("Praha 5"), PRAGUE_6("Praha 6"),
        PRAGUE_7("Praha 7"), PRAGUE_8("Praha 8"), PRAGUE_9("Praha 9"),
        PRAGUE_10("Praha 10"), PRAGUE_11("Praha 11"), PRAGUE_12("Praha 12"),
        PRAGUE_13("Praha 13"), PRAGUE_14("Praha 14"), PRAGUE_15("Praha 15"),
        PRAGUE_16("Praha 16"), PRAGUE_17("Praha 17"), PRAGUE_18("Praha 18"),
        PRAGUE_19("Praha 19"), PRAGUE_20("Praha 20"), PRAGUE_21("Praha 21"),
        PRAGUE_22("Praha 22");

        private final String display;

        PragueDistrict(String display) {
            this.display = display;
        }

        public String getDisplay() {
            return display;
        }
    }

    // Common building types enum for consistency
    public enum BuildingType {
        BRICK("Cihlová stavba"),
        PANEL("Panelová stavba"),
        MONOLITH("Monolitická stavba"),
        MIXED("Smíšená stavba"),
        WOOD("Dřevostavba"),
        OTHER("Ostatní");

        private final String display;

        BuildingType(String display) {
            this.display = display;
        }

        public String getDisplay() {
            return display;
        }
    }

    // Common building conditions enum for consistency
    public enum BuildingCondition {
        EXCELLENT("Výborný stav"),
        VERY_GOOD("Velmi dobrý stav"),
        GOOD("Dobrý stav"),
        AVERAGE("Průměrný stav"),
        NEEDS_RENOVATION("Před rekonstrukcí"),
        NEW_CONSTRUCTION("Novostavba"),
        UNDER_CONSTRUCTION("Ve výstavbě");

        private final String display;

        BuildingCondition(String display) {
            this.display = display;
        }

        public String getDisplay() {
            return display;
        }
    }

    // Cookie consent helper methods
    public boolean hasCookieConsent() {
        return Boolean.TRUE.equals(cookieConsentGiven);
    }

    public boolean hasAnalyticsConsent() {
        return Boolean.TRUE.equals(cookieAnalyticsConsent);
    }

    public boolean hasMarketingConsent() {
        return Boolean.TRUE.equals(cookieMarketingConsent);
    }

    public boolean hasPreferencesConsent() {
        return Boolean.TRUE.equals(cookiePreferencesConsent);
    }

    public void setCookieConsent(boolean preferences, boolean analytics, boolean marketing, String ip,
            String userAgent) {
        this.cookieConsentGiven = true;
        this.cookieConsentDate = LocalDateTime.now();
        this.cookiePreferencesConsent = preferences;
        this.cookieAnalyticsConsent = analytics;
        this.cookieMarketingConsent = marketing;
        this.cookieConsentIp = ip;
        this.cookieConsentUserAgent = userAgent;
    }

    public void revokeCookieConsent() {
        this.cookieConsentGiven = false;
        this.cookieConsentDate = null;
        this.cookiePreferencesConsent = false;
        this.cookieAnalyticsConsent = false;
        this.cookieMarketingConsent = false;
        this.cookieConsentIp = null;
        this.cookieConsentUserAgent = null;
    }

    // Getters and setters for cookie consent fields
    public Boolean getCookieConsentGiven() {
        return cookieConsentGiven;
    }

    public void setCookieConsentGiven(Boolean cookieConsentGiven) {
        this.cookieConsentGiven = cookieConsentGiven;
    }

    public LocalDateTime getCookieConsentDate() {
        return cookieConsentDate;
    }

    public void setCookieConsentDate(LocalDateTime cookieConsentDate) {
        this.cookieConsentDate = cookieConsentDate;
    }

    public Boolean getCookiePreferencesConsent() {
        return cookiePreferencesConsent;
    }

    public void setCookiePreferencesConsent(Boolean cookiePreferencesConsent) {
        this.cookiePreferencesConsent = cookiePreferencesConsent;
    }

    public Boolean getCookieAnalyticsConsent() {
        return cookieAnalyticsConsent;
    }

    public void setCookieAnalyticsConsent(Boolean cookieAnalyticsConsent) {
        this.cookieAnalyticsConsent = cookieAnalyticsConsent;
    }

    public Boolean getCookieMarketingConsent() {
        return cookieMarketingConsent;
    }

    public void setCookieMarketingConsent(Boolean cookieMarketingConsent) {
        this.cookieMarketingConsent = cookieMarketingConsent;
    }

    public String getCookieConsentIp() {
        return cookieConsentIp;
    }

    public void setCookieConsentIp(String cookieConsentIp) {
        this.cookieConsentIp = cookieConsentIp;
    }

    public String getCookieConsentUserAgent() {
        return cookieConsentUserAgent;
    }

    public void setCookieConsentUserAgent(String cookieConsentUserAgent) {
        this.cookieConsentUserAgent = cookieConsentUserAgent;
    }
}