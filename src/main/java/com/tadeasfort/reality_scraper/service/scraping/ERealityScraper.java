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
public class ERealityScraper {

    private static final String BASE_URL = "https://www.ereality.cz";
    private static final String SEARCH_PATH = "/pronajem/byty/";

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s,]+)\\s*Kč");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m²");
    private static final Pattern LISTING_ID_PATTERN = Pattern.compile("/detail/[^/]+/([a-f0-9]+)");
    private static final Pattern FLAT_TYPE_PATTERN = Pattern.compile("(\\d+\\+(?:kk|\\d+))");

    // District mapping for eReality URLs
    private static final Map<User.PragueDistrict, String> DISTRICT_MAPPING = Map.of(
            User.PragueDistrict.PRAGUE_1, "praha_1",
            User.PragueDistrict.PRAGUE_2, "praha_2",
            User.PragueDistrict.PRAGUE_3, "praha_3",
            User.PragueDistrict.PRAGUE_4, "praha_4",
            User.PragueDistrict.PRAGUE_5, "praha_5",
            User.PragueDistrict.PRAGUE_6, "praha_6",
            User.PragueDistrict.PRAGUE_7, "praha_7",
            User.PragueDistrict.PRAGUE_8, "praha_8",
            User.PragueDistrict.PRAGUE_9, "praha_9",
            User.PragueDistrict.PRAGUE_10, "praha_10");

    // Flat type mapping for eReality URLs
    private static final Map<User.FlatType, String> FLAT_TYPE_MAPPING = new HashMap<>();

    static {
        FLAT_TYPE_MAPPING.put(User.FlatType.ONE_ROOM, "1_0");
        FLAT_TYPE_MAPPING.put(User.FlatType.ONE_PLUS_KK, "1_kk");
        FLAT_TYPE_MAPPING.put(User.FlatType.ONE_PLUS_ONE, "1_1");
        FLAT_TYPE_MAPPING.put(User.FlatType.TWO_PLUS_KK, "2_kk");
        FLAT_TYPE_MAPPING.put(User.FlatType.TWO_PLUS_ONE, "2_1");
        FLAT_TYPE_MAPPING.put(User.FlatType.THREE_PLUS_KK, "3_kk");
        FLAT_TYPE_MAPPING.put(User.FlatType.THREE_PLUS_ONE, "3_1");
        FLAT_TYPE_MAPPING.put(User.FlatType.FOUR_PLUS_KK, "4_kk");
        FLAT_TYPE_MAPPING.put(User.FlatType.FOUR_PLUS_ONE, "4_1");
        FLAT_TYPE_MAPPING.put(User.FlatType.FIVE_PLUS_KK, "5_kk");
        FLAT_TYPE_MAPPING.put(User.FlatType.FIVE_PLUS_ONE, "5_1");
    }

    // Subdistrict to district mapping for eReality
    private static final Map<String, User.PragueDistrict> SUBDISTRICT_TO_DISTRICT_MAPPING = new HashMap<>();

    static {
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("staré město", User.PragueDistrict.PRAGUE_1);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malá strana", User.PragueDistrict.PRAGUE_1);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hradčany", User.PragueDistrict.PRAGUE_1);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("josefov", User.PragueDistrict.PRAGUE_1);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nové město", User.PragueDistrict.PRAGUE_2);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vinohrady", User.PragueDistrict.PRAGUE_2);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vyšehrad", User.PragueDistrict.PRAGUE_2);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nusle", User.PragueDistrict.PRAGUE_2);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("žižkov", User.PragueDistrict.PRAGUE_3);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("strašnice", User.PragueDistrict.PRAGUE_3);
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vysočany", User.PragueDistrict.PRAGUE_3);
    }

    /**
     * Build search URL for eReality based on user preferences
     */
    public String buildSearchUrl(Set<User.PragueDistrict> districts,
            Set<User.FlatType> flatTypes,
            BigDecimal minPrice,
            BigDecimal maxPrice) {
        StringBuilder url = new StringBuilder(BASE_URL + SEARCH_PATH);

        // Add flat types to URL path
        if (flatTypes != null && !flatTypes.isEmpty()) {
            List<String> flatTypeStrings = new ArrayList<>();
            for (User.FlatType flatType : flatTypes) {
                String mapped = FLAT_TYPE_MAPPING.get(flatType);
                if (mapped != null) {
                    flatTypeStrings.add(mapped);
                }
            }
            if (!flatTypeStrings.isEmpty()) {
                url.append(String.join("/", flatTypeStrings)).append("/");
            }
        }

        // Add districts to URL path
        if (districts != null && !districts.isEmpty()) {
            List<String> districtStrings = new ArrayList<>();
            for (User.PragueDistrict district : districts) {
                String mapped = DISTRICT_MAPPING.get(district);
                if (mapped != null) {
                    districtStrings.add(mapped);
                }
            }
            if (!districtStrings.isEmpty()) {
                url.append(String.join("/", districtStrings)).append("/");
            }
        }

        // Add query parameters
        List<String> params = new ArrayList<>();
        params.add("ordr=DEF");

        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) > 0) {
            params.add("cena_od=" + minPrice.intValue());
        }
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) > 0) {
            params.add("cena_do=" + maxPrice.intValue());
        }

        if (!params.isEmpty()) {
            url.append("?").append(String.join("&", params));
        }

        return url.toString();
    }

    /**
     * Scrape apartments from eReality based on search URL
     */
    public List<Apartment> scrapeApartments(String searchUrl) throws IOException {
        log.info("Starting to scrape apartments from eReality: {}", searchUrl);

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
                    .header("Sec-Fetch-Site", "same-origin")
                    .header("Sec-Fetch-User", "?1")
                    .timeout(30000)
                    .get();

            // Find property elements - looking for elements with ereality-property-content
            // class
            Elements propertyElements = doc.select(".ereality-property-content");
            log.info("Found {} property elements", propertyElements.size());

            for (Element propertyElement : propertyElements) {
                try {
                    Apartment apartment = parsePropertyElement(propertyElement);
                    if (apartment != null) {
                        apartments.add(apartment);
                    }

                    // Add small delay between requests to be respectful
                    Thread.sleep(1000);
                } catch (Exception e) {
                    log.warn("Error parsing property element: {}", e.getMessage());
                }
            }

        } catch (IOException e) {
            log.error("Error scraping apartments from {}: {}", searchUrl, e.getMessage());
            throw e;
        }

        log.info("Successfully scraped {} apartments from eReality", apartments.size());
        return apartments;
    }

    /**
     * Parse individual property element to create Apartment object
     */
    private Apartment parsePropertyElement(Element propertyElement) {
        try {
            // Find the link element
            Element linkElement = propertyElement.select("a.ereality-property-description").first();
            if (linkElement == null) {
                log.debug("No link found in property element");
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
            Apartment apartment = new Apartment(Apartment.ApartmentSource.EREALITY, listingId, fullUrl);

            // Extract title from heading
            Element titleElement = linkElement.select("strong.ereality-property-heading").first();
            if (titleElement != null) {
                apartment.setTitle(titleElement.text().trim());
            }

            // Extract locality/address
            Element localityElement = linkElement.select("p.ereality-property-locality").first();
            if (localityElement != null) {
                String locality = localityElement.text().trim();
                apartment.setAddress(locality);

                // Extract districts from locality
                Set<User.PragueDistrict> districts = extractDistrictsFromLocality(locality);
                if (!districts.isEmpty()) {
                    apartment.setDistricts(districts);
                    log.debug("Extracted districts {} from locality: {}", districts, locality);
                }
            }

            // Extract description text for flat type and area
            Element descriptionTextElement = linkElement.select("p.ereality-property-text").first();
            if (descriptionTextElement != null) {
                String descriptionText = descriptionTextElement.text().trim();
                apartment.setDescription(descriptionText);

                // Extract flat type from description
                User.FlatType flatType = extractFlatTypeFromText(descriptionText);
                if (flatType != null) {
                    apartment.setFlatType(flatType);
                }

                // Extract area from description
                Matcher areaMatcher = AREA_PATTERN.matcher(descriptionText);
                if (areaMatcher.find()) {
                    try {
                        apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
                    } catch (NumberFormatException e) {
                        log.debug("Could not parse area: {}", areaMatcher.group(1));
                    }
                }
            }

            // Extract price from the price element (sibling of content)
            Element priceElement = propertyElement.parent().select(".ereality-property-price").first();
            if (priceElement != null) {
                String priceText = priceElement.text().trim();
                BigDecimal price = extractPrice(priceText);
                if (price != null) {
                    apartment.setPricePerMonth(price);
                } else {
                    log.warn("Could not extract price from: {}", priceText);
                    return null; // Price is required
                }
            } else {
                log.warn("No price element found for apartment {}", listingId);
                return null; // Price is required
            }

            // Extract agency name
            Element agencyElement = linkElement.select("p.ereality-property-agency").first();
            if (agencyElement != null) {
                String agencyText = agencyElement.text().trim();
                if (agencyText.startsWith("zdroj: ")) {
                    apartment.setAgencyName(agencyText.substring(7));
                }
            }

            // Set timestamps
            apartment.setFirstSeen(LocalDateTime.now());
            apartment.setLastSeen(LocalDateTime.now());

            // Store raw HTML for debugging
            apartment.setScrapedData(propertyElement.outerHtml());

            // Final validation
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
            log.warn("Error parsing property element: {}", e.getMessage());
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

        // Remove common price suffixes
        String cleanText = priceText.replaceAll("(?i)/měsíc", "").trim();

        Matcher priceMatcher = PRICE_PATTERN.matcher(cleanText);
        if (priceMatcher.find()) {
            String priceStr = priceMatcher.group(1)
                    .replaceAll("\\s+", "")
                    .replaceAll(",", "");
            try {
                BigDecimal price = new BigDecimal(priceStr);
                // Sanity check - price should be reasonable for Prague rentals
                if (price.compareTo(new BigDecimal(5000)) >= 0 &&
                        price.compareTo(new BigDecimal(200000)) <= 0) {
                    log.debug("Successfully extracted price: {}", price);
                    return price;
                } else {
                    log.debug("Price {} failed sanity check", price);
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse price: {}", priceMatcher.group(1));
            }
        }

        log.debug("Failed to extract price from: '{}'", priceText);
        return null;
    }

    /**
     * Extract districts from locality string
     */
    private Set<User.PragueDistrict> extractDistrictsFromLocality(String locality) {
        Set<User.PragueDistrict> districts = new HashSet<>();

        if (locality == null || locality.isEmpty()) {
            return districts;
        }

        String lowerLocality = locality.toLowerCase();
        log.debug("Processing locality for district extraction: {}", locality);

        // First try direct district number matching
        Pattern districtPattern = Pattern.compile("praha\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher districtMatcher = districtPattern.matcher(locality);
        if (districtMatcher.find()) {
            String districtNumber = districtMatcher.group(1);
            User.PragueDistrict district = parseDistrictNumber(districtNumber);
            if (district != null) {
                districts.add(district);
                log.debug("Found direct district match: {}", district);
                return districts;
            }
        }

        // Try subdistrict mapping
        for (Map.Entry<String, User.PragueDistrict> entry : SUBDISTRICT_TO_DISTRICT_MAPPING.entrySet()) {
            if (lowerLocality.contains(entry.getKey())) {
                districts.add(entry.getValue());
                log.debug("Found subdistrict '{}' in locality, mapped to district: {}", entry.getKey(),
                        entry.getValue());
                break; // Take first match to avoid overlaps
            }
        }

        return districts;
    }

    /**
     * Parse district number to PragueDistrict enum
     */
    private User.PragueDistrict parseDistrictNumber(String districtNumber) {
        try {
            int number = Integer.parseInt(districtNumber);
            return switch (number) {
                case 1 -> User.PragueDistrict.PRAGUE_1;
                case 2 -> User.PragueDistrict.PRAGUE_2;
                case 3 -> User.PragueDistrict.PRAGUE_3;
                case 4 -> User.PragueDistrict.PRAGUE_4;
                case 5 -> User.PragueDistrict.PRAGUE_5;
                case 6 -> User.PragueDistrict.PRAGUE_6;
                case 7 -> User.PragueDistrict.PRAGUE_7;
                case 8 -> User.PragueDistrict.PRAGUE_8;
                case 9 -> User.PragueDistrict.PRAGUE_9;
                case 10 -> User.PragueDistrict.PRAGUE_10;
                case 11 -> User.PragueDistrict.PRAGUE_11;
                case 12 -> User.PragueDistrict.PRAGUE_12;
                case 13 -> User.PragueDistrict.PRAGUE_13;
                case 14 -> User.PragueDistrict.PRAGUE_14;
                case 15 -> User.PragueDistrict.PRAGUE_15;
                case 16 -> User.PragueDistrict.PRAGUE_16;
                case 17 -> User.PragueDistrict.PRAGUE_17;
                case 18 -> User.PragueDistrict.PRAGUE_18;
                case 19 -> User.PragueDistrict.PRAGUE_19;
                case 20 -> User.PragueDistrict.PRAGUE_20;
                case 21 -> User.PragueDistrict.PRAGUE_21;
                case 22 -> User.PragueDistrict.PRAGUE_22;
                default -> null;
            };
        } catch (NumberFormatException e) {
            log.warn("Could not parse district number: {}", districtNumber);
            return null;
        }
    }

    /**
     * Extract flat type from description text
     */
    private User.FlatType extractFlatTypeFromText(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        String normalized = text.toLowerCase().trim();

        // Look for patterns like "Dispozice: 2+kk" or just "2+kk"
        Matcher flatTypeMatcher = FLAT_TYPE_PATTERN.matcher(normalized);
        if (flatTypeMatcher.find()) {
            String flatTypeStr = flatTypeMatcher.group(1);
            return parseFlatType(flatTypeStr);
        }

        return null;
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
        if (normalized.matches("1\\+0|1\\s*\\+\\s*0")) {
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