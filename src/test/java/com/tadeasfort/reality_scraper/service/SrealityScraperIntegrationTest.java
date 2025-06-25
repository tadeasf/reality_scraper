package com.tadeasfort.reality_scraper.service;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.service.scraping.SrealityScraper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SrealityScraperIntegrationTest {

    private WireMockServer wireMockServer;
    private SrealityScraper srealityScraper;

    @BeforeEach
    void setUp() {
        wireMockServer = new WireMockServer(WireMockConfiguration.options().port(8089));
        wireMockServer.start();
        WireMock.configureFor("localhost", 8089);

        srealityScraper = new SrealityScraper();
    }

    @AfterEach
    void tearDown() {
        wireMockServer.stop();
    }

    @Test
    void testScrapeApartments_WithValidResponse() throws Exception {
        // Given
        String mockHtml = createMockSrealityHtml();

        stubFor(get(urlPathMatching("/hledani/pronajem/byty/.*"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/html; charset=UTF-8")
                        .withBody(mockHtml)));

        String testUrl = "http://localhost:8089/hledani/pronajem/byty/praha-1";

        // When
        List<Apartment> apartments = srealityScraper.scrapeApartments(testUrl);

        // Then
        assertThat(apartments).isNotNull();
        assertThat(apartments).hasSize(2); // Based on our mock HTML

        Apartment firstApartment = apartments.get(0);
        assertThat(firstApartment.getSource()).isEqualTo(Apartment.ApartmentSource.SREALITY);
        assertThat(firstApartment.getExternalId()).isNotEmpty();
        assertThat(firstApartment.getSourceUrl()).contains("localhost:8089");
    }

    @Test
    void testScrapeApartments_WithEmptyResponse() throws Exception {
        // Given
        String emptyHtml = "<html><body><div>No apartments found</div></body></html>";

        stubFor(get(urlPathMatching("/hledani/pronajem/byty/.*"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/html; charset=UTF-8")
                        .withBody(emptyHtml)));

        String testUrl = "http://localhost:8089/hledani/pronajem/byty/praha-1";

        // When
        List<Apartment> apartments = srealityScraper.scrapeApartments(testUrl);

        // Then
        assertThat(apartments).isNotNull();
        assertThat(apartments).isEmpty();
    }

    @Test
    void testScrapeApartments_WithServerError() {
        // Given
        stubFor(get(urlPathMatching("/hledani/pronajem/byty/.*"))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody("Internal Server Error")));

        String testUrl = "http://localhost:8089/hledani/pronajem/byty/praha-1";

        // When & Then
        try {
            srealityScraper.scrapeApartments(testUrl);
        } catch (Exception e) {
            assertThat(e).isInstanceOf(Exception.class);
        }
    }

    private String createMockSrealityHtml() {
        return """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Sreality.cz Mock</title>
                </head>
                <body>
                    <div class="property-listings">
                        <a href="/detail/pronajem/byt/2+kk/praha-1/vaclavske-namesti/12345">
                            <p>Krásný byt 2+kk Praha 1</p>
                            <div>2+kk 50 m² Praha 1 - Václavské náměstí</div>
                            <div>25 000 Kč</div>
                        </a>
                        <a href="/detail/pronajem/byt/3+1/praha-2/namesti-miru/67890">
                            <p>Prostorný byt 3+1 Praha 2</p>
                            <div>3+1 75 m² Praha 2 - Náměstí Míru</div>
                            <div>35 000 Kč</div>
                        </a>
                    </div>
                </body>
                </html>
                """;
    }
}