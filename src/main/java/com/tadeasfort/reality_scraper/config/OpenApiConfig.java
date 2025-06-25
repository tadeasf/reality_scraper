package com.tadeasfort.reality_scraper.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

        @Value("${app.base-url}")
        private String baseUrl;

        @Bean
        public OpenAPI najdiBytOpenAPI() {
                Server server = new Server();
                server.setUrl(baseUrl);
                server.setDescription("Najdi Byt API Server");

                Contact contact = new Contact();
                contact.setEmail("admin@najdibyt.com");
                contact.setName("Najdi Byt Team");
                contact.setUrl("https://najdibyt.com");

                License license = new License()
                                .name("MIT License")
                                .url("https://choosealicense.com/licenses/mit/");

                Info info = new Info()
                                .title("Najdi Byt API")
                                .version("1.0.0")
                                .contact(contact)
                                .description("REST API for Najdi Byt - Find your perfect flat in Prague. This API provides endpoints for apartment search, user management, and scraping job control.")
                                .termsOfService(baseUrl + "/privacy")
                                .license(license);

                // Define session-based security scheme
                SecurityScheme sessionAuth = new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JSESSIONID")
                                .description("Session-based authentication using Spring Security");

                return new OpenAPI()
                                .info(info)
                                .servers(List.of(server))
                                .components(new Components()
                                                .addSecuritySchemes("session", sessionAuth))
                                .addSecurityItem(new SecurityRequirement().addList("session"));
        }
}