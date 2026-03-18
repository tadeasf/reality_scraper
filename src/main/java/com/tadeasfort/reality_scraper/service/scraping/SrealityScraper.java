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

            // Extract basic information from listing element
            extractBasicInfoFromListing(listingElement, apartment);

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
            log.warn("Error parsing listing element: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract basic information from listing element
     */
    private void extractBasicInfoFromListing(Element listingElement, Apartment apartment) {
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
                log.debug("Could not parse price: {}", priceMatcher.group(1));
            }
        }

        // Extract area
        Matcher areaMatcher = AREA_PATTERN.matcher(textContent);
        if (areaMatcher.find()) {
            try {
                apartment.setAreaSqm(Integer.parseInt(areaMatcher.group(1)));
            } catch (NumberFormatException e) {
                log.debug("Could not parse area: {}", areaMatcher.group(1));
            }
        }

        // Extract flat type
        Matcher flatTypeMatcher = FLAT_TYPE_PATTERN.matcher(textContent);
        if (flatTypeMatcher.find()) {
            User.FlatType flatType = parseFlatType(flatTypeMatcher.group(1));
            apartment.setFlatType(flatType);
        }

        // Extract address
        String address = extractAddress(textContent);
        if (address != null) {
            apartment.setAddress(address);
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

        // Extract property details and parameters
        extractPropertyDetails(detailDoc, apartment);

        // Extract contact information
        extractContactInfo(detailDoc, apartment);

        // Extract phone number directly
        String phoneNumber = extractPhoneNumber(detailDoc);
        if (phoneNumber != null && (apartment.getContactPhone() == null || apartment.getContactPhone().isEmpty())) {
            apartment.setContactPhone(phoneNumber);
            log.debug("Extracted phone number: {}", phoneNumber);
        }

        // Extract building and utility information
        extractBuildingAndUtilities(detailDoc, apartment);

        // Extract neighborhood amenities
        extractNeighborhoodInfo(detailDoc, apartment);

        // Extract district information more precisely
        extractPreciseDistricts(detailDoc, apartment);
    }

    /**
     * Extract detailed description from detail page
     */
    private void extractDetailedDescription(Document detailDoc, Apartment apartment) {
        // Look for description in various locations
        Element descElement = detailDoc
                .selectFirst("div[class*='description'], .property-description, .text-description");
        if (descElement != null) {
            apartment.setDescription(descElement.text().trim());
        } else {
            // Try to find description in text blocks
            Elements textBlocks = detailDoc.select("p, div").stream()
                    .filter(el -> el.text().length() > 100)
                    .collect(Elements::new, Elements::add, Elements::addAll);
            if (!textBlocks.isEmpty()) {
                apartment.setDescription(textBlocks.first().text().trim());
            }
        }
    }

    /**
     * Extract property details and parameters
     */
    private void extractPropertyDetails(Document detailDoc, Apartment apartment) {
        // Extract from property parameters table/list
        Elements paramElements = detailDoc.select("table tr, .property-param, [class*='param'], [class*='detail']");

        for (Element param : paramElements) {
            String text = param.text().toLowerCase();

            // Extract building condition
            if (text.contains("stavba") || text.contains("stav")) {
                if (text.contains("cihlová") || text.contains("brick")) {
                    apartment.setBuildingCondition("Cihlová, " + extractConditionFromText(text));
                } else if (text.contains("velmi dobrý") || text.contains("very good")) {
                    apartment.setBuildingCondition("Velmi dobrý stav");
                } else if (text.contains("dobrý") || text.contains("good")) {
                    apartment.setBuildingCondition("Dobrý stav");
                }
            }

            // Extract floor information
            if (text.contains("podlaží") || text.contains("patro") || text.contains("floor")) {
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

            // Extract ownership type
            if (text.contains("vlastnictví") || text.contains("ownership")) {
                if (text.contains("osobní")) {
                    apartment.setBuildingType("Osobní vlastnictví");
                } else if (text.contains("družstevní")) {
                    apartment.setBuildingType("Družstevní vlastnictví");
                }
            }
        }

        // Extract equipment/accessories information
        String pageText = detailDoc.text().toLowerCase();
        apartment.setElevator(pageText.contains("výtah") || pageText.contains("elevator"));
        apartment.setFurnished(pageText.contains("vybavený") || pageText.contains("furnished") ||
                pageText.contains("částečně zařízeno"));
        apartment.setBalcony(pageText.contains("lodžie") || pageText.contains("balkon"));
        apartment.setParking(pageText.contains("parkování") || pageText.contains("garáž"));
        apartment.setCellar(pageText.contains("sklep") || pageText.contains("cellar"));
        apartment.setGarden(pageText.contains("zahrada") || pageText.contains("garden"));
        apartment.setTerrace(pageText.contains("terasa") || pageText.contains("terrace"));
    }

    /**
     * Extract contact information from detail page
     */
    private void extractContactInfo(Document detailDoc, Apartment apartment) {
        // Extract agent name
        Element contactNameElement = detailDoc
                .selectFirst(".contact-name, [class*='contact-name'], [class*='agent-name']");
        if (contactNameElement != null) {
            apartment.setAgentName(contactNameElement.text().trim());
        }

        // Extract contact phone
        Element phoneElement = detailDoc.selectFirst("a[href^=tel:], .phone, .contact-phone, [data-phone]");
        if (phoneElement != null) {
            String phone = phoneElement.attr("href").startsWith("tel:") ? phoneElement.attr("href").replace("tel:", "")
                    : phoneElement.text();
            apartment.setContactPhone(phone.trim());
        } else {
            // Try to find using regex pattern for Czech phone numbers
            Pattern phonePattern = Pattern.compile("(\\+420\\s?)?\\d{3}\\s?\\d{3}\\s?\\d{3}");
            String pageText = detailDoc.text();
            Matcher matcher = phonePattern.matcher(pageText);
            if (matcher.find()) {
                apartment.setContactPhone(matcher.group(0));
            }
        }

        // Extract contact email
        Element emailElement = detailDoc.selectFirst("a[href^=mailto:], .email, .contact-email");
        if (emailElement != null) {
            String email = emailElement.attr("href").startsWith("mailto:")
                    ? emailElement.attr("href").replace("mailto:", "")
                    : emailElement.text();
            apartment.setContactEmail(email.trim());
        }
    }

    /**
     * Extract building and utility information
     */
    private void extractBuildingAndUtilities(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text();

        // Extract year information
        Pattern yearPattern = Pattern.compile("rok\\s*výstavby\\s*(\\d{4})|rekonstrukce\\s*(\\d{4})",
                Pattern.CASE_INSENSITIVE);
        Matcher yearMatcher = yearPattern.matcher(pageText);
        if (yearMatcher.find()) {
            try {
                String yearStr = yearMatcher.group(1) != null ? yearMatcher.group(1) : yearMatcher.group(2);
                apartment.setYearBuilt(Integer.parseInt(yearStr));
            } catch (NumberFormatException e) {
                log.debug("Could not parse year");
            }
        }

        // Extract utility fees if mentioned
        Pattern utilityPattern = Pattern.compile("(poplatky|služby|energie).*?(\\d+[,\\s]*\\d*)\\s*kč",
                Pattern.CASE_INSENSITIVE);
        Matcher utilityMatcher = utilityPattern.matcher(pageText);
        if (utilityMatcher.find()) {
            try {
                String utilityStr = utilityMatcher.group(2).replaceAll("[,\\s]", "");
                BigDecimal utilityFees = new BigDecimal(utilityStr);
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
        Pattern depositPattern = Pattern.compile("(kauce|záloha).*?(\\d+[,\\s]*\\d*)\\s*kč", Pattern.CASE_INSENSITIVE);
        Matcher depositMatcher = depositPattern.matcher(pageText);
        if (depositMatcher.find()) {
            try {
                String depositStr = depositMatcher.group(2).replaceAll("[,\\s]", "");
                BigDecimal securityDeposit = new BigDecimal(depositStr);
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
     * Extract neighborhood information and amenities
     */
    private void extractNeighborhoodInfo(Document detailDoc, Apartment apartment) {
        // Look for neighborhood/civic amenities section
        Element amenitiesSection = detailDoc.selectFirst("[class*='amenities'], [class*='civic'], [class*='okolí']");
        if (amenitiesSection != null) {
            String amenitiesText = amenitiesSection.text();
            if (amenitiesText.length() > 20) {
                // Store first 200 characters of neighborhood info
                apartment.setNeighborhood(amenitiesText.substring(0, Math.min(amenitiesText.length(), 200)));
            }
        }

        // Extract transportation information
        String pageText = detailDoc.text().toLowerCase();
        if (pageText.contains("mhd") && pageText.contains("minuta")) {
            // Try to extract public transport distance
            Pattern transportPattern = Pattern.compile("mhd.*?(\\d+)\\s*min", Pattern.CASE_INSENSITIVE);
            Matcher transportMatcher = transportPattern.matcher(pageText);
            if (transportMatcher.find()) {
                String transportInfo = "MHD " + transportMatcher.group(1) + " min";
                String currentNeighborhood = apartment.getNeighborhood();
                if (currentNeighborhood != null) {
                    apartment.setNeighborhood(currentNeighborhood + ". " + transportInfo);
                } else {
                    apartment.setNeighborhood(transportInfo);
                }
            }
        }
    }

    /**
     * Extract precise district information from detail page
     */
    private void extractPreciseDistricts(Document detailDoc, Apartment apartment) {
        // Try to get more precise location from detail page
        String detailText = detailDoc.text();

        // Look for precise address in detail page
        Pattern addressPattern = Pattern.compile("([^,]*Praha[^,]*)", Pattern.CASE_INSENSITIVE);
        Matcher addressMatcher = addressPattern.matcher(detailText);
        if (addressMatcher.find()) {
            String preciseAddress = addressMatcher.group(1).trim();
            if (preciseAddress.length() > 10) {
                apartment.setAddress(preciseAddress);
            }
        }

        // Extract district information
        User.PragueDistrict district = extractDistrictFromDetailPage(apartment.getSourceUrl());
        if (district != null) {
            apartment.addDistrict(district);
        }
    }

    /**
     * Helper method to extract condition information from text
     */
    private String extractConditionFromText(String text) {
        if (text.contains("velmi dobrý"))
            return "velmi dobrý stav";
        if (text.contains("dobrý"))
            return "dobrý stav";
        if (text.contains("novostavba"))
            return "novostavba";
        if (text.contains("rekonstrukce"))
            return "po rekonstrukci";
        return "dobrý stav";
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
        if (flatTypeStr == null)
            return null;

        String normalized = flatTypeStr.toLowerCase().trim();

        switch (normalized) {
            case "1+0": return User.FlatType.ONE_ROOM;
            case "1+kk": return User.FlatType.ONE_PLUS_KK;
            case "1+1": return User.FlatType.ONE_PLUS_ONE;
            case "2+kk": return User.FlatType.TWO_PLUS_KK;
            case "2+1": return User.FlatType.TWO_PLUS_ONE;
            case "3+kk": return User.FlatType.THREE_PLUS_KK;
            case "3+1": return User.FlatType.THREE_PLUS_ONE;
            case "4+kk": return User.FlatType.FOUR_PLUS_KK;
            case "4+1": return User.FlatType.FOUR_PLUS_ONE;
            case "5+kk": return User.FlatType.FIVE_PLUS_KK;
            case "5+1": return User.FlatType.FIVE_PLUS_ONE;
            case "6+":
            case "6-a-vice": return User.FlatType.SIX_PLUS;
            default: return null;
        }
    }

    /**
     * Extract address from text content
     */
    private String extractAddress(String textContent) {
        // Look for address pattern: typically contains "Praha" followed by district
        // number or name
        Pattern addressPattern = Pattern.compile("(Praha\\s+[-\\w]+(?:\\s+[-\\w]+)?(?:\\s*-\\s*[-\\w]+)?)",
                Pattern.CASE_INSENSITIVE);
        Matcher addressMatcher = addressPattern.matcher(textContent);
        if (addressMatcher.find()) {
            return addressMatcher.group(1).trim();
        }

        // Fallback to simpler extraction if pattern doesn't match
        String[] parts = textContent.split("•");
        if (parts.length > 0) {
            for (String part : parts) {
                String trimmed = part.trim();
                if (trimmed.contains("Praha")) {
                    return trimmed;
                }
            }
        }

        // Final fallback - just return the first part of the address text
        if (textContent.length() > 100) {
            return textContent.substring(0, 100).trim() + "...";
        }

        return textContent.trim();
    }

    /**
     * Extract phone number from detail page
     */
    private String extractPhoneNumber(Document doc) {
        try {
            // Look for phone number in href="tel:" links
            Elements phoneLinks = doc.select("a[href^=tel:]");
            if (!phoneLinks.isEmpty()) {
                String phoneHref = phoneLinks.first().attr("href");
                return phoneHref.replace("tel:", "").trim();
            }

            // Look for phone number in text content
            Elements phoneElements = doc.select(".phone, .contact-phone, [data-phone]");
            if (!phoneElements.isEmpty()) {
                return phoneElements.first().text().trim();
            }

            // Try to find using regex pattern for Czech phone numbers
            Pattern phonePattern = Pattern.compile("(\\+420\\s?)?\\d{3}\\s?\\d{3}\\s?\\d{3}");
            String pageText = doc.text();
            Matcher matcher = phonePattern.matcher(pageText);
            if (matcher.find()) {
                return matcher.group(0);
            }
        } catch (Exception e) {
            log.warn("Failed to extract phone number: {}", e.getMessage());
        }

        return null;
    }

    private String mapDistrict(User.PragueDistrict district) {
        switch (district) {
            case PRAGUE_1: return "praha-1";
            case PRAGUE_2: return "praha-2";
            case PRAGUE_3: return "praha-3";
            case PRAGUE_4: return "praha-4";
            case PRAGUE_5: return "praha-5";
            case PRAGUE_6: return "praha-6";
            case PRAGUE_7: return "praha-7";
            case PRAGUE_8: return "praha-8";
            case PRAGUE_9: return "praha-9";
            case PRAGUE_10: return "praha-10";
            case PRAGUE_11: return "praha-11";
            case PRAGUE_12: return "praha-12";
            case PRAGUE_13: return "praha-13";
            case PRAGUE_14: return "praha-14";
            case PRAGUE_15: return "praha-15";
            case PRAGUE_16: return "praha-16";
            case PRAGUE_17: return "praha-17";
            case PRAGUE_18: return "praha-18";
            case PRAGUE_19: return "praha-19";
            case PRAGUE_20: return "praha-20";
            case PRAGUE_21: return "praha-21";
            case PRAGUE_22: return "praha-22";
            default: return null;
        }
    }
}