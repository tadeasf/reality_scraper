package com.tadeasfort.reality_scraper.config;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

import java.time.Duration;
import java.util.Locale;

/**
 * Configuration for internationalization (i18n) support.
 * Provides locale resolution, message source configuration, and locale
 * switching capabilities.
 */
@Configuration
public class LocalizationConfig implements WebMvcConfigurer {

    /**
     * Configures the message source for internationalization.
     * Messages are stored in properties files under src/main/resources/messages/
     */
    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames("messages/messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setUseCodeAsDefaultMessage(true);
        messageSource.setFallbackToSystemLocale(false);
        messageSource.setCacheSeconds(3600); // Cache for 1 hour in production
        return messageSource;
    }

    /**
     * Configures locale resolution using cookies for persistence.
     * Users' language preferences are stored for 180 days.
     */
    @Bean
    public LocaleResolver localeResolver() {
        CookieLocaleResolver resolver = new CookieLocaleResolver("locale");
        resolver.setDefaultLocale(Locale.ENGLISH); // Default to English
        resolver.setCookieMaxAge(Duration.ofDays(180)); // 6 months
        resolver.setCookiePath("/");
        resolver.setCookieSecure(false); // Set to true in production with HTTPS
        resolver.setCookieHttpOnly(true); // Security: prevent XSS
        return resolver;
    }

    /**
     * Configures locale change interceptor to handle ?lang= URL parameters.
     * Allows users to switch languages via URL parameters.
     */
    @Bean
    public LocaleChangeInterceptor localeChangeInterceptor() {
        LocaleChangeInterceptor interceptor = new LocaleChangeInterceptor();
        interceptor.setParamName("lang");
        return interceptor;
    }

    /**
     * Registers the locale change interceptor with Spring MVC.
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(localeChangeInterceptor());
    }
}