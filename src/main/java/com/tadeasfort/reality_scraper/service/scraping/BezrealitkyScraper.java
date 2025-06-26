package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class BezrealitkyScraper {

    private static final String BASE_URL = "https://www.bezrealitky.cz";
    private static final String SEARCH_PATH = "/vyhledat";

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s,]+)\\s*Kč");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m²");
    private static final Pattern LISTING_ID_PATTERN = Pattern.compile("/nemovitosti-byty-domy/([0-9]+)-");
    private static final Pattern SUBDISTRICT_PATTERN = Pattern.compile("Praha\\s*[\\-–]\\s*([^,]+)");

    // Prague district mapping for Bezrealitky OSM region IDs
    private static final Map<User.PragueDistrict, String> DISTRICT_OSM_MAPPING = Map.of(
            User.PragueDistrict.PRAGUE_1, "R435514",
            User.PragueDistrict.PRAGUE_2, "R435515",
            User.PragueDistrict.PRAGUE_3, "R435516",
            User.PragueDistrict.PRAGUE_4, "R17450429",
            User.PragueDistrict.PRAGUE_5, "R435518",
            User.PragueDistrict.PRAGUE_6, "R435519",
            User.PragueDistrict.PRAGUE_7, "R435520",
            User.PragueDistrict.PRAGUE_8, "R435521",
            User.PragueDistrict.PRAGUE_9, "R435522",
            User.PragueDistrict.PRAGUE_10, "R435523"
    // Add more mappings as needed
    );

    // Comprehensive subdistrict to district mapping
    private static final Map<String, Set<User.PragueDistrict>> SUBDISTRICT_TO_DISTRICT_MAPPING = new HashMap<>();

    static {
        // Initialize subdistrict mapping
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("benice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("běchovice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("bohnice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("braník", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("břevnov",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("březiněves", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("bubeneč",
                Set.of(User.PragueDistrict.PRAGUE_6, User.PragueDistrict.PRAGUE_7));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("čakovice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("černý most", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("čimice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dejvice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní chabry", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní měcholupy", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní počernice", Set.of(User.PragueDistrict.PRAGUE_20));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dubeč", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("ďáblice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("háje", Set.of(User.PragueDistrict.PRAGUE_11));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hájek u uhříněvsi", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hloubětín",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_14, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hlubočepy", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hodkovičky", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("holešovice",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("holyně", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("horní měcholupy", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("horní počernice", Set.of(User.PragueDistrict.PRAGUE_20));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hostavice", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hostivař", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hradčany",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hrdlořezy",
                Set.of(User.PragueDistrict.PRAGUE_9, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("chodov", Set.of(User.PragueDistrict.PRAGUE_11));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("cholupice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("jinonice",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("josefov", Set.of(User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kamýk", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("karlín", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kbely", Set.of(User.PragueDistrict.PRAGUE_19));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("klánovice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kobylisy", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("koloděje", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kolovraty", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("komořany", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("košíře", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("královice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("krč", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("křeslice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kunratice", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kyje", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lahovice", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("letňany", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lhotka", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("libeň",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_8, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("liboc", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("libuš", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lipany", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lipence", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lochkov", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lysolaje", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malá chuchle", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malá strana",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malešice",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("michle",
                Set.of(User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("miškovice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("modřany", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("motol", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nebušice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nedvězí u říčan", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nové město",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nusle",
                Set.of(User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("petrovice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("písnice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("pitkovice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("podolí", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("prosek", Set.of(User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("přední kopanina", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("radlice", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("radotín", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("ruzyně", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("řeporyje",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("řepy", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("satalice", Set.of(User.PragueDistrict.PRAGUE_19));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("sedlec", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("slivenec", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("smíchov", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("sobín", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("staré město", Set.of(User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("stodůlky", Set.of(User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("strašnice",
                Set.of(User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("střešovice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("střížkov",
                Set.of(User.PragueDistrict.PRAGUE_8, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("suchdol", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("šeberov", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("štěrboholy", Set.of(User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("točná", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("troja",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("třebonice",
                Set.of(User.PragueDistrict.PRAGUE_17, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("třeboradice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("uhříněves", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("újezd u průhonic", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("újezd nad lesy", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("veleslavín", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("velká chuchle", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vinohrady",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_3,
                        User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vinoř", Set.of(User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vokovice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vršovice", Set.of(User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vysočany",
                Set.of(User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vyšehrad", Set.of(User.PragueDistrict.PRAGUE_2));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("záběhlice",
                Set.of(User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zadní kopanina", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zbraslav", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zličín", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("žižkov",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_8));
    }

    /**
     * Build search URL for Bezrealitky based on user preferences
     */
    public String buildSearchUrl(Set<User.PragueDistrict> districts,
            Set<User.FlatType> flatTypes,
            BigDecimal minPrice,
            BigDecimal maxPrice) {
        StringBuilder url = new StringBuilder(BASE_URL + SEARCH_PATH);
        List<String> params = new ArrayList<>();

        // Basic parameters for apartment rental
        params.add("offerType=PRONAJEM");
        params.add("estateType=BYT");
        params.add("currency=CZK");

        // Price range
        if (minPrice != null) {
            params.add("priceFrom=" + minPrice.intValue());
        }
        if (maxPrice != null) {
            params.add("priceTo=" + maxPrice.intValue());
        }

        // Districts - Bezrealitky uses OSM region IDs
        if (districts != null && !districts.isEmpty()) {
            List<String> osmIds = new ArrayList<>();
            for (User.PragueDistrict district : districts) {
                String osmId = DISTRICT_OSM_MAPPING.get(district);
                if (osmId != null) {
                    osmIds.add(osmId);
                }
            }
            if (!osmIds.isEmpty()) {
                params.add("regionOsmIds=" + String.join(",", osmIds));
            }
        }

        // Build final URL
        if (!params.isEmpty()) {
            url.append("?").append(String.join("&", params));
        }

        return url.toString();
    }

    /**
     * Scrape apartments from Bezrealitky based on search URL
     */
    public List<Apartment> scrapeApartments(String searchUrl) throws IOException {
        log.info("Starting to scrape apartments from Bezrealitky: {}", searchUrl);

        List<Apartment> apartments = new ArrayList<>();

        try {
            Document doc = Jsoup.connect(searchUrl)
                    .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .header("Accept-Encoding", "gzip, deflate, br, zstd")
                    .header("Connection", "keep-alive")
                    .header("Upgrade-Insecure-Requests", "1")
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Site", "none")
                    .header("Sec-Fetch-User", "?1")
                    .timeout(30000)
                    .get();

            // Find property card elements
            Elements propertyCards = doc.select("article.PropertyCard_propertyCard__moO_5");
            log.info("Found {} property cards", propertyCards.size());

            for (Element propertyCard : propertyCards) {
                try {
                    Apartment apartment = parsePropertyCard(propertyCard);
                    if (apartment != null) {
                        apartments.add(apartment);
                    }

                    // Add small delay between requests to be respectful
                    Thread.sleep(1000);
                } catch (Exception e) {
                    log.warn("Error parsing property card: {}", e.getMessage());
                }
            }

        } catch (IOException e) {
            log.error("Error scraping apartments from {}: {}", searchUrl, e.getMessage());
            throw e;
        }

        log.info("Successfully scraped {} apartments from Bezrealitky", apartments.size());
        return apartments;
    }

    /**
     * Parse individual property card to create Apartment object
     */
    private Apartment parsePropertyCard(Element propertyCard) {
        try {
            // Extract the link to the full listing
            Element linkElement = propertyCard.select("a[href*='/nemovitosti-byty-domy/']").first();
            if (linkElement == null) {
                log.debug("No link found in property card");
                return null;
            }

            String href = linkElement.attr("href");
            if (href.isEmpty()) {
                return null;
            }

            // Extract listing ID from URL
            Matcher idMatcher = LISTING_ID_PATTERN.matcher(href);
            if (!idMatcher.find()) {
                log.debug("Could not extract listing ID from URL: {}", href);
                return null;
            }
            String listingId = idMatcher.group(1);

            // Build full URL
            String fullUrl = href.startsWith("http") ? href : BASE_URL + href;

            // Create apartment object
            Apartment apartment = new Apartment(Apartment.ApartmentSource.BEZREALITKY, listingId, fullUrl);

            // Extract title from headline
            Element titleElement = propertyCard.select(".PropertyCard_propertyCardLabel__HN3Jo").first();
            if (titleElement != null) {
                apartment.setTitle(titleElement.text().trim());
            }

            // Extract address
            Element addressElement = propertyCard.select(".PropertyCard_propertyCardAddress__hNqyR").first();
            if (addressElement != null) {
                String address = addressElement.text().trim();
                apartment.setAddress(address);

                // Extract districts from address using improved logic
                Set<User.PragueDistrict> districts = extractDistrictsFromAddress(address);
                if (!districts.isEmpty()) {
                    apartment.setDistricts(districts);
                    log.debug("Extracted districts {} from address: {}", districts, address);
                } else {
                    log.debug("No districts found for address: {}", address);
                    // Skip apartments that are not in Prague - this filters out listings like
                    // "Bádensko-Württembersko"
                    if (address != null && !address.toLowerCase().contains("praha")) {
                        log.debug("Skipping apartment {} - not in Prague: {}", listingId, address);
                        return null;
                    }
                }
            }

            // Extract price - this is REQUIRED
            Element priceElement = propertyCard.select(".PropertyPrice_propertyPriceAmount__WdEE1").first();
            BigDecimal price = null;
            if (priceElement != null) {
                String priceText = priceElement.text().trim();
                price = extractPrice(priceText);
            }

            // If no price found, try alternative selectors
            if (price == null) {
                Elements alternativePriceElements = propertyCard
                        .select(".PropertyPrice_propertyPrice__5jYQ6, .price, [class*='price']");
                for (Element altPriceElement : alternativePriceElements) {
                    String priceText = altPriceElement.text().trim();
                    price = extractPrice(priceText);
                    if (price != null) {
                        log.debug("Found price using alternative selector: {}", priceText);
                        break;
                    }
                }
            }

            // Skip apartments without price - this is required field
            if (price == null) {
                log.warn("Skipping apartment {} - no price found. HTML: {}", listingId,
                        propertyCard.outerHtml().substring(0, Math.min(500, propertyCard.outerHtml().length())));
                return null;
            }

            apartment.setPricePerMonth(price);

            // Extract additional fees
            Element additionalFeesElement = propertyCard.select(".PropertyPrice_propertyPriceAdditional__5jYQ6")
                    .first();
            if (additionalFeesElement != null) {
                String additionalFeesText = additionalFeesElement.text().trim();
                BigDecimal additionalFees = extractPrice(additionalFeesText);
                if (additionalFees != null) {
                    apartment.setUtilityFees(additionalFees);
                }
            }

            // Extract features (flat type and area)
            Elements featureElements = propertyCard.select(".FeaturesList_featuresListItem__RYf_f span");
            for (Element feature : featureElements) {
                String featureText = feature.text().trim();

                // Try to extract flat type
                User.FlatType flatType = parseFlatType(featureText);
                if (flatType != null) {
                    apartment.setFlatType(flatType);
                }

                // Try to extract area
                Matcher areaMatcher = AREA_PATTERN.matcher(featureText);
                if (areaMatcher.find()) {
                    try {
                        apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
                    } catch (NumberFormatException e) {
                        log.debug("Could not parse area: {}", areaMatcher.group(1));
                    }
                }
            }

            // Extract description from features text
            Element descriptionElement = propertyCard.select("p.text-caption").first();
            if (descriptionElement != null) {
                apartment.setDescription(descriptionElement.text().trim());
            }

            // Set timestamps
            apartment.setFirstSeen(LocalDateTime.now());
            apartment.setLastSeen(LocalDateTime.now());

            // Store raw HTML for debugging
            apartment.setScrapedData(propertyCard.outerHtml());

            // Final validation before returning
            if (apartment.getTitle() == null || apartment.getTitle().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no title found", listingId);
                return null;
            }

            if (apartment.getAddress() == null || apartment.getAddress().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no address found", listingId);
                return null;
            }

            log.debug("Successfully parsed apartment: {} - {} - {} CZK",
                    listingId, apartment.getTitle(), apartment.getPricePerMonth());

            return apartment;

        } catch (Exception e) {
            log.warn("Error parsing property card: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract price from text
     */
    private BigDecimal extractPrice(String priceText) {
        if (priceText == null || priceText.isEmpty()) {
            return null;
        }

        log.debug("Attempting to extract price from: '{}'", priceText);

        // Try the main pattern first
        Matcher priceMatcher = PRICE_PATTERN.matcher(priceText);
        if (priceMatcher.find()) {
            String priceStr = priceMatcher.group(1)
                    .replaceAll("\\s+", "")
                    .replaceAll(",", "");
            try {
                BigDecimal price = new BigDecimal(priceStr);
                log.debug("Successfully extracted price: {}", price);
                return price;
            } catch (NumberFormatException e) {
                log.debug("Could not parse price from pattern match: {}", priceMatcher.group(1));
            }
        }

        // Try alternative patterns for different price formats
        String[] alternativePatterns = {
                "([0-9\\s,]+)\\s*CZK", // "25000 CZK"
                "([0-9\\s,]+)\\s*czk", // "25000 czk"
                "([0-9\\s,]+)\\s*Kč/měsíc", // "25000 Kč/měsíc"
                "([0-9\\s,]+)\\s*/\\s*měsíc", // "25000 / měsíc"
                "([0-9\\s,]+)\\s*za\\s*měsíc", // "25000 za měsíc"
                "([0-9\\s,]+)", // Just numbers
        };

        for (String patternStr : alternativePatterns) {
            Pattern pattern = Pattern.compile(patternStr);
            Matcher matcher = pattern.matcher(priceText);
            if (matcher.find()) {
                String priceStr = matcher.group(1)
                        .replaceAll("\\s+", "")
                        .replaceAll(",", "");
                try {
                    BigDecimal price = new BigDecimal(priceStr);
                    // Sanity check - price should be reasonable for Prague rentals
                    if (price.compareTo(new BigDecimal(5000)) >= 0 &&
                            price.compareTo(new BigDecimal(200000)) <= 0) {
                        log.debug("Successfully extracted price using alternative pattern '{}': {}", patternStr, price);
                        return price;
                    } else {
                        log.debug("Price {} from pattern '{}' failed sanity check", price, patternStr);
                    }
                } catch (NumberFormatException e) {
                    log.debug("Could not parse price from alternative pattern '{}': {}", patternStr, matcher.group(1));
                }
            }
        }

        log.debug("Failed to extract price from: '{}'", priceText);
        return null;
    }

    /**
     * Extract districts from address string using improved logic
     */
    private Set<User.PragueDistrict> extractDistrictsFromAddress(String address) {
        Set<User.PragueDistrict> districts = new HashSet<>();

        if (address == null || address.isEmpty()) {
            return districts;
        }

        String lowerAddress = address.toLowerCase();
        log.debug("Processing address for district extraction: {}", address);

        // First, try to extract subdistrict using pattern "Praha - Subdistrict"
        Matcher subdistrictMatcher = SUBDISTRICT_PATTERN.matcher(address);
        if (subdistrictMatcher.find()) {
            String subdistrict = subdistrictMatcher.group(1).toLowerCase().trim();
            log.debug("Extracted subdistrict: {}", subdistrict);

            Set<User.PragueDistrict> mappedDistricts = SUBDISTRICT_TO_DISTRICT_MAPPING.get(subdistrict);
            if (mappedDistricts != null && !mappedDistricts.isEmpty()) {
                districts.addAll(mappedDistricts);
                log.debug("Mapped subdistrict '{}' to districts: {}", subdistrict, mappedDistricts);
                return districts;
            }
        }

        // Fallback: Check for direct district names in address
        for (User.PragueDistrict district : User.PragueDistrict.values()) {
            String districtName = district.getDisplay().toLowerCase();
            if (lowerAddress.contains(districtName)) {
                districts.add(district);
                log.debug("Found direct district match: {}", district);
            }

            // Also check for district numbers
            String districtNumber = districtName.replaceAll(".*?([0-9]+).*", "$1");
            if (lowerAddress.contains("praha " + districtNumber) ||
                    lowerAddress.contains("praha-" + districtNumber)) {
                districts.add(district);
                log.debug("Found district number match: {}", district);
            }
        }

        // Additional subdistrict mappings for common cases not caught by pattern
        if (districts.isEmpty()) {
            // Check for additional subdistrict names in address
            for (Map.Entry<String, Set<User.PragueDistrict>> entry : SUBDISTRICT_TO_DISTRICT_MAPPING.entrySet()) {
                if (lowerAddress.contains(entry.getKey())) {
                    districts.addAll(entry.getValue());
                    log.debug("Found subdistrict '{}' in address, mapped to districts: {}", entry.getKey(),
                            entry.getValue());
                    break; // Take first match to avoid overlaps
                }
            }
        }

        return districts;
    }

    /**
     * Parse flat type from string
     */
    private User.FlatType parseFlatType(String flatTypeStr) {
        if (flatTypeStr == null || flatTypeStr.isEmpty()) {
            return null;
        }

        String normalized = flatTypeStr.toLowerCase().trim();

        // Pattern matching for common variations
        if (normalized.matches("1\\+0|1\\s*\\+\\s*0|garsonka|garsoniéra")) {
            return User.FlatType.ONE_ROOM;
        }
        if (normalized.matches("1\\+kk|1\\s*\\+\\s*kk")) {
            return User.FlatType.ONE_PLUS_KK;
        }
        if (normalized.matches("1\\+1|1\\s*\\+\\s*1")) {
            return User.FlatType.ONE_PLUS_ONE;
        }
        if (normalized.matches("2\\+kk|2\\s*\\+\\s*kk")) {
            return User.FlatType.TWO_PLUS_KK;
        }
        if (normalized.matches("2\\+1|2\\s*\\+\\s*1")) {
            return User.FlatType.TWO_PLUS_ONE;
        }
        if (normalized.matches("3\\+kk|3\\s*\\+\\s*kk")) {
            return User.FlatType.THREE_PLUS_KK;
        }
        if (normalized.matches("3\\+1|3\\s*\\+\\s*1")) {
            return User.FlatType.THREE_PLUS_ONE;
        }
        if (normalized.matches("4\\+kk|4\\s*\\+\\s*kk")) {
            return User.FlatType.FOUR_PLUS_KK;
        }
        if (normalized.matches("4\\+1|4\\s*\\+\\s*1")) {
            return User.FlatType.FOUR_PLUS_ONE;
        }
        if (normalized.matches("5\\+kk|5\\s*\\+\\s*kk")) {
            return User.FlatType.FIVE_PLUS_KK;
        }
        if (normalized.matches("5\\+1|5\\s*\\+\\s*1")) {
            return User.FlatType.FIVE_PLUS_ONE;
        }
        if (normalized.matches("6\\+.*|[6-9]\\+.*")) {
            return User.FlatType.SIX_PLUS;
        }

        return null;
    }
}
