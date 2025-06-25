package com.tadeasfort.reality_scraper.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "apartments", indexes = {
        @Index(name = "idx_apartment_source_id", columnList = "source,externalId"),
        @Index(name = "idx_apartment_price", columnList = "pricePerMonth"),
        @Index(name = "idx_apartment_district", columnList = "district"),
        @Index(name = "idx_apartment_flat_type", columnList = "flatType"),
        @Index(name = "idx_apartment_created", columnList = "createdAt"),
        @Index(name = "idx_apartment_active", columnList = "isActive")
})
@Data
@NoArgsConstructor
@EqualsAndHashCode(of = { "source", "externalId" })
public class Apartment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Source identification
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private ApartmentSource source;

    @Column(name = "external_id", nullable = false)
    private String externalId; // The ID from the source website

    @Column(name = "source_url", nullable = false, length = 2000)
    private String sourceUrl; // Direct URL to the listing

    // Basic apartment info
    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "flat_type")
    @Enumerated(EnumType.STRING)
    private User.FlatType flatType;

    @Column(name = "area_sqm")
    private Integer areaSqm; // Area in square meters

    // Location
    @Column(nullable = false)
    private String address;

    @Column(name = "district")
    @Enumerated(EnumType.STRING)
    private User.PragueDistrict district;

    @Column
    private String neighborhood; // More specific location info

    // Pricing
    @Column(name = "price_per_month", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerMonth;

    @Column(name = "price_currency", nullable = false)
    private String priceCurrency = "CZK";

    @Column(name = "utility_fees", precision = 10, scale = 2)
    private BigDecimal utilityFees;

    @Column(name = "security_deposit", precision = 10, scale = 2)
    private BigDecimal securityDeposit;

    // Apartment details
    @Column(name = "floor_number")
    private Integer floorNumber;

    @Column(name = "total_floors")
    private Integer totalFloors;

    @Column(name = "furnished")
    private Boolean furnished;

    @Column(name = "balcony")
    private Boolean balcony;

    @Column(name = "terrace")
    private Boolean terrace;

    @Column(name = "garage")
    private Boolean garage;

    @Column(name = "parking")
    private Boolean parking;

    @Column(name = "cellar")
    private Boolean cellar;

    @Column(name = "elevator")
    private Boolean elevator;

    @Column(name = "garden")
    private Boolean garden;

    // Building info
    @Column(name = "building_type")
    private String buildingType;

    @Column(name = "year_built")
    private Integer yearBuilt;

    @Column(name = "building_condition")
    private String buildingCondition;

    // Energy efficiency
    @Column(name = "energy_class")
    private String energyClass;

    // Contact info (if available)
    @Column(name = "contact_phone")
    private String contactPhone;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "agent_name")
    private String agentName;

    @Column(name = "agency_name")
    private String agencyName;

    // Images
    @Column(name = "image_urls", columnDefinition = "TEXT")
    private String imageUrls; // JSON array of image URLs

    @Column(name = "main_image_url", length = 2000)
    private String mainImageUrl;

    // Status tracking
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "first_seen")
    private LocalDateTime firstSeen;

    @Column(name = "last_seen")
    private LocalDateTime lastSeen;

    @Column(name = "times_scraped")
    private Integer timesScraped = 1;

    // Metadata
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "scraped_data", columnDefinition = "TEXT")
    private String scrapedData; // Raw scraped data as JSON for debugging

    // Constructors
    public Apartment(ApartmentSource source, String externalId, String sourceUrl) {
        this.source = source;
        this.externalId = externalId;
        this.sourceUrl = sourceUrl;
        this.firstSeen = LocalDateTime.now();
        this.lastSeen = LocalDateTime.now();
    }

    // Enums
    public enum ApartmentSource {
        SREALITY("Sreality.cz"),
        BEZREALITKY("Bezrealitky.cz"),
        REALITYMIX("RealityMix.cz"),
        MMREALITY("M&M Reality"),
        OTHER("Other");

        private final String displayName;

        ApartmentSource(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    // Helper methods
    public void updateLastSeen() {
        this.lastSeen = LocalDateTime.now();
        this.timesScraped = (this.timesScraped != null) ? this.timesScraped + 1 : 1;
    }

    public void markAsInactive() {
        this.isActive = false;
    }

    public String getShortDescription() {
        StringBuilder sb = new StringBuilder();
        if (flatType != null) {
            sb.append(flatType.getDisplay());
        }
        if (areaSqm != null) {
            sb.append(" ").append(areaSqm).append("m²");
        }
        if (address != null) {
            sb.append(" - ").append(address);
        }
        return sb.toString();
    }

    public String getPriceFormatted() {
        if (pricePerMonth != null) {
            return String.format("%,.0f %s/měsíc", pricePerMonth, priceCurrency);
        }
        return "Price not available";
    }
}