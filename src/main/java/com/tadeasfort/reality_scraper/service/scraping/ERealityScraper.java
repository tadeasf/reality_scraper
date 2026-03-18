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

            // Extract basic information from property element
            extractBasicInfoFromElement(propertyElement, apartment);

            // Fetch detailed information from the individual listing page
            try {
                fetchDetailedInfo(apartment);
                log.debug("Successfully fetched detailed info for apartment: {}", listingId);
            } catch (Exception e) {
                log.warn("Could not fetch detailed info for apartment {}: {}", listingId, e.getMessage());
                // Continue with basic info only
            }

            // Set timestamps
            apartment.setFirstSeen(LocalDateTime.now());
            apartment.setLastSeen(LocalDateTime.now());

            // Final validation
            if (apartment.getTitle() == null || apartment.getTitle().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no title found", listingId);
                return null;
            }

            if (apartment.getPricePerMonth() == null) {
                log.warn("Skipping apartment {} - no price found", listingId);
                return null;
            }

            return apartment;

        } catch (Exception e) {
            log.warn("Error parsing property element: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract basic information from property element
     */
    private void extractBasicInfoFromElement(Element propertyElement, Apartment apartment) {
        // Extract title from strong.ereality-property-heading
        Element titleElement = propertyElement.select("strong.ereality-property-heading").first();
        if (titleElement != null) {
            apartment.setTitle(titleElement.text().trim());
        }

        // Extract price from parent element (li.ereality-property-tile)
        Element parentElement = propertyElement.parent();
        if (parentElement != null) {
            Element priceElement = parentElement.select(".ereality-property-price").first();
            if (priceElement != null) {
                String priceText = priceElement.text().trim();
                BigDecimal price = extractPrice(priceText);
                apartment.setPricePerMonth(price);
            }
        }

        // Extract area from title text or parent element
        String elementText = propertyElement.text();
        if (parentElement != null) {
            elementText += " " + parentElement.text();
        }

        Matcher areaMatcher = AREA_PATTERN.matcher(elementText);
        if (areaMatcher.find()) {
            try {
                apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
            } catch (NumberFormatException e) {
                log.debug("Could not parse area: {}", areaMatcher.group(1));
            }
        }

        // Extract flat type from title text
        Matcher flatTypeMatcher = FLAT_TYPE_PATTERN.matcher(elementText);
        if (flatTypeMatcher.find()) {
            User.FlatType flatType = parseFlatType(flatTypeMatcher.group(1));
            apartment.setFlatType(flatType);
        }

        // Extract locality/address from p.ereality-property-locality
        Element localityElement = propertyElement.select("p.ereality-property-locality").first();
        if (localityElement != null) {
            String locality = localityElement.text().trim();
            apartment.setAddress(locality);

            // Extract districts from locality
            Set<User.PragueDistrict> districts = extractDistrictsFromLocality(locality);
            apartment.setDistricts(districts);
        }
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
        // Extract agency name from contact section
        Element agencyElement = detailDoc.selectFirst("[class*='agency'], [class*='realitka']");
        if (agencyElement != null) {
            apartment.setAgencyName(agencyElement.text().trim());
        } else {
            apartment.setAgencyName("eReality.cz");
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

        // Extract utility fees
        Pattern utilityPattern = Pattern.compile("(poplatky|služby).*?(\\d+)\\s*kč", Pattern.CASE_INSENSITIVE);
        Matcher utilityMatcher = utilityPattern.matcher(pageText);
        if (utilityMatcher.find()) {
            try {
                BigDecimal utilityFees = new BigDecimal(utilityMatcher.group(2));
                // Only set utility fees if they are 1000 CZK or more (reasonable minimum)
                if (utilityFees.compareTo(new BigDecimal(1000)) >= 0) {
                    apartment.setUtilityFees(utilityFees);
                } else {
                    log.debug("Utility fees {} CZK too low, likely parsing error - treating as unknown", utilityFees);
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse utility fees");
            }
        }

        // Extract security deposit
        Pattern depositPattern = Pattern.compile("(kauce|záloha).*?(\\d+)\\s*kč", Pattern.CASE_INSENSITIVE);
        Matcher depositMatcher = depositPattern.matcher(pageText);
        if (depositMatcher.find()) {
            try {
                BigDecimal securityDeposit = new BigDecimal(depositMatcher.group(2));
                // Only set security deposit if it is 1000 CZK or more (reasonable minimum)
                if (securityDeposit.compareTo(new BigDecimal(1000)) >= 0) {
                    apartment.setSecurityDeposit(securityDeposit);
                } else {
                    log.debug("Security deposit {} CZK too low, likely parsing error - treating as unknown",
                            securityDeposit);
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse security deposit");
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

        // Remove common price suffixes
        String cleanText = priceText.replaceAll("(?i)/měsíc", "").trim();

        // Try the main pattern first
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
                    log.debug("Successfully extracted price using PRICE_PATTERN: {}", price);
                    return price;
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse price from PRICE_PATTERN match: {}", priceMatcher.group(1));
            }
        }

        // Try alternative patterns for different price formats
        String[] alternativePatterns = {
                "([0-9\\s,]+)\\s*CZK",
                "([0-9\\s,]+)\\s*czk",
                "([0-9\\s,]+)\\s*/\\s*měsíc",
                "([0-9\\s,]+)" // Just numbers
        };

        for (String patternStr : alternativePatterns) {
            Pattern pattern = Pattern.compile(patternStr);
            Matcher matcher = pattern.matcher(cleanText);
            if (matcher.find()) {
                String priceStr = matcher.group(1)
                        .replaceAll("\\s+", "")
                        .replaceAll(",", "");
                try {
                    BigDecimal price = new BigDecimal(priceStr);
                    // Sanity check - price should be reasonable for Prague rentals
                    if (price.compareTo(new BigDecimal(5000)) >= 0 &&
                            price.compareTo(new BigDecimal(200000)) <= 0) {
                        log.debug("Successfully extracted price using pattern '{}': {}", patternStr, price);
                        return price;
                    } else {
                        log.debug("Price {} from pattern '{}' failed sanity check", price, patternStr);
                    }
                } catch (NumberFormatException e) {
                    log.debug("Could not parse price from pattern '{}': {}", patternStr, matcher.group(1));
                }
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
            switch (number) {
                case 1: return User.PragueDistrict.PRAGUE_1;
                case 2: return User.PragueDistrict.PRAGUE_2;
                case 3: return User.PragueDistrict.PRAGUE_3;
                case 4: return User.PragueDistrict.PRAGUE_4;
                case 5: return User.PragueDistrict.PRAGUE_5;
                case 6: return User.PragueDistrict.PRAGUE_6;
                case 7: return User.PragueDistrict.PRAGUE_7;
                case 8: return User.PragueDistrict.PRAGUE_8;
                case 9: return User.PragueDistrict.PRAGUE_9;
                case 10: return User.PragueDistrict.PRAGUE_10;
                case 11: return User.PragueDistrict.PRAGUE_11;
                case 12: return User.PragueDistrict.PRAGUE_12;
                case 13: return User.PragueDistrict.PRAGUE_13;
                case 14: return User.PragueDistrict.PRAGUE_14;
                case 15: return User.PragueDistrict.PRAGUE_15;
                case 16: return User.PragueDistrict.PRAGUE_16;
                case 17: return User.PragueDistrict.PRAGUE_17;
                case 18: return User.PragueDistrict.PRAGUE_18;
                case 19: return User.PragueDistrict.PRAGUE_19;
                case 20: return User.PragueDistrict.PRAGUE_20;
                case 21: return User.PragueDistrict.PRAGUE_21;
                case 22: return User.PragueDistrict.PRAGUE_22;
                default: return null;
            }
        } catch (NumberFormatException e) {
            log.warn("Could not parse district number: {}", districtNumber);
            return null;
        }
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