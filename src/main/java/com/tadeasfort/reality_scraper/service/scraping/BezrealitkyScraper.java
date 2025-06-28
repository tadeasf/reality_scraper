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
public class BezrealitkyScraper {

    private static final String BASE_URL = "https://www.bezrealitky.cz";
    private static final String SEARCH_PATH = "/vyhledat";

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s,]+)\\s*(?:Kč|€)");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m²");
    private static final Pattern LISTING_ID_PATTERN = Pattern.compile("/nemovitosti-byty-domy/([0-9]+)-");
    private static final Pattern SUBDISTRICT_PATTERN = Pattern.compile("Praha\\s*[\\-–]\\s*([^,]+)");

    // Prague district mapping for Bezrealitky OSM region IDs
    private static final Map<User.PragueDistrict, String> DISTRICT_OSM_MAPPING = Map.of(
            User.PragueDistrict.PRAGUE_1, "R15107966",
            User.PragueDistrict.PRAGUE_2, "R20000063928",
            User.PragueDistrict.PRAGUE_3, "R15107967",
            User.PragueDistrict.PRAGUE_4, "R15107968",
            User.PragueDistrict.PRAGUE_5, "R15107969",
            User.PragueDistrict.PRAGUE_6, "R15107970",
            User.PragueDistrict.PRAGUE_7, "R15107971",
            User.PragueDistrict.PRAGUE_8, "R15107972",
            User.PragueDistrict.PRAGUE_9, "R15107973",
            User.PragueDistrict.PRAGUE_10, "R15107974");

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
                // Add location=exact to ensure we search only in specified Prague districts
                params.add("location=exact");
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

            // Extract basic information from property card
            extractBasicInfoFromCard(propertyCard, apartment);

            // Fetch detailed information from the individual listing page
            try {
                fetchDetailedInfo(apartment);
                log.debug("Successfully fetched detailed info for apartment: {}", listingId);
            } catch (Exception e) {
                log.warn("Could not fetch detailed info for apartment {}: {}", listingId, e.getMessage());
                // Continue with basic info only
            }

            // Final validation before returning
            if (apartment.getTitle() == null || apartment.getTitle().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no title found", listingId);
                return null;
            }

            if (apartment.getAddress() == null || apartment.getAddress().trim().isEmpty()) {
                log.warn("Skipping apartment {} - no address found", listingId);
                return null;
            }

            if (apartment.getPricePerMonth() == null) {
                log.warn("Skipping apartment {} - no price found", listingId);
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
     * Extract basic information from property card element
     */
    private void extractBasicInfoFromCard(Element propertyCard, Apartment apartment) {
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

        apartment.setPricePerMonth(price);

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

        // Set timestamps
        apartment.setFirstSeen(LocalDateTime.now());
        apartment.setLastSeen(LocalDateTime.now());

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
        Element descriptionElement = detailDoc
                .select("div[class*='description'], .text-description, .property-description").first();
        if (descriptionElement != null) {
            apartment.setDescription(descriptionElement.text().trim());
        }

        // Extract detailed pricing information
        extractDetailedPricing(detailDoc, apartment);

        // Extract property parameters
        extractPropertyParameters(detailDoc, apartment);

        // Extract utilities and features
        extractUtilitiesAndFeatures(detailDoc, apartment);

        // Extract contact information
        extractContactInfo(detailDoc, apartment);

        // Extract building and location details
        extractBuildingDetails(detailDoc, apartment);
    }

    /**
     * Extract detailed pricing breakdown from detail page
     */
    private void extractDetailedPricing(Document detailDoc, Apartment apartment) {
        // Look for service fees (Poplatky za služby) in various HTML structures
        BigDecimal totalUtilityFees = BigDecimal.ZERO;

        // Method 1: Look for elements containing the text
        Element serviceFeeElement = detailDoc.getElementsContainingOwnText("Poplatky za služby").first();
        if (serviceFeeElement != null) {
            // Try to find the price in the same row
            Element row = serviceFeeElement.closest("div.row, tr, .price-row");
            if (row != null) {
                String rowText = row.text();
                BigDecimal serviceFee = extractSpecificPrice(rowText, "Poplatky za služby");
                if (serviceFee != null) {
                    totalUtilityFees = totalUtilityFees.add(serviceFee);
                    log.debug("Extracted service fee: {}", serviceFee);
                }
            }
        }

        // Method 2: Look for energy fees (Poplatky za energie)
        Element energyFeeElement = detailDoc.getElementsContainingOwnText("Poplatky za energie").first();
        if (energyFeeElement != null) {
            Element row = energyFeeElement.closest("div.row, tr, .price-row");
            if (row != null) {
                String rowText = row.text();
                BigDecimal energyFee = extractSpecificPrice(rowText, "Poplatky za energie");
                if (energyFee != null) {
                    totalUtilityFees = totalUtilityFees.add(energyFee);
                    log.debug("Extracted energy fee: {}", energyFee);
                }
            }
        }

        // Method 3: Look for utilities in CSS selector patterns (based on user's HTML
        // example)
        Elements utilityRows = detailDoc.select(
                "div.row:has(span:contains(Poplatky za služby)), div.row:has(span:contains(Poplatky za energie))");
        for (Element utilityRow : utilityRows) {
            String rowText = utilityRow.text();
            BigDecimal fee = extractPrice(rowText);
            if (fee != null) {
                totalUtilityFees = totalUtilityFees.add(fee);
                log.debug("Extracted utility fee from CSS selector: {}", fee);
            }
        }

        if (totalUtilityFees.compareTo(BigDecimal.ZERO) > 0) {
            // Only set utility fees if they are 1000 CZK or more (reasonable minimum)
            if (totalUtilityFees.compareTo(new BigDecimal(1000)) >= 0) {
                apartment.setUtilityFees(totalUtilityFees);
            } else {
                log.debug("Utility fees {} CZK too low, likely parsing error - treating as unknown", totalUtilityFees);
            }
        }

        // Look for security deposit (Vratná kauce)
        Element depositElement = detailDoc.getElementsContainingOwnText("Vratná kauce").first();
        if (depositElement != null) {
            Element row = depositElement.closest("div.row, tr, .price-row");
            if (row != null) {
                String rowText = row.text();
                BigDecimal deposit = extractPrice(rowText);
                if (deposit != null) {
                    // Only set security deposit if it is 1000 CZK or more (reasonable minimum)
                    if (deposit.compareTo(new BigDecimal(1000)) >= 0) {
                        apartment.setSecurityDeposit(deposit);
                        log.debug("Extracted security deposit: {}", deposit);
                    } else {
                        log.debug("Security deposit {} CZK too low, likely parsing error - treating as unknown",
                                deposit);
                    }
                }
            }
        }

        // Alternative method for security deposit using CSS selectors
        Elements depositRows = detailDoc.select("div.row:has(span:contains(Vratná kauce))");
        for (Element depositRow : depositRows) {
            String rowText = depositRow.text();
            BigDecimal deposit = extractPrice(rowText);
            if (deposit != null && apartment.getSecurityDeposit() == null) {
                // Only set security deposit if it is 1000 CZK or more (reasonable minimum)
                if (deposit.compareTo(new BigDecimal(1000)) >= 0) {
                    apartment.setSecurityDeposit(deposit);
                    log.debug("Extracted security deposit from CSS selector: {}", deposit);
                } else {
                    log.debug("Security deposit {} CZK too low, likely parsing error - treating as unknown", deposit);
                }
                break;
            }
        }

        // Log pricing information found
        log.debug("Extracted pricing for apartment {}: utilityFees={}, securityDeposit={}",
                apartment.getExternalId(), apartment.getUtilityFees(), apartment.getSecurityDeposit());
    }

    /**
     * Extract property parameters table data
     */
    private void extractPropertyParameters(Document detailDoc, Apartment apartment) {
        // Look for parameters table
        Elements paramRows = detailDoc.select("table tr, .param-row, [class*='parameter']");

        for (Element row : paramRows) {
            String rowText = row.text().toLowerCase();

            // Extract building condition
            if (rowText.contains("stav")
                    && (rowText.contains("velmi dobrý") || rowText.contains("dobrý") || rowText.contains("nový"))) {
                String condition = extractTextAfterColon(row.text());
                apartment.setBuildingCondition(condition);
            }

            // Extract ownership type
            if (rowText.contains("vlastnictví")) {
                String ownership = extractTextAfterColon(row.text());
                apartment.setBuildingType(ownership);
            }

            // Extract floor information
            if (rowText.contains("patro") || rowText.contains("podlaží")) {
                String floorInfo = extractTextAfterColon(row.text());
                Pattern floorPattern = Pattern.compile("(\\d+)\\.");
                Matcher floorMatcher = floorPattern.matcher(floorInfo);
                if (floorMatcher.find()) {
                    try {
                        apartment.setFloorNumber(Integer.parseInt(floorMatcher.group(1)));
                    } catch (NumberFormatException e) {
                        log.debug("Could not parse floor number: {}", floorMatcher.group(1));
                    }
                }
            }
        }
    }

    /**
     * Extract utilities and features from detail page
     */
    private void extractUtilitiesAndFeatures(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text().toLowerCase();
        // Extract specific amenities with enhanced patterns
        // Elevator (výtah)
        apartment.setElevator(pageText.contains("výtah") || pageText.contains("elevator"));

        // Parking (parkování, parking, garáž, garážové stání)
        apartment.setParking(pageText.contains("parkování") || pageText.contains("parking") ||
                pageText.contains("garáž") || pageText.contains("garážové stání") ||
                pageText.contains("parkovací místo"));

        // Cellar (sklep, sklepní kóje)
        apartment.setCellar(pageText.contains("sklep") || pageText.contains("sklepní kóje"));

        // Balcony (lodžie, balkon)
        apartment.setBalcony(pageText.contains("lodžie") || pageText.contains("balkon"));

        // Furnished (vybaveno, zařízeno, kompletně vybaven)
        apartment.setFurnished(pageText.contains("vybaveno") || pageText.contains("zařízeno") ||
                pageText.contains("kompletně vybaven") || pageText.contains("částečně vybaven") ||
                pageText.contains("furnished") || pageText.contains("zařízený"));

        // Garden (zahrada)
        apartment.setGarden(pageText.contains("zahrada") || pageText.contains("garden"));

        // Terrace (terasa)
        apartment.setTerrace(pageText.contains("terasa") || pageText.contains("terrace"));

        // Look for amenities in structured data or parameter tables
        Elements parameterRows = detailDoc.select("tr, .parameter-row, [class*='parameter'], [class*='feature']");
        for (Element row : parameterRows) {
            String rowText = row.text().toLowerCase();

            // Check for amenities mentioned in parameter tables
            if (rowText.contains("výtah") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setElevator(true);
            }
            if (rowText.contains("parkování") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setParking(true);
            }
            if (rowText.contains("sklep") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setCellar(true);
            }
            if (rowText.contains("balkon") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setBalcony(true);
            }
            if (rowText.contains("lodžie") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setBalcony(true);
            }
            if (rowText.contains("terasa") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setTerrace(true);
            }
            if (rowText.contains("zahrada") && (rowText.contains("ano") || rowText.contains("yes"))) {
                apartment.setGarden(true);
            }
        }

        // Extract specific measurements for cellar, balcony, etc.
        Pattern areaPattern = Pattern.compile("(lodžie|sklep|balkon|terasa|zahrada)\\s*(?:o\\s*ploše\\s*)?(\\d+)\\s*m",
                Pattern.CASE_INSENSITIVE);
        Matcher areaMatcher = areaPattern.matcher(detailDoc.text());
        while (areaMatcher.find()) {
            String featureType = areaMatcher.group(1).toLowerCase();
            int area = Integer.parseInt(areaMatcher.group(2));

            if (featureType.contains("lodžie") || featureType.contains("balkon")) {
                apartment.setBalcony(true);
                log.debug("Extracted balcony area: {} m²", area);
            } else if (featureType.contains("sklep")) {
                apartment.setCellar(true);
                log.debug("Extracted cellar area: {} m²", area);
            } else if (featureType.contains("terasa")) {
                apartment.setTerrace(true);
                log.debug("Extracted terrace area: {} m²", area);
            } else if (featureType.contains("zahrada")) {
                apartment.setGarden(true);
                log.debug("Extracted garden area: {} m²", area);
            }
        }

        // Log what amenities were found for debugging
        log.debug(
                "Extracted amenities for apartment {}: elevator={}, parking={}, cellar={}, balcony={}, terrace={}, garden={}, furnished={}",
                apartment.getExternalId(), apartment.getElevator(), apartment.getParking(), apartment.getCellar(),
                apartment.getBalcony(), apartment.getTerrace(), apartment.getGarden(), apartment.getFurnished());
    }

    /**
     * Extract contact information
     */
    private void extractContactInfo(Document detailDoc, Apartment apartment) {
        // Look for contact information
        Elements phoneElements = detailDoc.select("a[href*='tel:']");
        if (!phoneElements.isEmpty()) {
            String phone = phoneElements.first().attr("href").replace("tel:", "");
            apartment.setContactPhone(phone);
            log.debug("Extracted contact phone: {}", phone);
        }

        Elements emailElements = detailDoc.select("a[href*='mailto:']");
        if (!emailElements.isEmpty()) {
            String email = emailElements.first().attr("href").replace("mailto:", "");
            apartment.setContactEmail(email);
            log.debug("Extracted contact email: {}", email);
        }

        // Look for agent/agency information
        Element agentElement = detailDoc.selectFirst("[class*='agent'], [class*='contact-person']");
        if (agentElement != null) {
            apartment.setAgentName(agentElement.text().trim());
        }

        // Bezrealitky specific - often shows "Bez realitky" as agency
        apartment.setAgencyName("Bez realitky");
    }

    /**
     * Extract building and location details
     */
    private void extractBuildingDetails(Document detailDoc, Apartment apartment) {
        String pageText = detailDoc.text();

        // Extract building type information
        if (pageText.toLowerCase().contains("cihlová")) {
            apartment.setBuildingType("Cihlová stavba");
        } else if (pageText.toLowerCase().contains("panel")) {
            apartment.setBuildingType("Panelová stavba");
        }

        // Extract year information
        Pattern yearPattern = Pattern.compile("rok\\s*(\\d{4})|rekonstrukc[ei]\\s*(\\d{4})", Pattern.CASE_INSENSITIVE);
        Matcher yearMatcher = yearPattern.matcher(pageText);
        if (yearMatcher.find()) {
            try {
                String yearStr = yearMatcher.group(1) != null ? yearMatcher.group(1) : yearMatcher.group(2);
                apartment.setYearBuilt(Integer.parseInt(yearStr));
                log.debug("Extracted year: {}", yearStr);
            } catch (NumberFormatException e) {
                log.debug("Could not parse year");
            }
        }

        // Extract energy class
        extractEnergyClass(detailDoc, apartment);

        // Extract neighborhood information from vicinity section
        Element vicinityElement = detailDoc.selectFirst("[class*='vicinity'], [class*='okolí']");
        if (vicinityElement != null) {
            String vicinityText = vicinityElement.text();
            // Extract the most relevant neighborhood info
            if (vicinityText.length() > 10) {
                apartment.setNeighborhood(vicinityText.substring(0, Math.min(vicinityText.length(), 200)));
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
     * Helper method to extract text after colon
     */
    private String extractTextAfterColon(String text) {
        int colonIndex = text.indexOf(':');
        if (colonIndex >= 0 && colonIndex < text.length() - 1) {
            return text.substring(colonIndex + 1).trim();
        }
        return text.trim();
    }

    /**
     * Extract specific price that comes after a specific label in the text
     */
    private BigDecimal extractSpecificPrice(String text, String label) {
        if (text == null || text.isEmpty() || label == null) {
            return null;
        }

        log.debug("Attempting to extract price for '{}' from: '{}'", label, text);

        // Create a pattern that looks for the label followed by a price
        String escapedLabel = Pattern.quote(label);
        Pattern specificPattern = Pattern.compile(escapedLabel + "\\s*:?\\s*([0-9\\s,]+)\\s*(?:Kč|€)",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = specificPattern.matcher(text);

        if (matcher.find()) {
            String priceStr = matcher.group(1)
                    .replaceAll("\\s+", "")
                    .replaceAll(",", "");
            try {
                BigDecimal price = new BigDecimal(priceStr);
                log.debug("Successfully extracted specific price for '{}': {}", label, price);
                return price;
            } catch (NumberFormatException e) {
                log.debug("Could not parse specific price for '{}': {}", label, matcher.group(1));
            }
        }

        // Fallback to general price extraction if specific pattern fails
        return extractPrice(text);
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
                "([0-9\\s,]+)\\s*EUR", // "1000 EUR"
                "([0-9\\s,]+)\\s*eur", // "1000 eur"
                "([0-9\\s,]+)\\s*Kč/měsíc", // "25000 Kč/měsíc"
                "([0-9\\s,]+)\\s*€/měsíc", // "1000 €/měsíc"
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
                    // Sanity check - price should be reasonable for rentals
                    // CZK: 5,000 - 200,000 CZK, EUR: 200 - 8,000 EUR
                    if ((price.compareTo(new BigDecimal(5000)) >= 0 && price.compareTo(new BigDecimal(200000)) <= 0) ||
                            (price.compareTo(new BigDecimal(200)) >= 0 && price.compareTo(new BigDecimal(8000)) <= 0)) {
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

            Set<User.PragueDistrict> mappedDistricts = SubdistrictMapping.getDistrictsForSubdistrict(subdistrict);
            if (!mappedDistricts.isEmpty()) {
                districts.addAll(mappedDistricts);
                log.debug("Mapped subdistrict '{}' to districts: {}", subdistrict, mappedDistricts);
                return districts;
            }
        }

        // Enhanced pattern for "Praha X" format (e.g., "Praha 2", "Praha - Vinohrady")
        Pattern pragueDistrictPattern = Pattern.compile("praha\\s*[\\-–]?\\s*(\\d+)|praha\\s+(\\d+)",
                Pattern.CASE_INSENSITIVE);
        Matcher pragueDistrictMatcher = pragueDistrictPattern.matcher(address);
        if (pragueDistrictMatcher.find()) {
            String districtNumber = pragueDistrictMatcher.group(1) != null ? pragueDistrictMatcher.group(1)
                    : pragueDistrictMatcher.group(2);
            try {
                int districtNum = Integer.parseInt(districtNumber);
                for (User.PragueDistrict district : User.PragueDistrict.values()) {
                    if (district.getDisplay().contains(String.valueOf(districtNum))) {
                        districts.add(district);
                        log.debug("Found Prague district number match: {}", district);
                        return districts;
                    }
                }
            } catch (NumberFormatException e) {
                log.debug("Could not parse district number: {}", districtNumber);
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
