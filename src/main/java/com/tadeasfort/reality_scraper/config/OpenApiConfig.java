package com.tadeasfort.reality_scraper.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Value("${app.base-url}")
    private String baseUrl;

    @Bean
    public OpenAPI realityScraperOpenAPI() {
        Server server = new Server();
        server.setUrl(baseUrl);
        server.setDescription("Reality Scraper API");

        Contact contact = new Contact();
        contact.setEmail("admin@realityscraper.com");
        contact.setName("Reality Scraper Team");

        License license = new License()
                .name("MIT License")
                .url("https://choosealicense.com/licenses/mit/");

        Info info = new Info()
                .title("Reality Scraper API")
                .version("1.0")
                .contact(contact)
                .description("API for Reality Scraper - Find your perfect flat in Prague")
                .termsOfService("https://realityscraper.com/terms")
                .license(license);

        return new OpenAPI()
                .info(info)
                .servers(List.of(server));
    }
}