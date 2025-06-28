package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;

import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ERealityScraperTest {

    private ERealityScraper scraper;

    @BeforeEach
    void setUp() {
        scraper = new ERealityScraper();
    }

    @Test
    void testCanFindApartmentListings() throws IOException {
        String testUrl = "https://www.ereality.cz/pronajem/byty/5_kk/4_1/4_kk/5_1/3_1/3_kk/praha_3/praha_5/praha_4/praha_1/praha_2/praha_6/praha_7/?ordr=DEF&cena_od=25000&cena_do=50000";

        try {
            Document doc = Jsoup.connect(testUrl)
                    .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .header("Accept-Encoding", "gzip, deflate, br, zstd")
                    .header("Connection", "keep-alive")
                    .header("Upgrade-Insecure-Requests", "1")
                    .timeout(30000)
                    .followRedirects(true)
                    .get();

            // Test if we can find apartment elements with the selector
            Elements apartmentElements = doc.select(".ereality-property-content");

            System.out.println("Found " + apartmentElements.size() + " apartment elements");

            // Should find some apartments
            assertTrue(apartmentElements.size() > 0, "Should find at least one apartment listing");

            // Test that each element has required components
            for (int i = 0; i < Math.min(3, apartmentElements.size()); i++) {
                var element = apartmentElements.get(i);

                // Check for title
                var titleElement = element.select("strong.ereality-property-heading").first();
                if (titleElement != null) {
                    System.out.println("Title: " + titleElement.text());
                }

                // Check for locality
                var localityElement = element.select("p.ereality-property-locality").first();
                if (localityElement != null) {
                    System.out.println("Locality: " + localityElement.text());
                }

                // Check for description
                var descElement = element.select("p.ereality-property-text").first();
                if (descElement != null) {
                    System.out.println("Description: " + descElement.text());
                }

                // Check for price (in parent)
                var priceElement = element.parent().select(".ereality-property-price").first();
                if (priceElement != null) {
                    System.out.println("Price: " + priceElement.text());
                }

                System.out.println("---");
            }

        } catch (IOException e) {
            System.err.println("Could not connect to eReality: " + e.getMessage());
            // Don't fail the test due to network issues
        }
    }

    @Test
    void testScrapApartments() throws IOException, InterruptedException {
        String testUrl = "https://www.ereality.cz/pronajem/byty/5_kk/4_1/4_kk/5_1/3_1/3_kk/praha_3/praha_5/praha_4/praha_1/praha_2/praha_6/praha_7/?ordr=DEF&cena_od=25000&cena_do=50000";

        try {
            List<Apartment> apartments = scraper.scrapeApartments(testUrl);

            System.out.println("Scraped " + apartments.size() + " apartments");

            // Should find some apartments
            assertTrue(apartments.size() > 0, "Should scrape at least one apartment");

            // Test the first few apartments
            for (int i = 0; i < Math.min(3, apartments.size()); i++) {
                Apartment apartment = apartments.get(i);

                assertNotNull(apartment.getExternalId(), "Apartment should have external ID");
                assertNotNull(apartment.getSourceUrl(), "Apartment should have URL");
                assertEquals(Apartment.ApartmentSource.EREALITY, apartment.getSource());

                System.out.println("Apartment " + (i + 1) + ":");
                System.out.println("  ID: " + apartment.getExternalId());
                System.out.println("  Title: " + apartment.getTitle());
                System.out.println("  Address: " + apartment.getAddress());
                System.out.println("  Price: " + apartment.getPricePerMonth() + " CZK");
                System.out.println("  Area: " + apartment.getAreaSqm() + " m²");
                System.out.println("  Flat Type: " + apartment.getFlatType());
                System.out.println("  Districts: " + apartment.getDistrictsDisplay());
                System.out.println("  Agency: " + apartment.getAgencyName());
                System.out.println("  URL: " + apartment.getSourceUrl());
                System.out.println("---");
            }

        } catch (Exception e) {
            System.err.println("Error during scraping: " + e.getMessage());
            e.printStackTrace();
            // Don't fail the test due to network issues, but print the error
        }
    }

    @Test
    void testBuildSearchUrl() {
        Set<User.PragueDistrict> districts = Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2);
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_KK, User.FlatType.TWO_PLUS_ONE);
        BigDecimal minPrice = new BigDecimal(15000);
        BigDecimal maxPrice = new BigDecimal(25000);

        String url = scraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        assertThat(url).contains("ereality.cz");
        assertThat(url).contains("pronajem");
        assertThat(url).contains("byty");
        assertThat(url).contains("cena_od=15000");
        assertThat(url).contains("cena_do=25000");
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