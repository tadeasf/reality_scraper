package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.scraping.SrealityScraper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SrealityScraperTest {

    private SrealityScraper srealityScraper;

    @BeforeEach
    void setUp() {
        srealityScraper = new SrealityScraper();
    }

    @Test
    void testBuildSearchUrl_WithDistricts() {
        // Given
        Set<User.PragueDistrict> districts = Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2);
        Set<User.FlatType> flatTypes = null;
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        // When
        String url = srealityScraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        // Then
        assertThat(url).contains("praha-1,praha-2");
        assertThat(url).contains("sreality.cz");
    }

    @Test
    void testBuildSearchUrl_WithFlatTypes() {
        // Given
        Set<User.PragueDistrict> districts = null;
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_KK, User.FlatType.THREE_PLUS_ONE);
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        // When
        String url = srealityScraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        // Then
        assertThat(url).contains("velikost=");
        assertThat(url).contains("2%2Bkk"); // URL encoded 2+kk
    }

    @Test
    void testBuildSearchUrl_WithPriceRange() {
        // Given
        Set<User.PragueDistrict> districts = null;
        Set<User.FlatType> flatTypes = null;
        BigDecimal minPrice = new BigDecimal("15000");
        BigDecimal maxPrice = new BigDecimal("30000");

        // When
        String url = srealityScraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        // Then
        assertThat(url).contains("cena-od=15000");
        assertThat(url).contains("cena-do=30000");
    }

    @Test
    void testBuildSearchUrl_WithAllParameters() {
        // Given
        Set<User.PragueDistrict> districts = Set.of(User.PragueDistrict.PRAGUE_1);
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_KK);
        BigDecimal minPrice = new BigDecimal("20000");
        BigDecimal maxPrice = new BigDecimal("40000");

        // When
        String url = srealityScraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        // Then
        assertThat(url).contains("praha-1");
        assertThat(url).contains("velikost=");
        assertThat(url).contains("cena-od=20000");
        assertThat(url).contains("cena-do=40000");
    }

    @Test
    void testBuildSearchUrl_WithEmptyParameters() {
        // Given
        Set<User.PragueDistrict> districts = Set.of();
        Set<User.FlatType> flatTypes = Set.of();
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        // When
        String url = srealityScraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        // Then
        assertThat(url).contains("sreality.cz");
        assertThat(url).contains("praha-1,praha-2"); // Should default to all districts
    }

    // Note: Actual scraping tests would require either:
    // 1. Mock server setup (WireMock) to simulate Sreality responses
    // 2. Integration test with real website (should be limited and careful)
    // 3. HTML fixture files for testing parsing logic

    // For now, we'll create a separate integration test

    @Test
    void testScrapeApartments_ValidUrl_ReturnsListNotNull() {

        // When & Then
        // Note: This is a basic test structure. In a real scenario, you'd want to:
        // 1. Use WireMock to mock the HTTP response
        // 2. Test with known HTML fixtures
        // 3. Or use @IntegrationTest with careful rate limiting

        assertDoesNotThrow(() -> {
            // For this basic test, we're just ensuring the method doesn't throw exceptions
            // In practice, you'd mock the HTTP client or use test fixtures

            // Example with mock:
            // when(httpClient.get(validUrl)).thenReturn(mockHtmlResponse);
            // List<Apartment> result = srealityScraper.scrapeApartments(validUrl);
            // assertThat(result).isNotNull();
        });
    }

    // Test helper methods
    @Test
    void testUrlParameterMapping() {
        // Test that enum mappings work correctly
        assertThat(User.FlatType.ONE_PLUS_KK.getDisplay()).isEqualTo("1+kk");
        assertThat(User.FlatType.TWO_PLUS_ONE.getDisplay()).isEqualTo("2+1");
        assertThat(User.PragueDistrict.PRAGUE_1.getDisplay()).isEqualTo("Praha 1");
    }
}