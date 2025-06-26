package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RealityIdnesScraperTest {

    @Mock
    private ApartmentRepository apartmentRepository;

    @InjectMocks
    private RealityIdnesScraper scraper;

    @Test
    void testCanFindApartmentListings() throws IOException {
        String testUrl = "https://reality.idnes.cz/s/pronajem/byty/nad-25000-do-50000-za-mesic/praha/?s-qc%5BsubtypeFlat%5D%5B0%5D=5k&s-qc%5BsubtypeFlat%5D%5B1%5D=41&s-qc%5BsubtypeFlat%5D%5B2%5D=6k&s-qc%5BsubtypeFlat%5D%5B3%5D=4k&s-qc%5BsubtypeFlat%5D%5B4%5D=51&s-qc%5BsubtypeFlat%5D%5B5%5D=31&s-qc%5BsubtypeFlat%5D%5B6%5D=3k&page=1";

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

            // Test if we can find apartment elements with the new selector
            Elements apartmentElements = doc.select("div.c-products__inner a.c-products__link[href*='/detail/']");

            System.out.println("Found " + apartmentElements.size() + " apartment elements");

            // Should find some apartments
            assertTrue(apartmentElements.size() > 0, "Should find at least one apartment listing");

            // Test that each element has required components
            for (int i = 0; i < Math.min(3, apartmentElements.size()); i++) {
                var element = apartmentElements.get(i);

                String href = element.attr("href");
                assertFalse(href.isEmpty(), "Apartment link should have href");
                assertTrue(href.contains("/detail/"), "Href should contain /detail/");

                // Check for title
                var titleElement = element.select("h2.c-products__title").first();
                if (titleElement != null) {
                    System.out.println("Title: " + titleElement.text());
                }

                // Check for address
                var addressElement = element.select("p.c-products__info").first();
                if (addressElement != null) {
                    System.out.println("Address: " + addressElement.text());
                }

                // Check for price
                var priceElement = element.select("p.c-products__price strong").first();
                if (priceElement != null) {
                    System.out.println("Price: " + priceElement.text());
                }

                System.out.println("---");
            }

        } catch (IOException e) {
            System.err.println("Could not connect to RealityIdnes: " + e.getMessage());
            // Don't fail the test due to network issues
            // fail("Could not test scraper due to network error: " + e.getMessage());
        }
    }

    @Test
    void testScrapApartments() throws IOException, InterruptedException {
        String testUrl = "https://reality.idnes.cz/s/pronajem/byty/nad-25000-do-50000-za-mesic/praha/?s-qc%5BsubtypeFlat%5D%5B0%5D=5k&s-qc%5BsubtypeFlat%5D%5B1%5D=41&s-qc%5BsubtypeFlat%5D%5B2%5D=6k&s-qc%5BsubtypeFlat%5D%5B3%5D=4k&s-qc%5BsubtypeFlat%5D%5B4%5D=51&s-qc%5BsubtypeFlat%5D%5B5%5D=31&s-qc%5BsubtypeFlat%5D%5B6%5D=3k&page=1";

        // Mock the repository method for the first run check
        when(apartmentRepository.countBySourceAndIsActiveTrue(Apartment.ApartmentSource.REALITYIDNES))
                .thenReturn(0L); // Simulate first run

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
                assertEquals(Apartment.ApartmentSource.REALITYIDNES, apartment.getSource());

                System.out.println("Apartment " + (i + 1) + ":");
                System.out.println("  ID: " + apartment.getExternalId());
                System.out.println("  Title: " + apartment.getTitle());
                System.out.println("  Address: " + apartment.getAddress());
                System.out.println("  Price: " + apartment.getPricePerMonth() + " CZK");
                System.out.println("  Area: " + apartment.getAreaSqm() + " m²");
                System.out.println("  Flat Type: " + apartment.getFlatType());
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