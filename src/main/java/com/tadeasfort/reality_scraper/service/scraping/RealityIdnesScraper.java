package com.tadeasfort.reality_scraper.service.scraping;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.ApartmentRepository;
import com.tadeasfort.reality_scraper.util.SubdistrictMapping;
import lombok.RequiredArgsConstructor;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
@RequiredArgsConstructor
public class RealityIdnesScraper {

    private final ApartmentRepository apartmentRepository;

    private static final String BASE_URL = "https://reality.idnes.cz";
    private static final String SEARCH_PATH = "/s/pronajem/byty/";

    // Concurrency and pagination constants
    private static final int MAX_CONCURRENT_PAGES = 5; // Process 3 pages concurrently
    private static final int FIRST_RUN_MAX_PAGES = 5; // Full scraping for first run
    private static final int SUBSEQUENT_RUN_MAX_PAGES = 1; // Only check first page for new listings (efficiency)
    private static final Executor SCRAPING_EXECUTOR = Executors.newFixedThreadPool(MAX_CONCURRENT_PAGES);

    // Patterns for extracting data
    private static final Pattern PRICE_PATTERN = Pattern.compile("([0-9\\s]+)\\s*Kč/měsíc");
    private static final Pattern AREA_PATTERN = Pattern.compile("([0-9]+)\\s*m²");
    private static final Pattern FLAT_TYPE_PATTERN = Pattern.compile("(\\d+\\+(?:kk|\\d+))");
    private static final Pattern LISTING_ID_PATTERN = Pattern.compile("/detail/[^/]+/[^/]+/[^/]+/([a-f0-9]+)/?");

    // RealityIdnes flat type parameter mappings
    private static final Map<User.FlatType, String> FLAT_TYPE_MAPPING = new HashMap<>() {
        {
            // Note: ONE_ROOM (1+0) is not supported by iDNES Reality, so it's omitted
            put(User.FlatType.ONE_PLUS_KK, "1k");
            put(User.FlatType.ONE_PLUS_ONE, "11");
            put(User.FlatType.TWO_PLUS_KK, "2k");
            put(User.FlatType.TWO_PLUS_ONE, "21");
            put(User.FlatType.THREE_PLUS_KK, "3k");
            put(User.FlatType.THREE_PLUS_ONE, "31");
            put(User.FlatType.FOUR_PLUS_KK, "4k");
            put(User.FlatType.FOUR_PLUS_ONE, "41");
            put(User.FlatType.FIVE_PLUS_KK, "5k");
            put(User.FlatType.FIVE_PLUS_ONE, "51");
            put(User.FlatType.SIX_PLUS, "6k");
        }
    };

    // District pattern for extracting Prague districts from address
    private static final Pattern DISTRICT_PATTERN = Pattern.compile("Praha\\s+(\\d+)");

    /**
     * Build search URL based on user preferences
     */
    public String buildSearchUrl(Set<User.PragueDistrict> districts,
            Set<User.FlatType> flatTypes,
            BigDecimal minPrice,
            BigDecimal maxPrice) {

        StringBuilder url = new StringBuilder(BASE_URL + SEARCH_PATH);

        // Add price range in path (iDNES format: nad-10000-do-50000-za-mesic)
        if (minPrice != null || maxPrice != null) {
            if (minPrice != null && maxPrice != null) {
                url.append("nad-").append(minPrice.intValue()).append("-do-").append(maxPrice.intValue())
                        .append("-za-mesic/");
            } else if (minPrice != null) {
                url.append("nad-").append(minPrice.intValue()).append("-za-mesic/");
            } else if (maxPrice != null) {
                url.append("do-").append(maxPrice.intValue()).append("-za-mesic/");
            }
        }

        // Add location - prefer single district if provided, otherwise use "praha"
        if (districts != null && !districts.isEmpty()) {
            // For now, use the first district
            User.PragueDistrict district = districts.iterator().next();
            url.append("praha-").append(district.ordinal() + 1).append("/");
        } else {
            // Default to all Prague
            url.append("praha/");
        }

        // Build query parameters
        List<String> params = new ArrayList<>();

        // Flat types - add as array parameters (URL encoded)
        if (flatTypes != null && !flatTypes.isEmpty()) {
            int index = 0;
            for (User.FlatType flatType : flatTypes) {
                String flatTypeParam = FLAT_TYPE_MAPPING.get(flatType);
                if (flatTypeParam != null) {
                    params.add(URLEncoder.encode("s-qc[subtypeFlat][" + index + "]", StandardCharsets.UTF_8) + "=" +
                            URLEncoder.encode(flatTypeParam, StandardCharsets.UTF_8));
                    index++;
                }
            }
        }

        // Add page parameter - but only for page 2 and beyond (iDNES uses no param for
        // page 1, page=1 for page 2, etc.)
        // This is handled in updatePageInUrl method, so we don't add it here for the
        // base URL

        if (!params.isEmpty()) {
            url.append("?").append(String.join("&", params));
        }

        return url.toString();
    }

    /**
     * Scrape apartments from RealityIdnes based on search URL with concurrency and
     * age tracking
     */
    public List<Apartment> scrapeApartments(String searchUrl) throws IOException, InterruptedException {
        return scrapeApartmentsWithUserContext(searchUrl, null);
    }

    /**
     * Enhanced scraping with user context for age tracking and district filtering
     */
    public List<Apartment> scrapeApartmentsWithUserContext(String searchUrl, Set<User.PragueDistrict> userDistricts)
            throws IOException, InterruptedException {
        log.info("Starting to scrape apartments from: {}", searchUrl);

        // Determine if this is a first run or subsequent run
        boolean isFirstRun = isFirstRunForSource();
        int maxPages = isFirstRun ? FIRST_RUN_MAX_PAGES : SUBSEQUENT_RUN_MAX_PAGES;

        log.info("Detected {} run, will scrape up to {} pages",
                isFirstRun ? "FIRST" : "SUBSEQUENT", maxPages);

        // For first run or when only checking few pages, use concurrent scraping
        if (maxPages <= MAX_CONCURRENT_PAGES || isFirstRun) {
            return scrapeApartmentsConcurrently(searchUrl, maxPages, userDistricts);
        } else {
            return scrapeApartmentsSequentially(searchUrl, maxPages, userDistricts);
        }
    }

    /**
     * Check if this is the first run for RealityIdnes source
     */
    private boolean isFirstRunForSource() {
        try {
            long existingCount = apartmentRepository
                    .countBySourceAndIsActiveTrue(Apartment.ApartmentSource.REALITYIDNES);
            return existingCount == 0;
        } catch (Exception e) {
            log.warn("Error checking existing apartments count, assuming first run: {}", e.getMessage());
            return true;
        }
    }

    /**
     * Scrape apartments concurrently across multiple pages
     */
    private List<Apartment> scrapeApartmentsConcurrently(String searchUrl, int maxPages,
            Set<User.PragueDistrict> userDistricts)
            throws InterruptedException {
        log.info("Using concurrent scraping for {} pages", maxPages);

        List<CompletableFuture<List<Apartment>>> futures = new ArrayList<>();

        // Create futures for each page
        for (int page = 1; page <= maxPages; page++) {
            final int currentPage = page;
            CompletableFuture<List<Apartment>> future = CompletableFuture.supplyAsync(() -> {
                try {
                    // Add staggered delay to avoid overwhelming the server
                    Thread.sleep((currentPage - 1) * 2000L);
                    return scrapeSinglePage(searchUrl, currentPage, userDistricts);
                } catch (Exception e) {
                    log.error("Error scraping page {} concurrently: {}", currentPage, e.getMessage());
                    return new ArrayList<>();
                }
            }, SCRAPING_EXECUTOR);

            futures.add(future);
        }

        // Collect results from all pages
        List<Apartment> allApartments = new ArrayList<>();
        for (CompletableFuture<List<Apartment>> future : futures) {
            try {
                List<Apartment> pageApartments = future.get();
                allApartments.addAll(pageApartments);
            } catch (Exception e) {
                log.error("Error getting concurrent scraping result: {}", e.getMessage());
            }
        }

        log.info("Successfully scraped {} apartments concurrently from {} pages",
                allApartments.size(), maxPages);
        return allApartments;
    }

    /**
     * Scrape apartments sequentially (fallback for large page counts)
     */
    private List<Apartment> scrapeApartmentsSequentially(String searchUrl, int maxPages,
            Set<User.PragueDistrict> userDistricts)
            throws IOException, InterruptedException {
        log.info("Using sequential scraping for {} pages", maxPages);

        List<Apartment> apartments = new ArrayList<>();

        for (int currentPage = 1; currentPage <= maxPages; currentPage++) {
            try {
                List<Apartment> pageApartments = scrapeSinglePage(searchUrl, currentPage, userDistricts);

                if (pageApartments.isEmpty()) {
                    log.info("No more apartments found on page {}, stopping", currentPage);
                    break;
                }

                apartments.addAll(pageApartments);

                // Add delay between pages for sequential processing
                if (currentPage < maxPages) {
                    Thread.sleep(2000);
                }

            } catch (Exception e) {
                log.error("Error scraping page {} sequentially: {}", currentPage, e.getMessage());
                break;
            }
        }

        log.info("Successfully scraped {} apartments sequentially from {} pages",
                apartments.size(), maxPages);
        return apartments;
    }

    /**
     * Scrape a single page and return apartments
     */
    private List<Apartment> scrapeSinglePage(String searchUrl, int pageNumber, Set<User.PragueDistrict> userDistricts)
            throws IOException, InterruptedException {
        String pageUrl = updatePageInUrl(searchUrl, pageNumber);
        log.info("Scraping page {}: {}", pageNumber, pageUrl);

        try {
            Document doc = Jsoup.connect(pageUrl)
                    .userAgent("Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.5")
                    .header("Accept-Encoding", "gzip, deflate, br, zstd")
                    .header("Connection", "keep-alive")
                    .header("Upgrade-Insecure-Requests", "1")
                    .timeout(30000)
                    .followRedirects(true)
                    .get();

            // Find apartment listing elements
            Elements apartmentElements = doc.select("div.c-products__inner a.c-products__link[href*='/detail/']");

            if (apartmentElements.isEmpty()) {
                log.info("No apartments found on page {}", pageNumber);
                return new ArrayList<>();
            }

            log.info("Found {} apartment links on page {}", apartmentElements.size(), pageNumber);

            List<Apartment> pageApartments = new ArrayList<>();
            for (Element apartmentElement : apartmentElements) {
                try {
                    Apartment apartment = parseApartmentElement(apartmentElement);
                    if (apartment != null) {
                        // Apply district filtering if user districts are provided
                        if (userDistricts == null || userDistricts.isEmpty() ||
                                apartment.hasAnyDistrict(userDistricts)) {
                            pageApartments.add(apartment);
                        } else {
                            log.debug("Apartment {} filtered out due to district mismatch",
                                    apartment.getExternalId());
                        }
                    }

                    // Small delay between apartment parsing to be respectful
                    Thread.sleep(1500);
                } catch (Exception e) {
                    log.warn("Error parsing apartment element on page {}: {}", pageNumber, e.getMessage());
                }
            }

            return pageApartments;

        } catch (IOException e) {
            log.error("Error fetching page {}: {}", pageNumber, e.getMessage());
            throw e;
        }
    }

    /**
     * Parse individual apartment element to create Apartment object
     */
    private Apartment parseApartmentElement(Element apartmentElement) {
        try {
            String href = apartmentElement.attr("href");
            if (href.isEmpty()) {
                return null;
            }

            // Extract listing ID from the data attributes or URL
            String listingId = extractListingId(apartmentElement, href);
            if (listingId == null) {
                return null;
            }

            // Build full URL
            String fullUrl = href.startsWith("http") ? href : BASE_URL + href;

            // Create apartment object
            Apartment apartment = new Apartment(Apartment.ApartmentSource.REALITYIDNES, listingId, fullUrl);

            // Extract basic information from apartment element
            extractBasicInfoFromElement(apartmentElement, apartment);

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

            // Store raw data for debugging
            apartment.setScrapedData(apartmentElement.toString());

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
            log.warn("Error parsing apartment element: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract basic information from apartment element
     */
    private void extractBasicInfoFromElement(Element apartmentElement, Apartment apartment) {
        // Extract title from the link text or nearby elements
        String title = extractTitle(apartmentElement);
        if (title != null && !title.trim().isEmpty()) {
            apartment.setTitle(title);
        }

        // Extract price from the apartment card
        BigDecimal price = extractPrice(apartmentElement);
        if (price != null) {
            apartment.setPricePerMonth(price);
        }

        // Extract location/address
        String address = extractAddress(apartmentElement);
        if (address != null && !address.trim().isEmpty()) {
            apartment.setAddress(address);
        }

        // Extract area if available
        Integer area = extractArea(apartmentElement);
        if (area != null) {
            apartment.setAreaSqm(area);
        }

        // Extract flat type from title or other elements
        User.FlatType flatType = extractFlatType(title != null ? title : "");
        if (flatType != null) {
            apartment.setFlatType(flatType);
        }

        // Extract district from address using enhanced mapping
        Set<User.PragueDistrict> districts = extractDistrictsFromAddress(address);
        if (!districts.isEmpty()) {
            apartment.addDistricts(districts);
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
        Elements paramElements = detailDoc.select("table tr, .param, [class*='parameter'], [class*='detail']");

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
            apartment.setAgencyName("Reality.iDNES.cz");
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
     * Extract listing ID from element or URL
     */
    private String extractListingId(Element element, String href) {
        // Try to find listing ID from detail URL pattern
        Matcher matcher = LISTING_ID_PATTERN.matcher(href);
        if (matcher.find()) {
            return matcher.group(1);
        }

        // Try to find ID in data attributes
        String dataId = element.attr("data-id");
        if (!dataId.isEmpty()) {
            return dataId;
        }

        // Fallback: extract from href path (look for long hex strings)
        String[] pathParts = href.split("/");
        for (String part : pathParts) {
            if (part.length() > 20 && part.matches("[a-f0-9]+")) {
                return part;
            }
        }

        // Last resort: generate from href hash
        return String.valueOf(Math.abs(href.hashCode()));
    }

    /**
     * Extract title from apartment element
     */
    private String extractTitle(Element element) {
        // Look for title in the c-products__content div
        Element titleElement = element.select("h2.c-products__title").first();
        if (titleElement != null) {
            return titleElement.text().trim();
        }

        // Fallback: look in the element's text content
        String text = element.text();
        if (text != null && !text.trim().isEmpty()) {
            return text.trim();
        }

        // Look for title in nearby elements (going up the DOM tree)
        Element parent = element.parent();
        while (parent != null) {
            Element titleElement2 = parent.selectFirst("h2, h3, .title, [class*='title']");
            if (titleElement2 != null) {
                return titleElement2.text().trim();
            }
            parent = parent.parent();
            if (parent.tagName().equals("body"))
                break; // Don't go too far up
        }

        return null;
    }

    /**
     * Extract price from apartment element
     */
    private BigDecimal extractPrice(Element element) {
        // Look for price in the c-products__price strong element
        Element priceElement = element.select("p.c-products__price strong").first();
        if (priceElement != null) {
            String priceText = priceElement.text();
            Matcher matcher = PRICE_PATTERN.matcher(priceText);
            if (matcher.find()) {
                try {
                    String priceStr = matcher.group(1).replaceAll("\\s+", "");
                    return new BigDecimal(priceStr);
                } catch (NumberFormatException e) {
                    log.debug("Could not parse price: {}", matcher.group(1));
                }
            }
        }

        // Fallback: look in the element's text content and nearby elements
        Element current = element;
        for (int i = 0; i < 3; i++) { // Check element and up to 2 parents
            if (current == null)
                break;

            String text = current.text();
            Matcher matcher = PRICE_PATTERN.matcher(text);
            if (matcher.find()) {
                try {
                    String priceStr = matcher.group(1).replaceAll("\\s+", "");
                    return new BigDecimal(priceStr);
                } catch (NumberFormatException e) {
                    log.debug("Could not parse price: {}", matcher.group(1));
                }
            }

            current = current.parent();
        }

        return null;
    }

    /**
     * Extract address from apartment element
     */
    private String extractAddress(Element element) {
        // Look for address in the c-products__info element
        Element addressElement = element.select("p.c-products__info").first();
        if (addressElement != null) {
            return addressElement.text().trim();
        }

        // Fallback: Look in the element's text content
        String text = element.text();

        // Look for patterns like "street, Praha X - district"
        String[] parts = text.split(",");
        for (String part : parts) {
            part = part.trim();
            if (part.toLowerCase().contains("praha")) {
                return part;
            }
        }

        // If no address found in direct text, look in parent elements
        Element parent = element.parent();
        while (parent != null) {
            Elements addressElements = parent.select(".address, .location, [class*='info']");
            for (Element addrElement : addressElements) {
                String addrText = addrElement.text().trim();
                if (addrText.toLowerCase().contains("praha")) {
                    return addrText;
                }
            }
            parent = parent.parent();
            if (parent.tagName().equals("body"))
                break;
        }

        return text; // Return full text as fallback
    }

    /**
     * Extract area from text
     */
    private Integer extractArea(Element element) {
        String text = element.text();
        Matcher matcher = AREA_PATTERN.matcher(text);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                log.debug("Could not parse area: {}", matcher.group(1));
            }
        }
        return null;
    }

    /**
     * Extract flat type from text
     */
    private User.FlatType extractFlatType(String text) {
        if (text == null)
            return null;

        Matcher matcher = FLAT_TYPE_PATTERN.matcher(text);
        if (matcher.find()) {
            String flatTypeStr = matcher.group(1);
            return parseFlatType(flatTypeStr);
        }

        return null;
    }

    /**
     * Parse flat type from string
     */
    private User.FlatType parseFlatType(String flatTypeStr) {
        if (flatTypeStr == null)
            return null;

        String normalized = flatTypeStr.toLowerCase().trim();

        switch (normalized) {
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
            case "6+kk":
            case "6+1":
            case "6+": return User.FlatType.SIX_PLUS;
            default: return null;
        }
    }

    /**
     * Extract districts from address text using enhanced subdistrict mapping
     */
    private Set<User.PragueDistrict> extractDistrictsFromAddress(String address) {
        Set<User.PragueDistrict> districts = new HashSet<>();

        if (address == null || address.trim().isEmpty()) {
            return districts;
        }

        // Use SubdistrictMapping for better district extraction
        User.PragueDistrict mappedDistrict = SubdistrictMapping.extractDistrictFromAddress(address);
        if (mappedDistrict != null) {
            districts.add(mappedDistrict);
        }

        // Fallback: Try to find Prague district numbers in the address
        if (districts.isEmpty()) {
            Matcher matcher = DISTRICT_PATTERN.matcher(address);
            if (matcher.find()) {
                String districtNumber = matcher.group(1);
                User.PragueDistrict district = parseDistrictNumber(districtNumber);
                if (district != null) {
                    districts.add(district);
                }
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
     * Update page number in URL
     */
    private String updatePageInUrl(String url, int page) {
        // iDNES Reality pagination:
        // Page 1: no page parameter
        // Page 2: page=1
        // Page 3: page=2
        // etc.

        if (page == 1) {
            // First page should not have page parameter - remove it if present
            return url.replaceAll("[&?]page=\\d+", "");
        } else {
            // For page 2 and beyond, use page=(actualPage-1)
            int pageParam = page - 1;
            if (url.contains("page=")) {
                return url.replaceAll("page=\\d+", "page=" + pageParam);
            } else {
                String separator = url.contains("?") ? "&" : "?";
                return url + separator + "page=" + pageParam;
            }
        }
    }
}