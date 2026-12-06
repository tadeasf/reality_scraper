package com.tadeasfort.reality_scraper.config;

import com.tadeasfort.reality_scraper.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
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

        @Autowired
        private MessageSource messageSource;

        @Value("${app.base-url}")
        private String baseUrl;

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
                                String errorMessage = messageSource.getMessage("auth.login.invalid", null,
                                                LocaleContextHolder.getLocale());

                                // Check if this is an unverified email case
                                if (email != null && !email.trim().isEmpty()) {
                                        if (userService.isUserUnverified(email.toLowerCase().trim())) {
                                                errorMessage = messageSource.getMessage("auth.login.unverified", null,
                                                                LocaleContextHolder.getLocale());
                                        }
                                }

                                // Check if this is an HTMX request
                                boolean isHtmxRequest = request.getHeader("HX-Request") != null;

                                if (isHtmxRequest) {
                                        // For HTMX requests, return partial HTML content
                                        response.setStatus(200);
                                        response.setContentType("text/html; charset=UTF-8");

                                        StringBuilder htmlResponse = new StringBuilder();
                                        htmlResponse.append("<div id=\"login-form\" hx-swap-oob=\"true\">");
                                        htmlResponse.append(
                                                        "<form th:action=\"@{/auth/login}\" method=\"post\" class=\"mt-8 space-y-6\"");
                                        htmlResponse.append(
                                                        " hx-post=\"/auth/login\" hx-target=\"#login-form\" hx-swap=\"outerHTML\" hx-indicator=\"#login-spinner\">");

                                        // Error message
                                        htmlResponse.append(
                                                        "<div class=\"p-3 bg-red-100 border border-red-200 text-red-700 text-sm mb-4\">");
                                        htmlResponse.append(
                                                        "<svg class=\"inline w-4 h-4 mr-2\" fill=\"currentColor\" viewBox=\"0 0 20 20\">");
                                        htmlResponse.append(
                                                        "<path fill-rule=\"evenodd\" d=\"M18 10a8 8 0 11-16 0 8 8 0 0116 0zm-7-4a1 1 0 11-2 0 1 1 0 012 0zM9 9a1 1 0 000 2v3a1 1 0 001 1h1a1 1 0 100-2v-3a1 1 0 00-1-1H9z\" clip-rule=\"evenodd\"></path>");
                                        htmlResponse.append("</svg>");
                                        htmlResponse.append(errorMessage);
                                        htmlResponse.append("</div>");

                                        // Form fields
                                        htmlResponse.append("<div class=\"space-y-4\">");
                                        htmlResponse.append("<div>");
                                        htmlResponse.append(
                                                        "<label for=\"email\" class=\"block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1\">Email address</label>");
                                        htmlResponse.append(
                                                        "<input id=\"email\" name=\"email\" type=\"email\" autocomplete=\"email\" required");
                                        htmlResponse.append(" value=\"").append(email != null ? email : "")
                                                        .append("\"");
                                        htmlResponse.append(
                                                        " class=\"w-full px-3 py-2 border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-700 text-gray-900 dark:text-gray-100 placeholder-gray-500 dark:placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent\"");
                                        htmlResponse.append(" placeholder=\"Enter your email\">");
                                        htmlResponse.append("</div>");

                                        htmlResponse.append("<div>");
                                        htmlResponse.append(
                                                        "<label for=\"password\" class=\"block text-sm font-medium text-gray-700 dark:text-gray-300 mb-1\">Password</label>");
                                        htmlResponse.append(
                                                        "<input id=\"password\" name=\"password\" type=\"password\" autocomplete=\"current-password\" required");
                                        htmlResponse.append(
                                                        " class=\"w-full px-3 py-2 border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-700 text-gray-900 dark:text-gray-100 placeholder-gray-500 dark:placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent\"");
                                        htmlResponse.append(" placeholder=\"Enter your password\">");
                                        htmlResponse.append("</div>");

                                        htmlResponse.append("<div class=\"flex items-center justify-between\">");
                                        htmlResponse.append("<div class=\"flex items-center\">");
                                        htmlResponse.append(
                                                        "<input id=\"rememberMe\" name=\"rememberMe\" type=\"checkbox\" class=\"h-4 w-4 text-blue-600 focus:ring-blue-500 border-gray-300\">");
                                        htmlResponse.append(
                                                        "<label for=\"rememberMe\" class=\"ml-2 block text-sm text-gray-900 dark:text-gray-100\">Remember me</label>");
                                        htmlResponse.append("</div>");
                                        htmlResponse.append("<div class=\"text-sm\">");
                                        htmlResponse.append(
                                                        "<a href=\"/auth/forgot-password\" class=\"font-medium text-blue-600 hover:text-blue-500 dark:text-blue-400 dark:hover:text-blue-300\">Forgot your password?</a>");
                                        htmlResponse.append("</div>");
                                        htmlResponse.append("</div>");
                                        htmlResponse.append("</div>");

                                        // Submit button
                                        htmlResponse.append("<div>");
                                        htmlResponse.append(
                                                        "<button type=\"submit\" class=\"group relative w-full flex justify-center py-2 px-4 border border-transparent text-sm font-medium text-white bg-blue-600 hover:bg-blue-700 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-blue-500 disabled:opacity-50 disabled:cursor-not-allowed transition-colors\">");
                                        htmlResponse.append(
                                                        "<span class=\"absolute left-0 inset-y-0 flex items-center pl-3\">");
                                        htmlResponse.append(
                                                        "<svg class=\"h-5 w-5 text-blue-500 group-hover:text-blue-400\" viewBox=\"0 0 20 20\" fill=\"currentColor\">");
                                        htmlResponse.append(
                                                        "<path fill-rule=\"evenodd\" d=\"M5 9V7a5 5 0 0110 0v2a2 2 0 012 2v5a2 2 0 01-2 2H5a2 2 0 01-2-2v-5a2 2 0 012-2zm8-2v2H7V7a3 3 0 016 0z\" clip-rule=\"evenodd\"></path>");
                                        htmlResponse.append("</svg>");
                                        htmlResponse.append("</span>");
                                        htmlResponse.append(
                                                        "<span id=\"login-spinner\" class=\"htmx-indicator absolute inset-0 flex items-center justify-center\">");
                                        htmlResponse.append(
                                                        "<svg class=\"animate-spin h-5 w-5 text-white\" xmlns=\"http://www.w3.org/2000/svg\" fill=\"none\" viewBox=\"0 0 24 24\">");
                                        htmlResponse.append(
                                                        "<circle class=\"opacity-25\" cx=\"12\" cy=\"12\" r=\"10\" stroke=\"currentColor\" stroke-width=\"4\"></circle>");
                                        htmlResponse.append(
                                                        "<path class=\"opacity-75\" fill=\"currentColor\" d=\"M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z\"></path>");
                                        htmlResponse.append("</svg>");
                                        htmlResponse.append("</span>");
                                        htmlResponse.append("<span class=\"htmx-indicator:hidden\">Sign in</span>");
                                        htmlResponse.append("</button>");
                                        htmlResponse.append("</div>");

                                        htmlResponse.append("</form>");
                                        htmlResponse.append("</div>");

                                        response.getWriter().write(htmlResponse.toString());
                                } else {
                                        // Standard redirect for non-HTMX requests
                                        String encodedMessage = URLEncoder.encode(errorMessage, StandardCharsets.UTF_8);
                                        getRedirectStrategy().sendRedirect(request, response,
                                                        "/auth/login?error=true&message=" + encodedMessage);
                                }
                        }
                };
        }

        @Bean
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                http
                                .authorizeHttpRequests(authz -> authz
                                                // Public endpoints
                                                .requestMatchers("/", "/home", "/about", "/contact", "/privacy",
                                                                "/help", "/pricing")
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

                                                // Development endpoints (send real e-mails, so admins only)
                                                .requestMatchers("/dev/**").hasRole("ADMIN")

                                                // API endpoints
                                                .requestMatchers("/api/public/**").permitAll()

                                                // Webhook endpoints (need to be public for external services)
                                                .requestMatchers("/webhook/**").permitAll()

                                                // Protected endpoints
                                                .requestMatchers("/dashboard/**", "/profile/**", "/api/user/**",
                                                                "/api/v1/**", "/subscription/**")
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
                                .csrf(csrf -> csrf.disable())
                                .headers(headers -> headers
                                                .frameOptions(Customizer.withDefaults())
                                                .contentTypeOptions(Customizer.withDefaults())
                                                .httpStrictTransportSecurity(hstsConfig -> hstsConfig
                                                                .maxAgeInSeconds(31536000)
                                                                .includeSubDomains(true)));

                return http.build();
        }
}