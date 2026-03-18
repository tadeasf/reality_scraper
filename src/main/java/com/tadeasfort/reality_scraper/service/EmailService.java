package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final ApartmentService apartmentService;

    @Value("${app.email.from}")
    private String fromEmail;

    @Value("${app.base-url}")
    private String baseUrl;

    public void sendVerificationEmail(String toEmail, String firstName, String verificationToken) {
        try {
            log.info("Attempting to send verification email to: {}", toEmail);

            // Get the current locale from the LocaleContextHolder
            Locale locale = LocaleContextHolder.getLocale();

            Context context = new Context(locale);
            context.setVariable("firstName", firstName);
            context.setVariable("verificationUrl", baseUrl + "/auth/verify-email?token=" + verificationToken);
            context.setVariable("baseUrl", baseUrl);

            String htmlContent = templateEngine.process("emails/verification", context);

            sendHtmlEmail(toEmail, "Verify Your Email - Reality Scraper", htmlContent);

            log.info("Verification email sent successfully to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send verification email to: {}. Error: {}", toEmail, e.getMessage(), e);
            throw new RuntimeException("Failed to send verification email: " + e.getMessage(), e);
        }
    }

    public void sendPasswordResetEmail(String toEmail, String firstName, String resetToken) {
        try {
            log.info("Attempting to send password reset email to: {}", toEmail);

            // Get the current locale from the LocaleContextHolder
            Locale locale = LocaleContextHolder.getLocale();

            Context context = new Context(locale);
            context.setVariable("firstName", firstName);
            context.setVariable("resetUrl", baseUrl + "/auth/reset-password?token=" + resetToken);
            context.setVariable("baseUrl", baseUrl);

            String htmlContent = templateEngine.process("emails/password-reset", context);

            sendHtmlEmail(toEmail, "Reset Your Password - Reality Scraper", htmlContent);

            log.info("Password reset email sent successfully to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send password reset email to: {}. Error: {}", toEmail, e.getMessage(), e);
            throw new RuntimeException("Failed to send password reset email: " + e.getMessage(), e);
        }
    }

    public void sendWelcomeEmail(String toEmail, String firstName) {
        try {
            log.info("Attempting to send welcome email to: {}", toEmail);

            // Get the current locale from the LocaleContextHolder
            Locale locale = LocaleContextHolder.getLocale();

            Context context = new Context(locale);
            context.setVariable("firstName", firstName);
            context.setVariable("loginUrl", baseUrl + "/auth/login");
            context.setVariable("baseUrl", baseUrl);

            String htmlContent = templateEngine.process("emails/welcome", context);

            sendHtmlEmail(toEmail, "Welcome to Reality Scraper!", htmlContent);

            log.info("Welcome email sent successfully to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send welcome email to: {}. Error: {}", toEmail, e.getMessage(), e);
            // Don't throw exception for welcome email failure
        }
    }

    private void sendHtmlEmail(String to, String subject, String htmlContent) throws MessagingException {
        log.debug("Preparing to send email to: {} with subject: {}", to, subject);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            log.debug("Sending email via SMTP to: {} from: {}", to, fromEmail);

            if (mailSender instanceof JavaMailSenderImpl) {
                JavaMailSenderImpl impl = (JavaMailSenderImpl) mailSender;
                log.debug("SMTP Configuration - Host: {}, Port: {}, Username: {}",
                        impl.getHost(), impl.getPort(), impl.getUsername());
                log.debug("JavaMailSender properties: {}", impl.getJavaMailProperties());
            } else {
                log.debug("JavaMailSender type: {}", mailSender.getClass().getName());
            }

            mailSender.send(message);
            log.info("Email sent successfully via SMTP to: {}", to);
        } catch (Exception e) {
            log.error("SMTP Error when sending email to: {}. Error details: {}", to, e.getMessage());
            log.error("Full exception: ", e);
            throw e;
        }
    }

    /**
     * Test email configuration by attempting to connect to SMTP server
     * This method can be used for health checks without sending actual emails
     */
    public boolean testEmailConfiguration() {
        try {
            log.info("Testing email configuration...");
            mailSender.createMimeMessage(); // This will test the connection
            log.info("Email configuration test passed");
            return true;
        } catch (Exception e) {
            log.error("Email configuration test failed: {}", e.getMessage());
            return false;
        }
    }

    public void sendNewApartmentsEmail(User user, List<Apartment> apartments) {
        try {
            log.info("Attempting to send new apartments email to: {} with {} apartments",
                    user.getEmail(), apartments.size());

            // Get user-specific statistics with null for all advanced filters to match
            // user's base preferences
            ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatisticsForUser(
                    user,
                    null, // hasElevator
                    null, // hasParking
                    null, // hasCellar
                    null, // hasBalcony
                    null, // hasTerrace
                    null, // hasGarden
                    null, // isFurnished
                    null, // energyClasses
                    null, // minFloor
                    null, // maxFloor
                    null, // minYearBuilt
                    null, // maxYearBuilt
                    null, // maxUtilityFees
                    null // maxSecurityDeposit
            );

            // Calculate email-specific statistics
            int apartmentCount = apartments.size();
            long sourceCount = apartments.stream()
                    .map(Apartment::getSource)
                    .distinct()
                    .count();

            Double avgPrice = stats.averagePrice();
            String priceRange = null;

            if (stats.minPrice() > 0 && stats.maxPrice() > 0) {
                priceRange = formatPriceRange(BigDecimal.valueOf(stats.minPrice()),
                        BigDecimal.valueOf(stats.maxPrice()));
            }

            Context context = new Context();
            context.setVariable("firstName", user.getFirstName());
            context.setVariable("apartmentCount", apartmentCount);
            context.setVariable("sourceCount", sourceCount);
            context.setVariable("avgPrice", avgPrice);
            context.setVariable("priceRange", priceRange);
            context.setVariable("scrapingDate", java.time.LocalDateTime.now());
            context.setVariable("userPreferences", user);

            // Format user preferences for display
            String preferredFlatTypesDisplay = user.getPreferredFlatTypes() != null
                    && !user.getPreferredFlatTypes().isEmpty()
                            ? user.getPreferredFlatTypes().stream()
                                    .map(ft -> ft.getDisplay())
                                    .collect(java.util.stream.Collectors.joining(", "))
                            : "All types";

            String preferredDistrictsDisplay = user.getPreferredDistricts() != null
                    && !user.getPreferredDistricts().isEmpty()
                            ? user.getPreferredDistricts().stream()
                                    .map(d -> d.getDisplay())
                                    .collect(java.util.stream.Collectors.joining(", "))
                            : "All districts";

            context.setVariable("preferredFlatTypesDisplay", preferredFlatTypesDisplay);
            context.setVariable("preferredDistrictsDisplay", preferredDistrictsDisplay);
            context.setVariable("dashboardUrl", baseUrl + "/dashboard/scraping");
            context.setVariable("preferencesUrl", baseUrl + "/dashboard/preferences");
            context.setVariable("baseUrl", baseUrl);

            String htmlContent = templateEngine.process("emails/new-apartments", context);
            String subject = String.format("🏠 New Apartments Found (%d matches) - Najdi Byt", apartments.size());

            // Send to primary email
            sendHtmlEmail(user.getEmail(), subject, htmlContent);

            // Send to additional emails if any
            if (user.getAdditionalEmails() != null && !user.getAdditionalEmails().isEmpty()) {
                for (String additionalEmail : user.getAdditionalEmails()) {
                    if (additionalEmail != null && !additionalEmail.trim().isEmpty()) {
                        try {
                            sendHtmlEmail(additionalEmail.trim(), subject, htmlContent);
                            log.info("New apartments email sent to additional address: {}", additionalEmail);
                        } catch (Exception e) {
                            log.error("Failed to send to additional email {}: {}", additionalEmail, e.getMessage());
                            // Continue with other emails even if one fails
                        }
                    }
                }
            }

            log.info("New apartments email sent successfully to: {} and {} additional addresses",
                    user.getEmail(), user.getAdditionalEmails() != null ? user.getAdditionalEmails().size() : 0);

        } catch (Exception e) {
            log.error("Failed to send new apartments email to: {}. Error: {}", user.getEmail(), e.getMessage(), e);
            throw new RuntimeException("Failed to send new apartments email: " + e.getMessage(), e);
        }
    }

    private String formatPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice.equals(maxPrice)) {
            return formatPrice(minPrice);
        }
        return formatPrice(minPrice) + " - " + formatPrice(maxPrice);
    }

    private String formatPrice(BigDecimal price) {
        if (price.compareTo(BigDecimal.valueOf(1000)) >= 0) {
            return String.format("%.0fk", price.doubleValue() / 1000);
        }
        return String.format("%.0f", price.doubleValue());
    }

    public void sendSupportRequestEmail(String name, String email, String category, String subject, String message) {
        try {
            log.info("Attempting to send support request email from: {} to support", email);

            // Get the current locale from the LocaleContextHolder
            Locale locale = LocaleContextHolder.getLocale();

            Context context = new Context(locale);
            context.setVariable("name", name);
            context.setVariable("email", email);
            context.setVariable("category", category);
            context.setVariable("subject", subject);
            context.setVariable("message", message);
            context.setVariable("baseUrl", baseUrl);

            String htmlContent = templateEngine.process("emails/support-request", context);

            // Use localized subject from message properties
            String emailSubject = String.format("[Support] %s - %s", category, subject);

            // Send to support email
            sendHtmlEmail("support@tadeasfort.com", emailSubject, htmlContent);

            log.info("Support request email sent successfully to support@tadeasfort.com from: {}", email);
        } catch (Exception e) {
            log.error("Failed to send support request email from: {}. Error: {}", email, e.getMessage(), e);
            throw new RuntimeException("Failed to send support request email: " + e.getMessage(), e);
        }
    }
}