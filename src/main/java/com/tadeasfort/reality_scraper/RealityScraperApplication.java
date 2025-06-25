package com.tadeasfort.reality_scraper;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RealityScraperApplication {

	public static void main(String[] args) {
		SpringApplication.run(RealityScraperApplication.class, args);
	}

}
