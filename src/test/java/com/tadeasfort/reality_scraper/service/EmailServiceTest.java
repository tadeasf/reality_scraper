package com.tadeasfort.reality_scraper.service;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.thymeleaf.TemplateEngine;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.mail.host=localhost",
        "spring.mail.port=3025",
        "spring.mail.username=test@example.com",
        "spring.mail.password=password",
        "app.email.from=test@realityscraper.com",
        "app.base-url=http://localhost:8080"
})
class EmailServiceTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("test@example.com", "password"));

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender, templateEngine);
    }

    @Test
    void testSendVerificationEmail() throws MessagingException, IOException {
        // Given
        String toEmail = "user@example.com";
        String firstName = "John";
        String verificationToken = "test-token-12345";

        // When
        emailService.sendVerificationEmail(toEmail, firstName, verificationToken);

        // Then
        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1);

        Message message = messages[0];
        assertThat(message.getSubject()).contains("Verify Your Email");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(toEmail);

        String content = message.getContent().toString();
        assertThat(content).contains(firstName);
        assertThat(content).contains(verificationToken);
        assertThat(content).contains("verify-email");
    }

    @Test
    void testSendPasswordResetEmail() throws MessagingException, IOException {
        // Given
        String toEmail = "user@example.com";
        String firstName = "Jane";
        String resetToken = "reset-token-67890";

        // When
        emailService.sendPasswordResetEmail(toEmail, firstName, resetToken);

        // Then
        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1);

        Message message = messages[0];
        assertThat(message.getSubject()).contains("Reset Your Password");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(toEmail);

        String content = message.getContent().toString();
        assertThat(content).contains(firstName);
        assertThat(content).contains(resetToken);
        assertThat(content).contains("reset-password");
    }

    @Test
    void testSendWelcomeEmail() throws MessagingException, IOException {
        // Given
        String toEmail = "newuser@example.com";
        String firstName = "Alice";

        // When
        emailService.sendWelcomeEmail(toEmail, firstName);

        // Then
        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1);

        Message message = messages[0];
        assertThat(message.getSubject()).contains("Welcome");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(toEmail);

        String content = message.getContent().toString();
        assertThat(content).contains(firstName);
        assertThat(content).contains("login");
    }

    @Test
    void testSendNewApartmentsEmail() throws MessagingException, IOException {
        // Given
        User user = createTestUser();
        List<Apartment> apartments = createTestApartments();

        // When
        emailService.sendNewApartmentsEmail(user, apartments);

        // Then
        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1); // Primary email

        Message message = messages[0];
        assertThat(message.getSubject()).contains("New Apartments Found");
        assertThat(message.getSubject()).contains("(" + apartments.size() + " matches)");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(user.getEmail());

        String content = message.getContent().toString();
        assertThat(content).contains(user.getFirstName());
        assertThat(content).contains("dashboard/scraping");

        // Check that apartment details are included
        for (Apartment apartment : apartments) {
            assertThat(content).contains(apartment.getTitle());
            assertThat(content).contains(apartment.getPriceFormatted());
        }
    }

    @Test
    void testSendNewApartmentsEmailWithAdditionalEmails() throws MessagingException {
        // Given
        User user = createTestUserWithAdditionalEmails();
        List<Apartment> apartments = createTestApartments();

        // When
        emailService.sendNewApartmentsEmail(user, apartments);

        // Then
        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(3); // Primary + 2 additional emails

        // Verify all recipients received the email
        String[] expectedRecipients = {
                user.getEmail(),
                "additional1@example.com",
                "additional2@example.com"
        };

        for (int i = 0; i < messages.length; i++) {
            Message message = messages[i];
            assertThat(message.getSubject()).contains("New Apartments Found");
            String recipient = message.getAllRecipients()[0].toString();
            assertThat(expectedRecipients).contains(recipient);
        }
    }

    @Test
    void testEmailConfigurationTest() {
        // When
        boolean isHealthy = emailService.testEmailConfiguration();

        // Then
        assertThat(isHealthy).isTrue();
    }

    @Test
    void testSendVerificationEmail_InvalidEmail_ThrowsException() {
        // Given
        String invalidEmail = "invalid-email";
        String firstName = "John";
        String verificationToken = "token";

        // When & Then
        assertThrows(RuntimeException.class, () -> {
            emailService.sendVerificationEmail(invalidEmail, firstName, verificationToken);
        });
    }

    private User createTestUser() {
        User user = new User();
        user.setId(1L);
        user.setEmail("test@example.com");
        user.setFirstName("Test");
        user.setLastName("User");
        user.setPreferredFlatTypes(Set.of(User.FlatType.TWO_PLUS_KK, User.FlatType.THREE_PLUS_ONE));
        user.setPreferredDistricts(Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2));
        user.setMinPrice(20000);
        user.setMaxPrice(40000);
        user.setNotificationsEnabled(true);
        return user;
    }

    private User createTestUserWithAdditionalEmails() {
        User user = createTestUser();
        user.setAdditionalEmails(Set.of("additional1@example.com", "additional2@example.com"));
        return user;
    }

    private List<Apartment> createTestApartments() {
        List<Apartment> apartments = new ArrayList<>();

        Apartment apartment1 = new Apartment(Apartment.ApartmentSource.SREALITY, "12345", "http://example.com/1");
        apartment1.setTitle("Beautiful 2+kk in Prague 1");
        apartment1.setPricePerMonth(new BigDecimal("25000"));
        apartment1.setFlatType(User.FlatType.TWO_PLUS_KK);
        apartment1.setDistrict(User.PragueDistrict.PRAGUE_1);
        apartment1.setAddress("Václavské náměstí 1, Praha 1");
        apartment1.setAreaSqm(50);
        apartments.add(apartment1);

        Apartment apartment2 = new Apartment(Apartment.ApartmentSource.SREALITY, "67890", "http://example.com/2");
        apartment2.setTitle("Spacious 3+1 near metro");
        apartment2.setPricePerMonth(new BigDecimal("35000"));
        apartment2.setFlatType(User.FlatType.THREE_PLUS_ONE);
        apartment2.setDistrict(User.PragueDistrict.PRAGUE_2);
        apartment2.setAddress("Náměstí Míru 5, Praha 2");
        apartment2.setAreaSqm(75);
        apartments.add(apartment2);

        return apartments;
    }
}