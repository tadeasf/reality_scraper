package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.util.SubdistrictMapping;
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
public class BytyScraper {

    private static final String BASE_URL = "https://www.byty.cz";
    private static final String SEARCH_PATH = "/byty-pronajem/";

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s,]+)\\s*Kč");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m[²2]");

    // Flat type mapping for Byty.cz disposition codes
    private static final Map<String, User.FlatType> FLAT_TYPE_MAPPING = Map.of(
            "KAT-1739", User.FlatType.ONE_PLUS_KK, // 1+kk
            "KAT-1100", User.FlatType.ONE_PLUS_ONE, // 1+1
            "KAT-1740", User.FlatType.TWO_PLUS_KK, // 2+kk
            "KAT-1101", User.FlatType.TWO_PLUS_ONE, // 2+1
            "KAT-1741", User.FlatType.THREE_PLUS_KK, // 3+kk
            "KAT-1102", User.FlatType.THREE_PLUS_ONE, // 3+1
            "KAT-1742", User.FlatType.FOUR_PLUS_KK, // 4+kk
            "KAT-1103", User.FlatType.FOUR_PLUS_ONE, // 4+1
            "KAT-1743", User.FlatType.FIVE_PLUS_KK, // 5+kk
            "KAT-1681", User.FlatType.FIVE_PLUS_ONE // 5+1 and bigger
    );

    /**
     * Build search URL for Byty.cz based on user preferences
     */
    public String buildSearchUrl(Set<User.FlatType> flatTypes,
            BigDecimal minPrice,
            BigDecimal maxPrice) {
        StringBuilder url = new StringBuilder(BASE_URL + SEARCH_PATH);
        List<String> params = new ArrayList<>();

        // Basic parameters for apartment rental in Prague
        params.add("ausr=0"); // Unknown parameter
        params.add("c=BYTY"); // Category: apartments
        params.add("com=0"); // Unknown parameter
        params.add("o=undefined"); // Unknown parameter
        params.add("t=2"); // Type: rental (2)
        params.add("s=Praha"); // City: Prague

        // Price range
        if (minPrice != null) {
            params.add("p1=" + minPrice.intValue());
        }
        if (maxPrice != null) {
            params.add("p2=" + maxPrice.intValue());
        }

        // Flat types - encode as disposition codes
        if (flatTypes != null && !flatTypes.isEmpty()) {
            List<String> dispositionCodes = new ArrayList<>();
            for (User.FlatType flatType : flatTypes) {
                String code = getDispositionCode(flatType);
                if (code != null) {
                    // Remove "KAT-" prefix for all but the first code
                    if (dispositionCodes.isEmpty()) {
                        dispositionCodes.add(code); // Keep "KAT-" prefix for first
                    } else {
                        dispositionCodes.add(code.replace("KAT-", "")); // Remove prefix for subsequent codes
                    }
                }
            }
            if (!dispositionCodes.isEmpty()) {
                params.add("sp=" + String.join(",", dispositionCodes) + "_");
            }
        }

        // Build final URL
        if (!params.isEmpty()) {
            url.append("?").append(String.join("&", params));
        }

        return url.toString();
    }

    /**
     * Get disposition code for flat type
     */
    private String getDispositionCode(User.FlatType flatType) {
        for (Map.Entry<String, User.FlatType> entry : FLAT_TYPE_MAPPING.entrySet()) {
            if (entry.getValue() == flatType) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * Scrape apartments from Byty.cz based on search URL
     */
    public List<Apartment> scrapeApartments(String searchUrl) throws IOException {
        log.info("Starting to scrape apartments from Byty.cz: {}", searchUrl);

        List<Apartment> apartments = new ArrayList<>();

        try {
            Document doc = Jsoup.connect(searchUrl)
                    .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .header("Accept-Encoding", "gzip, deflate, br, zstd")
                    .header("Referer", "https://duckduckgo.com/")
                    .header("Connection", "keep-alive")
                    .header("Upgrade-Insecure-Requests", "1")
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Site", "cross-site")
                    .header("Sec-Fetch-User", "?1")
                    .header("Priority", "u=0, i")
                    .header("TE", "trailers")
                    .timeout(30000)
                    .ignoreHttpErrors(true) // Add this to handle HTTP errors gracefully
                    .get();

            // Find property card elements - byty.cz uses .sale-item directly
            Elements propertyCards = doc.select("div.sale-item[data-id]");

            if (propertyCards.isEmpty()) {
                // Try alternative selectors if no sale-items are found
                log.debug("No .sale-item elements found, trying alternative selectors");
                propertyCards = doc.select("div.sale-item");

                if (propertyCards.isEmpty()) {
                    // Try even more generic selectors
                    propertyCards = doc.select("[data-id]").select("div");
                }
            }

            log.info("Found {} property cards", propertyCards.size());

            for (Element propertyCard : propertyCards) {
                try {
                    Apartment apartment = parsePropertyCard(propertyCard);
                    if (apartment != null) {
                        apartments.add(apartment);
                    }

                    // Add small delay between requests to be respectful
                    Thread.sleep(500);
                } catch (Exception e) {
                    log.warn("Error parsing property card: {}", e.getMessage());
                }
            }

        } catch (IOException e) {
            log.error("Error scraping apartments from {}: {}", searchUrl, e.getMessage());
            // Return empty list instead of throwing exception for graceful error handling
            return apartments;
        } catch (Exception e) {
            log.error("Unexpected error scraping apartments from {}: {}", searchUrl, e.getMessage());
            return apartments;
        }

        log.info("Successfully scraped {} apartments from Byty.cz", apartments.size());
        return apartments;
    }

    /**
     * Parse individual property card to create Apartment object
     */
    private Apartment parsePropertyCard(Element propertyCard) {
        try {
            // Extract listing ID from data-id attribute
            String dataId = propertyCard.attr("data-id");
            if (dataId.isEmpty()) {
                log.debug("No data-id found in property card");
                return null;
            }

            // Extract the link to the full listing
            Element linkElement = propertyCard.select("a").first();
            if (linkElement == null) {
                log.debug("No link found in property card");
                return null;
            }

            String href = linkElement.attr("href");
            if (href.isEmpty()) {
                return null;
            }

            // Build full URL
            String fullUrl = href.startsWith("http") ? href : BASE_URL + href;

            // Create apartment object
            Apartment apartment = new Apartment(Apartment.ApartmentSource.BYTY_CZ, dataId, fullUrl);

            // Extract basic information from property card
            extractBasicInfoFromCard(propertyCard, apartment);

            // Fetch detailed information from the individual listing page
            try {
                fetchDetailedInfo(apartment);
                log.debug("Successfully fetched detailed info for apartment: {}", dataId);
            } catch (Exception e) {
                log.warn("Could not fetch detailed info for apartment {}: {}", dataId, e.getMessage());
                // Continue with basic info only
            }

            // Set timestamps
            apartment.setFirstSeen(LocalDateTime.now());
            apartment.setLastSeen(LocalDateTime.now());

            // Final validation before returning
            if (apartment.getTitle() == null || apartment.getTitle().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no title found", dataId);
                return null;
            }

            if (apartment.getPricePerMonth() == null) {
                log.warn("Skipping apartment {} - no price found", dataId);
                return null;
            }

            return apartment;

        } catch (Exception e) {
            log.warn("Error parsing property card: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract basic information from property card
     */
    private void extractBasicInfoFromCard(Element propertyCard, Apartment apartment) {
        // Extract title - check both h2/.title elements and link title attribute
        Element titleElement = propertyCard.select("h2, .title").first();
        if (titleElement != null) {
            apartment.setTitle(titleElement.text().trim());
        } else {
            // Fallback to link title attribute
            Element linkElement = propertyCard.select("a[title]").first();
            if (linkElement != null) {
                apartment.setTitle(linkElement.attr("title").trim());
            }
        }

        // Extract price - use .price selector
        Element priceElement = propertyCard.select(".price").first();
        if (priceElement != null) {
            String priceText = priceElement.text().trim();
            BigDecimal price = extractPrice(priceText);
            apartment.setPricePerMonth(price);
        }

        // Extract area and other basic info from text
        String cardText = propertyCard.text();

        // Extract area
        Matcher areaMatcher = AREA_PATTERN.matcher(cardText);
        if (areaMatcher.find()) {
            try {
                apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
            } catch (NumberFormatException e) {
                log.debug("Could not parse area: {}", areaMatcher.group(1));
            }
        }

        // Extract flat type
        User.FlatType flatType = parseFlatType(cardText);
        if (flatType != null) {
            apartment.setFlatType(flatType);
        }

        // Extract address from link text - parse the location part
        Element linkElement = propertyCard.select("a").first();
        if (linkElement != null) {
            String linkText = linkElement.text().trim();
            // Extract the address part (usually after the price and area info)
            String[] parts = linkText.split("\\s+");
            StringBuilder addressBuilder = new StringBuilder();
            boolean foundPraha = false;

            for (String part : parts) {
                if (part.toLowerCase().contains("praha") || foundPraha) {
                    foundPraha = true;
                    addressBuilder.append(part).append(" ");
                    // Stop if we hit another price or area marker
                    if (part.matches(".*\\d+.*Kč.*") && !part.toLowerCase().contains("praha")) {
                        break;
                    }
                }
            }

            String address = addressBuilder.toString().trim();
            if (!address.isEmpty()) {
                apartment.setAddress(address);

                // Extract districts from address
                Set<User.PragueDistrict> districts = extractDistrictsFromAddress(address);
                apartment.setDistricts(districts);
            }
        }

        // Store raw HTML for debugging
        apartment.setScrapedData(propertyCard.outerHtml());
    }

    /**
     * Fetch detailed information from individual listing page
     */
    private void fetchDetailedInfo(Apartment apartment) throws IOException {
        log.debug("Fetching detailed info from: {}", apartment.getSourceUrl());

        Document detailDoc = Jsoup.connect(apartment.getSourceUrl())
                .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.5")
                .header("Accept-Encoding", "gzip, deflate, br, zstd")
                .header("Connection", "keep-alive")
                .header("Upgrade-Insecure-Requests", "1")
                .timeout(30000)
                .get();

        // Extract detailed description
        extractDetailedDescription(detailDoc, apartment);

        // Extract property parameters
        extractPropertyParameters(detailDoc, apartment);

        // Extract contact information
        extractContactInfo(detailDoc, apartment);

        // Extract utilities and features
        extractUtilitiesAndFeatures(detailDoc, apartment);

        // Extract building details
        extractBuildingDetails(detailDoc, apartment);
    }

    /**
     * Extract detailed description from detail page
     */
    private void extractDetailedDescription(Document detailDoc, Apartment apartment) {
        Element descElement = detailDoc.selectFirst(".property-description, .description, [class*='desc']");
        if (descElement != null) {
            apartment.setDescription(descElement.text().trim());
        }
    }

    /**
     * Extract property parameters from detail page
     */
    private void extractPropertyParameters(Document detailDoc, Apartment apartment) {
        Elements paramElements = detailDoc.select("table tr, .param, [class*='parameter']");

        for (Element param : paramElements) {
            String text = param.text().toLowerCase();

            // Extract floor information
            if (text.contains("podlaží") || text.contains("patro")) {
                Pattern floorPattern = Pattern.compile("(\\d+)\\. podlaží|(\\d+)\\s*podlaží");
                Matcher floorMatcher = floorPattern.matcher(text);
                if (floorMatcher.find()) {
                    try {
                        String floorStr = floorMatcher.group(1) != null ? floorMatcher.group(1) : floorMatcher.group(2);
                        apartment.setFloorNumber(Integer.parseInt(floorStr));
                    } catch (NumberFormatException e) {
                        log.debug("Could not parse floor number from: {}", text);
                    }
                }
            }

            // Extract building condition
            if (text.contains("stav")) {
                if (text.contains("velmi dobrý")) {
                    apartment.setBuildingCondition("Velmi dobrý stav");
                } else if (text.contains("dobrý")) {
                    apartment.setBuildingCondition("Dobrý stav");
                } else if (text.contains("novostavba")) {
                    apartment.setBuildingCondition("Novostavba");
                }
            }

            // Extract ownership
            if (text.contains("vlastnictví")) {
                if (text.contains("osobní")) {
                    apartment.setBuildingType("Osobní vlastnictví");
                } else if (text.contains("družstevní")) {
                    apartment.setBuildingType("Družstevní vlastnictví");
                }
            }
        }
    }

    /**
     * Extract contact information from detail page
     */
    private void extractContactInfo(Document detailDoc, Apartment apartment) {
        // Extract agency name
        Element agencyElement = detailDoc.selectFirst("[class*='agency'], [class*='realitka']");
        if (agencyElement != null) {
            apartment.setAgencyName(agencyElement.text().trim());
        } else {
            apartment.setAgencyName("Byty.cz");
        }

        // Extract agent name
        Element agentElement = detailDoc.selectFirst("[class*='agent'], [class*='contact-person']");
        if (agentElement != null) {
            apartment.setAgentName(agentElement.text().trim());
        }

        // Extract phone number
        Elements phoneElements = detailDoc.select("a[href*='tel:'], [class*='phone']");
        if (!phoneElements.isEmpty()) {
            String phone = phoneElements.first().attr("href");
            if (phone.startsWith("tel:")) {
                apartment.setContactPhone(phone.substring(4));
            }
        }

        // Extract email
        Elements emailElements = detailDoc.select("a[href*='mailto:'], [class*='email']");
        if (!emailElements.isEmpty()) {
            String email = emailElements.first().attr("href");
            if (email.startsWith("mailto:")) {
                apartment.setContactEmail(email.substring(7));
            }
        }
    }

    /**
     * Extract utilities and features from detail page
     */
    private void extractUtilitiesAndFeatures(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text().toLowerCase();

        // Extract amenities
        apartment.setElevator(pageText.contains("výtah") || pageText.contains("elevator"));
        apartment.setParking(
                pageText.contains("parkování") || pageText.contains("garáž") || pageText.contains("parking"));
        apartment.setCellar(pageText.contains("sklep") || pageText.contains("cellar"));
        apartment.setBalcony(pageText.contains("lodžie") || pageText.contains("balkon"));
        apartment.setFurnished(
                pageText.contains("vybavený") || pageText.contains("zařízený") || pageText.contains("furnished"));
        apartment.setGarden(pageText.contains("zahrada") || pageText.contains("garden"));
        apartment.setTerrace(pageText.contains("terasa") || pageText.contains("terrace"));

        // Extract utility fees - improved pattern to handle Czech number formatting
        // (spaces as thousands separators)
        Pattern utilityPattern = Pattern.compile("(poplatky|služby).*?([0-9\\s,]+)\\s*kč", Pattern.CASE_INSENSITIVE);
        Matcher utilityMatcher = utilityPattern.matcher(pageText);
        if (utilityMatcher.find()) {
            try {
                String utilityStr = utilityMatcher.group(2).replaceAll("[\\s,]", ""); // Remove spaces and commas
                BigDecimal utilityFees = new BigDecimal(utilityStr);
                // Only set utility fees if they are 1000 CZK or more (reasonable minimum)
                if (utilityFees.compareTo(new BigDecimal(1000)) >= 0) {
                    apartment.setUtilityFees(utilityFees);
                } else {
                    log.debug("Utility fees {} CZK too low, likely parsing error - treating as unknown", utilityFees);
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse utility fees from: {}", utilityMatcher.group(2));
            }
        }

        // Extract security deposit - improved pattern to handle Czech number formatting
        Pattern depositPattern = Pattern.compile("(kauce|záloha).*?([0-9\\s,]+)\\s*kč", Pattern.CASE_INSENSITIVE);
        Matcher depositMatcher = depositPattern.matcher(pageText);
        if (depositMatcher.find()) {
            try {
                String depositStr = depositMatcher.group(2).replaceAll("[\\s,]", ""); // Remove spaces and commas
                BigDecimal securityDeposit = new BigDecimal(depositStr);
                // Only set security deposit if it is 1000 CZK or more (reasonable minimum)
                if (securityDeposit.compareTo(new BigDecimal(1000)) >= 0) {
                    apartment.setSecurityDeposit(securityDeposit);
                } else {
                    log.debug("Security deposit {} CZK too low, likely parsing error - treating as unknown",
                            securityDeposit);
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse security deposit from: {}", depositMatcher.group(2));
            }
        }
    }

    /**
     * Extract building details from detail page
     */
    private void extractBuildingDetails(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text();

        // Extract building type
        if (pageText.toLowerCase().contains("cihlová")) {
            apartment.setBuildingType("Cihlová stavba");
        } else if (pageText.toLowerCase().contains("panel")) {
            apartment.setBuildingType("Panelová stavba");
        }

        // Extract year built
        Pattern yearPattern = Pattern.compile("rok\\s*výstavby\\s*(\\d{4})|stavba\\s*(\\d{4})",
                Pattern.CASE_INSENSITIVE);
        Matcher yearMatcher = yearPattern.matcher(pageText);
        if (yearMatcher.find()) {
            try {
                String yearStr = yearMatcher.group(1) != null ? yearMatcher.group(1) : yearMatcher.group(2);
                apartment.setYearBuilt(Integer.parseInt(yearStr));
            } catch (NumberFormatException e) {
                log.debug("Could not parse year built");
            }
        }

        // Extract energy class
        extractEnergyClass(detailDoc, apartment);

        // Extract neighborhood information
        Element neighborhoodElement = detailDoc.selectFirst("[class*='neighborhood'], [class*='location']");
        if (neighborhoodElement != null) {
            String neighborhoodText = neighborhoodElement.text().trim();
            if (neighborhoodText.length() > 10) {
                apartment.setNeighborhood(neighborhoodText.substring(0, Math.min(neighborhoodText.length(), 200)));
            }
        }

        // Enhanced area parsing
        enhancedAreaParsing(detailDoc, apartment);
    }

    /**
     * Extract energy class from detail page
     */
    private void extractEnergyClass(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text();

        // Look for energy class patterns
        Pattern energyPattern = Pattern.compile("energetick[áé]\\s+t[řr][íi]da\\s*[:-]?\\s*([A-G])|" +
                "energy\\s+class\\s*[:-]?\\s*([A-G])|" +
                "energetick[áé]\\s+n[áa]ro[čc]nost\\s*[:-]?\\s*([A-G])|" +
                "t[řr][íi]da\\s+energetick[éé]\\s+n[áa]ro[čc]nosti\\s*[:-]?\\s*([A-G])",
                Pattern.CASE_INSENSITIVE);

        Matcher energyMatcher = energyPattern.matcher(pageText);
        if (energyMatcher.find()) {
            // Find the first non-null group
            for (int i = 1; i <= energyMatcher.groupCount(); i++) {
                String energyClass = energyMatcher.group(i);
                if (energyClass != null && !energyClass.trim().isEmpty()) {
                    apartment.setEnergyClass(energyClass.toUpperCase().trim());
                    log.debug("Extracted energy class: {}", energyClass);
                    break;
                }
            }
        }

        // Alternative patterns for specific Czech terms
        Pattern altEnergyPattern = Pattern.compile("(mimořádně\\s+nehospodárn[áé]|" +
                "velmi\\s+nehospodárn[áé]|" +
                "nehospodárn[áé]|" +
                "méně\\s+hospodárn[áé]|" +
                "hospodárn[áé]|" +
                "velmi\\s+hospodárn[áé]|" +
                "mimořádně\\s+hospodárn[áé])", Pattern.CASE_INSENSITIVE);

        Matcher altEnergyMatcher = altEnergyPattern.matcher(pageText);
        if (altEnergyMatcher.find() && apartment.getEnergyClass() == null) {
            String energyDesc = altEnergyMatcher.group(1);
            // Map Czech descriptions to energy classes
            String energyClass = mapCzechEnergyDescription(energyDesc);
            if (energyClass != null) {
                apartment.setEnergyClass(energyClass);
                log.debug("Extracted energy class from description: {} -> {}", energyDesc, energyClass);
            }
        }
    }

    /**
     * Enhanced area parsing to capture different types of areas
     */
    private void enhancedAreaParsing(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text();

        // Look for specific area types
        Pattern usableAreaPattern = Pattern.compile("užitn[áé]\\s+plocha\\s*[:-]?\\s*(\\d+)\\s*m",
                Pattern.CASE_INSENSITIVE);
        Pattern totalAreaPattern = Pattern.compile("celkov[áé]\\s+plocha\\s*[:-]?\\s*(\\d+)\\s*m",
                Pattern.CASE_INSENSITIVE);

        // Extract usable area (preferred for apartment size)
        Matcher usableAreaMatcher = usableAreaPattern.matcher(pageText);
        if (usableAreaMatcher.find()) {
            try {
                int usableArea = Integer.parseInt(usableAreaMatcher.group(1));
                apartment.setAreaSqm(usableArea);
                log.debug("Extracted usable area: {} m²", usableArea);
            } catch (NumberFormatException e) {
                log.debug("Could not parse usable area");
            }
        }

        // If no usable area found, try total area
        if (apartment.getAreaSqm() == null) {
            Matcher totalAreaMatcher = totalAreaPattern.matcher(pageText);
            if (totalAreaMatcher.find()) {
                try {
                    int totalArea = Integer.parseInt(totalAreaMatcher.group(1));
                    apartment.setAreaSqm(totalArea);
                    log.debug("Extracted total area: {} m²", totalArea);
                } catch (NumberFormatException e) {
                    log.debug("Could not parse total area");
                }
            }
        }

        // Extract additional area information for amenities
        Pattern gardenAreaPattern = Pattern.compile("zahrada\\s+o\\s+ploše\\s*(\\d+)\\s*m", Pattern.CASE_INSENSITIVE);
        Matcher gardenAreaMatcher = gardenAreaPattern.matcher(pageText);
        if (gardenAreaMatcher.find()) {
            apartment.setGarden(true);
            log.debug("Extracted garden area: {} m²", gardenAreaMatcher.group(1));
        }

        Pattern balconyAreaPattern = Pattern.compile("(balkon|lodžie)\\s+o\\s+ploše\\s*(\\d+)\\s*m",
                Pattern.CASE_INSENSITIVE);
        Matcher balconyAreaMatcher = balconyAreaPattern.matcher(pageText);
        if (balconyAreaMatcher.find()) {
            apartment.setBalcony(true);
            log.debug("Extracted balcony/loggia area: {} m²", balconyAreaMatcher.group(2));
        }

        Pattern terraceAreaPattern = Pattern.compile("terasa\\s+o\\s+ploše\\s*(\\d+)\\s*m", Pattern.CASE_INSENSITIVE);
        Matcher terraceAreaMatcher = terraceAreaPattern.matcher(pageText);
        if (terraceAreaMatcher.find()) {
            apartment.setTerrace(true);
            log.debug("Extracted terrace area: {} m²", terraceAreaMatcher.group(1));
        }
    }

    /**
     * Map Czech energy efficiency descriptions to energy classes
     */
    private String mapCzechEnergyDescription(String description) {
        String lower = description.toLowerCase();
        if (lower.contains("mimořádně hospodárn"))
            return "A";
        if (lower.contains("velmi hospodárn"))
            return "B";
        if (lower.contains("hospodárn") && !lower.contains("nehospodárn"))
            return "C";
        if (lower.contains("méně hospodárn"))
            return "D";
        if (lower.contains("nehospodárn") && !lower.contains("velmi") && !lower.contains("mimořádně"))
            return "E";
        if (lower.contains("velmi nehospodárn"))
            return "F";
        if (lower.contains("mimořádně nehospodárn"))
            return "G";
        return null;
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
                "([0-9\\s,]+)\\s*/\\s*měsíc", // "25000 / měsíc"
                "([0-9\\s,]+)" // Just numbers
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

        // Check for direct district names in address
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

        // Check for subdistrict mappings if no direct district found
        if (districts.isEmpty()) {
            for (Map.Entry<String, Set<User.PragueDistrict>> entry : SubdistrictMapping.getSubdistrictMapping()
                    .entrySet()) {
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
    private User.FlatType parseFlatType(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        String normalized = text.toLowerCase().trim();

        // Pattern matching for common variations
        if (normalized.matches(".*1\\+0.*|.*garsonka.*|.*garsoniéra.*")) {
            return User.FlatType.ONE_ROOM;
        }
        if (normalized.matches(".*1\\+kk.*")) {
            return User.FlatType.ONE_PLUS_KK;
        }
        if (normalized.matches(".*1\\+1.*")) {
            return User.FlatType.ONE_PLUS_ONE;
        }
        if (normalized.matches(".*2\\+kk.*")) {
            return User.FlatType.TWO_PLUS_KK;
        }
        if (normalized.matches(".*2\\+1.*")) {
            return User.FlatType.TWO_PLUS_ONE;
        }
        if (normalized.matches(".*3\\+kk.*")) {
            return User.FlatType.THREE_PLUS_KK;
        }
        if (normalized.matches(".*3\\+1.*")) {
            return User.FlatType.THREE_PLUS_ONE;
        }
        if (normalized.matches(".*4\\+kk.*")) {
            return User.FlatType.FOUR_PLUS_KK;
        }
        if (normalized.matches(".*4\\+1.*")) {
            return User.FlatType.FOUR_PLUS_ONE;
        }
        if (normalized.matches(".*5\\+kk.*")) {
            return User.FlatType.FIVE_PLUS_KK;
        }
        if (normalized.matches(".*5\\+1.*")) {
            return User.FlatType.FIVE_PLUS_ONE;
        }
        if (normalized.matches(".*[6-9]\\+.*")) {
            return User.FlatType.SIX_PLUS;
        }

        return null;
    }
}