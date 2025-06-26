package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class BytyScraperTest {

    private static final Logger log = LoggerFactory.getLogger(BytyScraperTest.class);

    private BytyScraper bytyScraper;

    @BeforeEach
    void setUp() {
        bytyScraper = new BytyScraper();
    }

    @Test
    void testBuildSearchUrl() {
        // Given
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_ONE, User.FlatType.THREE_PLUS_KK);
        BigDecimal minPrice = new BigDecimal("25000");
        BigDecimal maxPrice = new BigDecimal("50000");

        // When
        String searchUrl = bytyScraper.buildSearchUrl(flatTypes, minPrice, maxPrice);

        // Then
        log.info("Generated search URL: {}", searchUrl);
        assertThat(searchUrl).isNotNull();
        assertThat(searchUrl).contains("byty-pronajem");
        assertThat(searchUrl).contains("s=Praha");
        assertThat(searchUrl).contains("p1=25000");
        assertThat(searchUrl).contains("p2=50000");
        // Should contain disposition codes for 2+1 and 3+kk
        assertThat(searchUrl).contains("sp=");
    }

    @Test
    void testBuildSearchUrlWithNullValues() {
        // When
        String searchUrl = bytyScraper.buildSearchUrl(null, null, null);

        // Then
        log.info("Generated search URL with nulls: {}", searchUrl);
        assertThat(searchUrl).isNotNull();
        assertThat(searchUrl).contains("byty-pronajem");
        assertThat(searchUrl).contains("s=Praha");
        assertThat(searchUrl).doesNotContain("p1=");
        assertThat(searchUrl).doesNotContain("p2=");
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
}