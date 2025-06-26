package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.scraping.ERealityScraper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ERealityScraperTest {

    private final ERealityScraper scraper = new ERealityScraper();

    @Test
    void testBuildSearchUrl_WithAllParameters() {
        Set<User.PragueDistrict> districts = Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2);
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.TWO_PLUS_KK, User.FlatType.THREE_PLUS_KK);
        BigDecimal minPrice = new BigDecimal("25000");
        BigDecimal maxPrice = new BigDecimal("50000");

        String url = scraper.buildSearchUrl(districts, flatTypes, minPrice, maxPrice);

        assertNotNull(url);
        assertTrue(url.startsWith("https://www.ereality.cz/pronajem/byty/"));
        assertTrue(url.contains("2_kk"));
        assertTrue(url.contains("3_kk"));
        assertTrue(url.contains("praha_1"));
        assertTrue(url.contains("praha_2"));
        assertTrue(url.contains("cena_od=25000"));
        assertTrue(url.contains("cena_do=50000"));
        assertTrue(url.contains("ordr=DEF"));
    }

    @Test
    void testBuildSearchUrl_WithEmptyParameters() {
        String url = scraper.buildSearchUrl(null, null, null, null);

        assertNotNull(url);
        assertEquals("https://www.ereality.cz/pronajem/byty/?ordr=DEF", url);
    }

    @Test
    void testBuildSearchUrl_WithOnlyDistricts() {
        Set<User.PragueDistrict> districts = Set.of(User.PragueDistrict.PRAGUE_3);

        String url = scraper.buildSearchUrl(districts, null, null, null);

        assertNotNull(url);
        assertTrue(url.contains("praha_3"));
        assertTrue(url.contains("ordr=DEF"));
    }

    @Test
    void testBuildSearchUrl_WithOnlyFlatTypes() {
        Set<User.FlatType> flatTypes = Set.of(User.FlatType.ONE_PLUS_KK);

        String url = scraper.buildSearchUrl(null, flatTypes, null, null);

        assertNotNull(url);
        assertTrue(url.contains("1_kk"));
        assertTrue(url.contains("ordr=DEF"));
    }

    @Test
    void testBuildSearchUrl_WithOnlyPriceRange() {
        BigDecimal minPrice = new BigDecimal("20000");
        BigDecimal maxPrice = new BigDecimal("40000");

        String url = scraper.buildSearchUrl(null, null, minPrice, maxPrice);

        assertNotNull(url);
        assertTrue(url.contains("cena_od=20000"));
        assertTrue(url.contains("cena_do=40000"));
        assertTrue(url.contains("ordr=DEF"));
    }
}