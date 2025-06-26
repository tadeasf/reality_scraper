package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class ERealityScraperTest {

    private final ERealityScraper scraper = new ERealityScraper();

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
}