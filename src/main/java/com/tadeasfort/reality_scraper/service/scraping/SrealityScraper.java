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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SrealityScraper {

    private static final String BASE_URL = "https://www.sreality.cz";
    private static final String SEARCH_PATH = "/hledani/pronajem/byty/";

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s]+)\\s*Kč");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m²");
    private static final Pattern FLAT_TYPE_PATTERN = Pattern.compile("(\\d+\\+(?:kk|\\d+)|pokoj|atypický|6-a-vice)");
    private static final Pattern LISTING_ID_PATTERN = Pattern.compile("/detail/[^/]+/[^/]+/[^/]+/[^/]+/([0-9]+)");

    // Sreality parameter mappings
    private static final Map<User.FlatType, String> FLAT_TYPE_MAPPING = new HashMap<>() {
        {
            put(User.FlatType.ONE_ROOM, "1+0");
            put(User.FlatType.ONE_PLUS_KK, "1+kk");
            put(User.FlatType.ONE_PLUS_ONE, "1+1");
            put(User.FlatType.TWO_PLUS_KK, "2+kk");
            put(User.FlatType.TWO_PLUS_ONE, "2+1");
            put(User.FlatType.THREE_PLUS_KK, "3+kk");
            put(User.FlatType.THREE_PLUS_ONE, "3+1");
            put(User.FlatType.FOUR_PLUS_KK, "4+kk");
            put(User.FlatType.FOUR_PLUS_ONE, "4+1");
            put(User.FlatType.FIVE_PLUS_KK, "5+kk");
            put(User.FlatType.FIVE_PLUS_ONE, "5+1");
            put(User.FlatType.SIX_PLUS, "6-a-vice");
        }
    };

    /**
     * Build search URL based on user preferences
     */
    public String buildSearchUrl(Set<User.PragueDistrict> districts,
            Set<User.FlatType> flatTypes,
            BigDecimal minPrice,
            BigDecimal maxPrice) {

        StringBuilder url = new StringBuilder(BASE_URL + SEARCH_PATH);

        // Add districts
        if (districts != null && !districts.isEmpty()) {
            String districtString = districts.stream()
                    .map(this::mapDistrict)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
            url.append(districtString);
        } else {
            // Default to all Prague districts if none specified
            url.append(
                    "praha-1,praha-2,praha-3,praha-4,praha-5,praha-6,praha-7,praha-8,praha-9,praha-10,praha-11,praha-12,praha-13,praha-14,praha-15,praha-16,praha-17,praha-18,praha-19,praha-20,praha-21,praha-22");
        }

        // Add query parameters
        List<String> params = new ArrayList<>();

        // Flat types
        if (flatTypes != null && !flatTypes.isEmpty()) {
            String flatTypeString = flatTypes.stream()
                    .map(FLAT_TYPE_MAPPING::get)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
            if (!flatTypeString.isEmpty()) {
                params.add("velikost=" + URLEncoder.encode(flatTypeString, StandardCharsets.UTF_8));
            }
        }

        // Price range
        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) > 0) {
            params.add("cena-od=" + minPrice.intValue());
        }
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) > 0) {
            params.add("cena-do=" + maxPrice.intValue());
        }

        // Default filters for better results
        params.add("stav=dobry-stav,novostavby,po-rekonstrukci,pred-rekonstrukci,velmi-dobry-stav");
        params.add("vlastnictvi=druzstevni,osobni,statni-obecni");
        params.add("vybaveni=nevybaveny,vybaveny");

        if (!params.isEmpty()) {
            url.append("?").append(String.join("&", params));
        }

        return url.toString();
    }

    /**
     * Scrape apartments from Sreality based on search URL
     */
    public List<Apartment> scrapeApartments(String searchUrl) throws IOException {
        log.info("Starting to scrape apartments from: {}", searchUrl);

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

            // Find listing elements - these contain the href to individual listings
            Elements listingElements = doc.select("a[href*='/detail/']");

            log.info("Found {} potential listing links", listingElements.size());

            for (Element listingElement : listingElements) {
                try {
                    Apartment apartment = parseListingElement(listingElement);
                    if (apartment != null) {
                        apartments.add(apartment);
                    }

                    // Add small delay between requests to be respectful
                    Thread.sleep(1000);
                } catch (Exception e) {
                    log.warn("Error parsing listing element: {}", e.getMessage());
                }
            }

        } catch (IOException e) {
            log.error("Error scraping apartments from {}: {}", searchUrl, e.getMessage());
            throw e;
        }

        log.info("Successfully scraped {} apartments", apartments.size());
        return apartments;
    }

    /**
     * Parse individual listing element to create Apartment object
     */
    private Apartment parseListingElement(Element listingElement) {
        try {
            String href = listingElement.attr("href");
            if (href.isEmpty()) {
                return null;
            }

            // Extract listing ID from URL
            Matcher idMatcher = LISTING_ID_PATTERN.matcher(href);
            if (!idMatcher.find()) {
                return null;
            }
            String listingId = idMatcher.group(1);

            // Build full URL
            String fullUrl = href.startsWith("http") ? href : BASE_URL + href;

            // Create apartment object
            Apartment apartment = new Apartment(Apartment.ApartmentSource.SREALITY, listingId, fullUrl);

            // Parse text content for apartment details
            String textContent = listingElement.text();

            // Extract title and basic info
            Elements titleElements = listingElement.select("p");
            if (!titleElements.isEmpty()) {
                apartment.setTitle(titleElements.first().text());
            }

            // Extract price
            Matcher priceMatcher = PRICE_PATTERN.matcher(textContent);
            if (priceMatcher.find()) {
                String priceStr = priceMatcher.group(1).replaceAll("\\s+", "");
                try {
                    BigDecimal price = new BigDecimal(priceStr);
                    apartment.setPricePerMonth(price);
                } catch (NumberFormatException e) {
                    log.warn("Could not parse price: {}", priceMatcher.group(1));
                }
            }

            // Extract area
            Matcher areaMatcher = AREA_PATTERN.matcher(textContent);
            if (areaMatcher.find()) {
                try {
                    apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
                } catch (NumberFormatException e) {
                    log.warn("Could not parse area: {}", areaMatcher.group(1));
                }
            }

            // Extract flat type
            Matcher flatTypeMatcher = FLAT_TYPE_PATTERN.matcher(textContent);
            if (flatTypeMatcher.find()) {
                String flatTypeStr = flatTypeMatcher.group(1);
                User.FlatType flatType = parseFlatType(flatTypeStr);
                apartment.setFlatType(flatType);
            }

            // Extract address from text content
            // Usually appears after the flat type info
            String address = extractAddress(textContent);
            if (!address.isEmpty()) {
                apartment.setAddress(address);
            }

            // Extract district by fetching apartment detail page
            User.PragueDistrict district = extractDistrictFromDetailPage(fullUrl);
            apartment.setDistrict(district);

            // Set timestamps
            apartment.setFirstSeen(LocalDateTime.now());
            apartment.setLastSeen(LocalDateTime.now());

            // Store raw data for debugging
            apartment.setScrapedData(textContent);

            return apartment;

        } catch (Exception e) {
            log.warn("Error parsing listing element: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract district information from apartment detail page breadcrumb
     */
    private User.PragueDistrict extractDistrictFromDetailPage(String apartmentUrl) {
        try {
            Document detailDoc = Jsoup.connect(apartmentUrl)
                    .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .timeout(15000)
                    .get();

            // Look for JSON-LD breadcrumb data
            Elements scripts = detailDoc.select("script[type=application/ld+json]");
            for (Element script : scripts) {
                String jsonContent = script.html();
                if (jsonContent.contains("BreadcrumbList")) {
                    // Parse breadcrumb to find district
                    // Looking for pattern like "Praha 7" in position 5
                    Pattern districtPattern = Pattern.compile("\"name\"\\s*:\\s*\"Praha\\s+(\\d+)\"");
                    Matcher matcher = districtPattern.matcher(jsonContent);
                    if (matcher.find()) {
                        String districtNumber = matcher.group(1);
                        return parseDistrictNumber(districtNumber);
                    }
                }
            }

            // Fallback: try to extract from page title or meta description
            String title = detailDoc.title();
            if (title != null) {
                Pattern titleDistrictPattern = Pattern.compile("Praha\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
                Matcher titleMatcher = titleDistrictPattern.matcher(title);
                if (titleMatcher.find()) {
                    String districtNumber = titleMatcher.group(1);
                    return parseDistrictNumber(districtNumber);
                }
            }

            log.debug("Could not extract district from detail page: {}", apartmentUrl);
            return null;

        } catch (Exception e) {
            log.warn("Error extracting district from detail page {}: {}", apartmentUrl, e.getMessage());
            return null;
        }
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
     * Parse flat type from string
     */
    private User.FlatType parseFlatType(String flatTypeStr) {
        if (flatTypeStr == null)
            return null;

        String normalized = flatTypeStr.toLowerCase().trim();

        return switch (normalized) {
            case "1+0" -> User.FlatType.ONE_ROOM;
            case "1+kk" -> User.FlatType.ONE_PLUS_KK;
            case "1+1" -> User.FlatType.ONE_PLUS_ONE;
            case "2+kk" -> User.FlatType.TWO_PLUS_KK;
            case "2+1" -> User.FlatType.TWO_PLUS_ONE;
            case "3+kk" -> User.FlatType.THREE_PLUS_KK;
            case "3+1" -> User.FlatType.THREE_PLUS_ONE;
            case "4+kk" -> User.FlatType.FOUR_PLUS_KK;
            case "4+1" -> User.FlatType.FOUR_PLUS_ONE;
            case "5+kk" -> User.FlatType.FIVE_PLUS_KK;
            case "5+1" -> User.FlatType.FIVE_PLUS_ONE;
            case "6+", "6-a-vice" -> User.FlatType.SIX_PLUS;
            default -> null;
        };
    }

    private String extractAddress(String textContent) {
        String[] textParts = textContent.split("\\s+");
        StringBuilder addressBuilder = new StringBuilder();
        boolean foundLocation = false;

        for (String part : textParts) {
            if (part.toLowerCase().contains("praha") || foundLocation) {
                foundLocation = true;
                addressBuilder.append(part).append(" ");
                if (part.matches(".*\\d+.*Kč.*")) {
                    break;
                }
            }
        }

        return addressBuilder.toString().trim();
    }

    private String mapDistrict(User.PragueDistrict district) {
        return switch (district) {
            case PRAGUE_1 -> "praha-1";
            case PRAGUE_2 -> "praha-2";
            case PRAGUE_3 -> "praha-3";
            case PRAGUE_4 -> "praha-4";
            case PRAGUE_5 -> "praha-5";
            case PRAGUE_6 -> "praha-6";
            case PRAGUE_7 -> "praha-7";
            case PRAGUE_8 -> "praha-8";
            case PRAGUE_9 -> "praha-9";
            case PRAGUE_10 -> "praha-10";
            case PRAGUE_11 -> "praha-11";
            case PRAGUE_12 -> "praha-12";
            case PRAGUE_13 -> "praha-13";
            case PRAGUE_14 -> "praha-14";
            case PRAGUE_15 -> "praha-15";
            case PRAGUE_16 -> "praha-16";
            case PRAGUE_17 -> "praha-17";
            case PRAGUE_18 -> "praha-18";
            case PRAGUE_19 -> "praha-19";
            case PRAGUE_20 -> "praha-20";
            case PRAGUE_21 -> "praha-21";
            case PRAGUE_22 -> "praha-22";
        };
    }
}