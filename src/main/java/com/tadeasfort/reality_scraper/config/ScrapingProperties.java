package com.tadeasfort.reality_scraper.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.scraping")
public class ScrapingProperties {

    private int defaultIntervalHours = 1;
    // private int maxConcurrentJobs = 5;
    private long requestDelayMs = 2000;
    private String userAgent = "Mozilla/5.0 (X11; Linux x86_64; rv:139.0) Gecko/20100101 Firefox/139.0";
    private boolean srealityEnabled = true;
    private boolean bezrealitkyEnabled = true;
    private boolean erealityEnabled = true;
    private boolean realityidnesEnabled = true;
    private boolean bytysEnabled = true;
}