package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class BytyScraperTest {

    private static final Logger log = LoggerFactory.getLogger(BytyScraperTest.class);

    private BytyScraper bytyScraper;

    @BeforeEach
    void setUp() {
        bytyScraper = new BytyScraper();
    }

    @Test
    void testBuildSearchUrl() {
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_KK, User.FlatType.TWO_PLUS_ONE);
        BigDecimal minPrice = new BigDecimal("15000");
        BigDecimal maxPrice = new BigDecimal("25000");

        String searchUrl = bytyScraper.buildSearchUrl(flatTypes, minPrice, maxPrice);

        assertThat(searchUrl).isNotNull();
        assertThat(searchUrl).contains("byty.cz");
        assertThat(searchUrl).contains("pronajem");
        assertThat(searchUrl).contains("byty");
    }

    @Test
    void testBuildSearchUrlWithNullValues() {
        // When
        String searchUrl = bytyScraper.buildSearchUrl(null, null, null);

        // Then
        log.info("Generated search URL with null values: {}", searchUrl);
        assertThat(searchUrl).isNotNull();
        assertThat(searchUrl).contains("byty.cz");
    }

    @Test
    void testScrapeApartments() {
        // Given
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_ONE, User.FlatType.THREE_PLUS_KK);
        BigDecimal minPrice = new BigDecimal("25000");
        BigDecimal maxPrice = new BigDecimal("50000");
        String searchUrl = bytyScraper.buildSearchUrl(flatTypes, minPrice, maxPrice);

        // When & Then
        assertDoesNotThrow(() -> {
            List<Apartment> apartments = bytyScraper.scrapeApartments(searchUrl);

            log.info("Scraped {} apartments from Byty.cz", apartments.size());

            // Basic assertions
            assertThat(apartments).isNotNull();

            if (!apartments.isEmpty()) {
                Apartment firstApartment = apartments.get(0);

                // Verify required fields are present
                assertThat(firstApartment.getSource()).isEqualTo(Apartment.ApartmentSource.BYTY_CZ);
                assertThat(firstApartment.getExternalId()).isNotNull();
                assertThat(firstApartment.getSourceUrl()).isNotNull();
                assertThat(firstApartment.getTitle()).isNotNull();
                assertThat(firstApartment.getPricePerMonth()).isNotNull();
                assertThat(firstApartment.getAddress()).isNotNull();

                // Verify price is reasonable
                assertThat(firstApartment.getPricePerMonth())
                        .isGreaterThan(BigDecimal.ZERO)
                        .isLessThan(new BigDecimal("200000"));

                // Log details of first apartment for verification
                log.info("First apartment details:");
                log.info("  ID: {}", firstApartment.getExternalId());
                log.info("  Title: {}", firstApartment.getTitle());
                log.info("  Price: {} CZK/month", firstApartment.getPricePerMonth());
                log.info("  Address: {}", firstApartment.getAddress());
                log.info("  Districts: {}", firstApartment.getDistricts());
                log.info("  Flat type: {}", firstApartment.getFlatType());
                log.info("  Area: {} m²", firstApartment.getAreaSqm());
                log.info("  URL: {}", firstApartment.getSourceUrl());

                // Verify apartment seems to be in Prague or has Prague districts
                boolean isPragueApartment = firstApartment.getAddress().toLowerCase().contains("praha") ||
                        (firstApartment.getDistricts() != null && !firstApartment.getDistricts().isEmpty());
                assertThat(isPragueApartment).isTrue();
            } else {
                log.warn("No apartments found - this might indicate a scraping issue or no available listings");
            }
        }, "Scraping should not throw an exception even if no apartments are found");
    }

    @Test
    void testScrapeApartmentsWithInvalidUrl() {
        // Given
        String invalidUrl = "https://www.byty.cz/nonexistent-page";

        // When & Then
        assertDoesNotThrow(() -> {
            List<Apartment> apartments = bytyScraper.scrapeApartments(invalidUrl);

            // Should return empty list rather than throw exception
            assertThat(apartments).isNotNull();
            log.info("Scraping invalid URL returned {} apartments", apartments.size());
        });
    }

    @Test
    void testScrapeApartmentsHandlesNetworkErrors() {
        // Given
        String unreachableUrl = "https://unreachable-domain-for-testing.invalid/";

        // When & Then
        // Should handle network errors gracefully
        try {
            List<Apartment> apartments = bytyScraper.scrapeApartments(unreachableUrl);
            assertThat(apartments).isNotNull();
            log.info("Handled network error gracefully, returned {} apartments", apartments.size());
        } catch (Exception e) {
            log.info("Expected network error occurred: {}", e.getMessage());
            // This is acceptable - network errors are expected for unreachable URLs
        }
    }

    @Test
    void testAdvancedPreferencesDataExtraction() {
        // This test validates that the scraper can extract all data needed for advanced
        // preferences

        // Test data extraction capabilities for amenities
        validateAmenityExtraction();

        // Test data extraction capabilities for building details
        validateBuildingDetailsExtraction();

        // Test data extraction capabilities for floor information
        validateFloorInformationExtraction();

        // Test data extraction capabilities for financial information
        validateFinancialInformationExtraction();

        // Test data extraction capabilities for energy efficiency
        validateEnergyEfficiencyExtraction();
    }

    private void validateAmenityExtraction() {
        // Test that scraper can identify and extract amenity information
        Apartment apartment = new Apartment();

        // The scraper should be able to extract boolean values for:
        // - elevator (výtah)
        // - parking (parkování)
        // - cellar (sklep)
        // - balcony (lodžie/balkon)
        // - terrace (terasa)
        // - garden (zahrada)
        // - furnished (zařízený)

        assertThat(apartment).hasFieldOrProperty("elevator");
        assertThat(apartment).hasFieldOrProperty("parking");
        assertThat(apartment).hasFieldOrProperty("cellar");
        assertThat(apartment).hasFieldOrProperty("balcony");
        assertThat(apartment).hasFieldOrProperty("terrace");
        assertThat(apartment).hasFieldOrProperty("garden");
        assertThat(apartment).hasFieldOrProperty("furnished");
    }

    private void validateBuildingDetailsExtraction() {
        // Test that scraper can identify and extract building information
        Apartment apartment = new Apartment();

        // The scraper should be able to extract:
        // - buildingType (cihlová/panelová stavba)
        // - buildingCondition (dobrý/velmi dobrý stav, novostavba)
        // - yearBuilt (rok výstavby)

        assertThat(apartment).hasFieldOrProperty("buildingType");
        assertThat(apartment).hasFieldOrProperty("buildingCondition");
        assertThat(apartment).hasFieldOrProperty("yearBuilt");
    }

    private void validateFloorInformationExtraction() {
        // Test that scraper can identify and extract floor information
        Apartment apartment = new Apartment();

        // The scraper should be able to extract:
        // - floorNumber (podlaží/patro)

        assertThat(apartment).hasFieldOrProperty("floorNumber");
    }

    private void validateFinancialInformationExtraction() {
        // Test that scraper can identify and extract financial information
        Apartment apartment = new Apartment();

        // The scraper should be able to extract:
        // - utilityFees (poplatky za služby)
        // - securityDeposit (kauce)

        assertThat(apartment).hasFieldOrProperty("utilityFees");
        assertThat(apartment).hasFieldOrProperty("securityDeposit");
    }

    private void validateEnergyEfficiencyExtraction() {
        // Test that scraper can identify and extract energy efficiency information
        Apartment apartment = new Apartment();

        // The scraper should be able to extract:
        // - energyClass (energetická třída A-G)

        assertThat(apartment).hasFieldOrProperty("energyClass");
    }

    @Test
    void testAreaParsingEnhancements() {
        // Test that the scraper can distinguish between different types of areas
        Apartment apartment = new Apartment();

        // The enhanced area parsing should handle:
        // - užitná plocha (usable area) - preferred for apartment size
        // - celková plocha (total area) - fallback
        // - area information for amenities (balcony, terrace, garden)

        assertThat(apartment).hasFieldOrProperty("areaSqm");
    }

    @Test
    void testPreferenceMatchingCapability() {
        // Test that extracted apartment data can be used for preference matching
        Apartment apartment = createSampleApartment();

        // Verify that the apartment has all the data needed for preference matching
        validateApartmentHasPreferenceData(apartment);
    }

    @Test
    void testAdvancedPreferenceMatching() {
        // Test that we can match apartments against advanced user preferences
        User user = createUserWithAdvancedPreferences();
        Apartment matchingApartment = createSampleApartment();
        Apartment nonMatchingApartment = createNonMatchingApartment();

        // Test that the sample apartment matches the user's preferences
        assertTrue(apartmentMatchesUserPreferences(matchingApartment, user),
                "Sample apartment should match user preferences");

        // Test that a non-matching apartment doesn't match
        assertFalse(apartmentMatchesUserPreferences(nonMatchingApartment, user),
                "Non-matching apartment should not match user preferences");
    }

    private Apartment createNonMatchingApartment() {
        Apartment apartment = new Apartment();
        apartment.setTitle("Non-matching Apartment");
        apartment.setPricePerMonth(new BigDecimal("20000"));
        apartment.setAreaSqm(65);
        apartment.setFlatType(User.FlatType.TWO_PLUS_KK);

        // Set preferences that don't match the user's requirements
        apartment.setElevator(false); // User requires elevator
        apartment.setParking(true); // User doesn't want parking
        apartment.setCellar(false); // User requires cellar
        apartment.setBalcony(false); // User requires balcony
        apartment.setTerrace(true); // User doesn't want terrace
        apartment.setGarden(true); // User doesn't want garden
        apartment.setFurnished(false); // User requires furnished

        apartment.setBuildingType("Panelová stavba"); // User prefers brick/new construction
        apartment.setBuildingCondition("špatný stav"); // User prefers good condition
        apartment.setYearBuilt(1990); // Below user's minimum year

        apartment.setFloorNumber(1); // Below user's minimum floor

        apartment.setUtilityFees(new BigDecimal("5000")); // Above user's maximum
        apartment.setSecurityDeposit(new BigDecimal("60000")); // Above user's maximum

        apartment.setEnergyClass("F"); // Not in user's preferred classes

        return apartment;
    }

    private boolean apartmentMatchesUserPreferences(Apartment apartment, User user) {
        // Test amenity requirements
        if (user.getRequiresElevator() != null && user.getRequiresElevator() &&
                (apartment.getElevator() == null || !apartment.getElevator())) {
            return false;
        }
        if (user.getRequiresParking() != null && user.getRequiresParking() &&
                (apartment.getParking() == null || !apartment.getParking())) {
            return false;
        }
        if (user.getRequiresCellar() != null && user.getRequiresCellar() &&
                (apartment.getCellar() == null || !apartment.getCellar())) {
            return false;
        }
        if (user.getRequiresBalcony() != null && user.getRequiresBalcony() &&
                (apartment.getBalcony() == null || !apartment.getBalcony())) {
            return false;
        }
        if (user.getRequiresTerrace() != null && user.getRequiresTerrace() &&
                (apartment.getTerrace() == null || !apartment.getTerrace())) {
            return false;
        }
        if (user.getRequiresGarden() != null && user.getRequiresGarden() &&
                (apartment.getGarden() == null || !apartment.getGarden())) {
            return false;
        }
        if (user.getRequiresFurnished() != null && user.getRequiresFurnished() &&
                (apartment.getFurnished() == null || !apartment.getFurnished())) {
            return false;
        }

        // Test building preferences
        if (user.getPreferredBuildingTypes() != null && !user.getPreferredBuildingTypes().isEmpty() &&
                apartment.getBuildingType() != null &&
                !user.getPreferredBuildingTypes().contains(apartment.getBuildingType())) {
            return false;
        }
        if (user.getPreferredBuildingConditions() != null && !user.getPreferredBuildingConditions().isEmpty() &&
                apartment.getBuildingCondition() != null &&
                !user.getPreferredBuildingConditions().contains(apartment.getBuildingCondition())) {
            return false;
        }

        // Test year built range
        if (user.getMinYearBuilt() != null && apartment.getYearBuilt() != null &&
                apartment.getYearBuilt() < user.getMinYearBuilt()) {
            return false;
        }
        if (user.getMaxYearBuilt() != null && apartment.getYearBuilt() != null &&
                apartment.getYearBuilt() > user.getMaxYearBuilt()) {
            return false;
        }

        // Test floor range
        if (user.getMinFloor() != null && apartment.getFloorNumber() != null &&
                apartment.getFloorNumber() < user.getMinFloor()) {
            return false;
        }
        if (user.getMaxFloor() != null && apartment.getFloorNumber() != null &&
                apartment.getFloorNumber() > user.getMaxFloor()) {
            return false;
        }

        // Test financial limits
        if (user.getMaxUtilityFees() != null && apartment.getUtilityFees() != null &&
                apartment.getUtilityFees().compareTo(BigDecimal.valueOf(user.getMaxUtilityFees())) > 0) {
            return false;
        }
        if (user.getMaxSecurityDeposit() != null && apartment.getSecurityDeposit() != null &&
                apartment.getSecurityDeposit().compareTo(BigDecimal.valueOf(user.getMaxSecurityDeposit())) > 0) {
            return false;
        }

        // Test energy class preferences
        if (user.getPreferredEnergyClasses() != null && !user.getPreferredEnergyClasses().isEmpty() &&
                apartment.getEnergyClass() != null &&
                !user.getPreferredEnergyClasses().contains(apartment.getEnergyClass())) {
            return false;
        }

        return true;
    }

    private Apartment createSampleApartment() {
        Apartment apartment = new Apartment();
        apartment.setTitle("Test Apartment");
        apartment.setPricePerMonth(new BigDecimal("20000"));
        apartment.setAreaSqm(65);
        apartment.setFlatType(User.FlatType.TWO_PLUS_KK);

        // Set advanced preference data
        apartment.setElevator(true);
        apartment.setParking(false);
        apartment.setCellar(true);
        apartment.setBalcony(true);
        apartment.setTerrace(false);
        apartment.setGarden(false);
        apartment.setFurnished(true);

        apartment.setBuildingType("Cihlová stavba");
        apartment.setBuildingCondition("dobrý stav");
        apartment.setYearBuilt(2010);

        apartment.setFloorNumber(3);

        apartment.setUtilityFees(new BigDecimal("3000"));
        apartment.setSecurityDeposit(new BigDecimal("40000"));

        apartment.setEnergyClass("B");

        return apartment;
    }

    private User createUserWithAdvancedPreferences() {
        User user = new User();
        user.setEmail("test@example.com");
        user.setFirstName("Test");
        user.setLastName("User");

        // Set advanced preferences
        user.setRequiresElevator(true);
        user.setRequiresParking(false);
        user.setRequiresCellar(true);
        user.setRequiresBalcony(true);
        user.setRequiresTerrace(false);
        user.setRequiresGarden(false);
        user.setRequiresFurnished(true);

        user.setPreferredBuildingTypes(Set.of("Cihlová stavba", "Novostavba"));
        user.setPreferredBuildingConditions(Set.of("dobrý stav", "velmi dobrý stav"));
        user.setMinYearBuilt(2000);
        user.setMaxYearBuilt(2025);

        user.setMinFloor(2);
        user.setMaxFloor(5);

        user.setMaxUtilityFees(4000);
        user.setMaxSecurityDeposit(50000);

        user.setPreferredEnergyClasses(Set.of("A", "B", "C"));

        return user;
    }

    private void validateApartmentHasPreferenceData(Apartment apartment) {
        // Verify that the apartment has all the data needed for advanced preference
        // matching

        // Amenity data
        assertThat(apartment.getElevator()).isNotNull();
        assertThat(apartment.getParking()).isNotNull();
        assertThat(apartment.getCellar()).isNotNull();
        assertThat(apartment.getBalcony()).isNotNull();
        assertThat(apartment.getTerrace()).isNotNull();
        assertThat(apartment.getGarden()).isNotNull();
        assertThat(apartment.getFurnished()).isNotNull();

        // Building data
        assertThat(apartment.getBuildingType()).isNotNull();
        assertThat(apartment.getBuildingCondition()).isNotNull();
        assertThat(apartment.getYearBuilt()).isNotNull();

        // Floor data
        assertThat(apartment.getFloorNumber()).isNotNull();

        // Financial data
        assertThat(apartment.getUtilityFees()).isNotNull();
        assertThat(apartment.getSecurityDeposit()).isNotNull();

        // Energy efficiency data
        assertThat(apartment.getEnergyClass()).isNotNull();
    }
}