package com.tadeasfort.reality_scraper.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;

@Entity
@Table(name = "apartments", indexes = {
        @Index(name = "idx_apartment_source_id", columnList = "source,externalId"),
        @Index(name = "idx_apartment_price", columnList = "pricePerMonth"),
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

    @Column(name = "subdistrict")
    private String subdistrict;

    @ElementCollection(targetClass = User.PragueDistrict.class)
    @JoinTable(name = "apartment_districts", joinColumns = @JoinColumn(name = "apartment_id"))
    @Column(name = "district")
    @Enumerated(EnumType.STRING)
    private Set<User.PragueDistrict> districts = new HashSet<>();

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
        EREALITY("eReality.cz"),
        REALITYIDNES("Reality.iDNES.cz"),
        BYTY_CZ("Byty.cz"),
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

    // Helper methods for districts
    public void addDistrict(User.PragueDistrict district) {
        if (district != null) {
            this.districts.add(district);
        }
    }

    public void addDistricts(Set<User.PragueDistrict> districts) {
        if (districts != null) {
            this.districts.addAll(districts);
        }
    }

    public boolean hasDistrict(User.PragueDistrict district) {
        return this.districts != null && this.districts.contains(district);
    }

    public boolean hasAnyDistrict(Set<User.PragueDistrict> userDistricts) {
        if (this.districts == null || this.districts.isEmpty() || userDistricts == null || userDistricts.isEmpty()) {
            return false;
        }
        return this.districts.stream().anyMatch(userDistricts::contains);
    }

    public String getDistrictsDisplay() {
        if (districts == null || districts.isEmpty()) {
            return "Not specified";
        }
        return districts.stream()
                .map(User.PragueDistrict::getDisplay)
                .sorted()
                .collect(Collectors.joining(", "));
    }

    // Legacy method for backward compatibility - returns first district
    @JsonIgnore
    public User.PragueDistrict getDistrict() {
        return districts != null && !districts.isEmpty() ? districts.iterator().next() : null;
    }

    // Legacy method for backward compatibility
    public void setDistrict(User.PragueDistrict district) {
        if (district != null) {
            this.districts = new HashSet<>();
            this.districts.add(district);
        }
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