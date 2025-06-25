package com.tadeasfort.reality_scraper.config;

import com.tadeasfort.reality_scraper.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        @Autowired
        private UserService userService;

        @Bean
        public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
                return config.getAuthenticationManager();
        }

        @Bean
        public AuthenticationSuccessHandler authenticationSuccessHandler() {
                return new SimpleUrlAuthenticationSuccessHandler() {
                        @Override
                        public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {

                                // Check if this is an HTMX request
                                boolean isHtmxRequest = request.getHeader("HX-Request") != null;

                                if (isHtmxRequest) {
                                        // For HTMX requests, send a redirect header instead of a full redirect
                                        response.setHeader("HX-Redirect", "/dashboard");
                                        response.setStatus(200);
                                        response.getWriter().write(
                                                        "<div class=\"p-3 bg-green-100 border border-green-200 text-green-700 text-sm mb-4\">"
                                                                        +
                                                                        "Login successful! Redirecting to dashboard..."
                                                                        +
                                                                        "</div>");
                                } else {
                                        // Standard redirect for non-HTMX requests
                                        setDefaultTargetUrl("/dashboard");
                                        setAlwaysUseDefaultTargetUrl(false);
                                        setTargetUrlParameter("redirectTo");
                                        super.onAuthenticationSuccess(request, response, authentication);
                                }
                        }
                };
        }

        @Bean
        public AuthenticationFailureHandler authenticationFailureHandler() {
                return new SimpleUrlAuthenticationFailureHandler() {
                        @Override
                        public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {

                                String email = request.getParameter("email");
                                String errorMessage = "Invalid email or password. Please try again.";

                                // Check if this is an unverified email case
                                if (email != null && !email.trim().isEmpty()) {
                                        if (userService.isUserUnverified(email.toLowerCase().trim())) {
                                                errorMessage = "Please verify your email address before signing in. Check your inbox for the verification link.";
                                        }
                                }

                                String encodedMessage = URLEncoder.encode(errorMessage, StandardCharsets.UTF_8);
                                getRedirectStrategy().sendRedirect(request, response,
                                                "/auth/login?error=true&message=" + encodedMessage);
                        }
                };
        }

        @Bean
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                http
                                .authorizeHttpRequests(authz -> authz
                                                // Public endpoints
                                                .requestMatchers("/", "/home", "/about", "/contact", "/privacy",
                                                                "/help")
                                                .permitAll()
                                                .requestMatchers("/auth/login", "/auth/register",
                                                                "/auth/forgot-password")
                                                .permitAll()
                                                .requestMatchers("/auth/reset-password", "/auth/verify-email",
                                                                "/auth/resend-verification")
                                                .permitAll()

                                                // Static resources
                                                .requestMatchers("/css/**", "/js/**", "/images/**", "/favicon.ico")
                                                .permitAll()
                                                .requestMatchers("/webjars/**").permitAll()

                                                // Actuator endpoints
                                                .requestMatchers("/actuator/health").permitAll()

                                                // API documentation endpoints (Swagger/OpenAPI)
                                                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/api-docs/**",
                                                                "/v3/api-docs/**", "/swagger-resources/**")
                                                .permitAll()

                                                // Development endpoints (only available in dev profile)
                                                .requestMatchers("/dev/**").permitAll()

                                                // API endpoints
                                                .requestMatchers("/api/public/**").permitAll()

                                                // Protected endpoints
                                                .requestMatchers("/dashboard/**", "/profile/**", "/api/user/**",
                                                                "/api/v1/**")
                                                .authenticated()

                                                // Admin endpoints
                                                .requestMatchers("/admin/**").hasRole("ADMIN")

                                                // Default: require authentication
                                                .anyRequest().authenticated())
                                .formLogin(form -> form
                                                .loginPage("/auth/login")
                                                .loginProcessingUrl("/auth/login")
                                                .usernameParameter("email")
                                                .passwordParameter("password")
                                                .successHandler(authenticationSuccessHandler())
                                                .failureHandler(authenticationFailureHandler())
                                                .permitAll())
                                .logout(logout -> logout
                                                .logoutUrl("/auth/logout")
                                                .logoutSuccessHandler((request, response, authentication) -> {
                                                        try {
                                                                boolean isHtmxRequest = request
                                                                                .getHeader("HX-Request") != null;

                                                                if (isHtmxRequest) {
                                                                        // For HTMX requests, send redirect header
                                                                        response.setHeader("HX-Redirect",
                                                                                        "/auth/login?logout=true");
                                                                        response.setStatus(200);
                                                                } else {
                                                                        // Standard redirect for non-HTMX requests
                                                                        response.sendRedirect(
                                                                                        "/auth/login?logout=true");
                                                                }
                                                        } catch (IOException e) {
                                                                throw new RuntimeException("Logout redirect failed", e);
                                                        }
                                                })
                                                .invalidateHttpSession(true)
                                                .deleteCookies("JSESSIONID")
                                                .permitAll())
                                .rememberMe(remember -> remember
                                                .key("uniqueAndSecret")
                                                .tokenValiditySeconds(86400 * 30) // 30 days
                                                .userDetailsService(userService)
                                                .rememberMeParameter("rememberMe"))
                                .sessionManagement(session -> session
                                                .sessionFixation().migrateSession()
                                                .maximumSessions(3)
                                                .maxSessionsPreventsLogin(false))
                                .csrf(AbstractHttpConfigurer::disable) // Disabled for HTMX simplicity, enable in
                                                                       // production with proper
                                                                       // CSRF tokens
                                .headers(headers -> headers
                                                .frameOptions(Customizer.withDefaults())
                                                .contentTypeOptions(Customizer.withDefaults())
                                                .httpStrictTransportSecurity(hstsConfig -> hstsConfig
                                                                .maxAgeInSeconds(31536000)
                                                                .includeSubDomains(true)));

                return http.build();
        }
}