package com.tadeasfort.reality_scraper.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.mail.host=localhost",
        "spring.mail.port=1025",
        "spring.mail.username=test@example.com",
        "spring.mail.password=password",
        "app.email.from=test@realityscraper.com",
        "app.base-url=http://localhost:8080"
})
class EmailServiceSimpleTest {

    @Autowired
    private EmailService emailService;

    @Test
    void testEmailServiceBeanExists() {
        // Test that the EmailService bean is properly configured
        assertThat(emailService).isNotNull();
    }

    @Test
    void testEmailConfigurationTest() {
        // This tests the health check method without actually sending emails
        // The method should return false in test environment without real SMTP
        boolean isHealthy = emailService.testEmailConfiguration();

        // In test environment this might be false, which is expected
        assertThat(isHealthy).isNotNull(); // Just verify it doesn't throw exception
    }
}