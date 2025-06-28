package com.tadeasfort.reality_scraper.service;

import com.tadeasfort.reality_scraper.dto.RegistrationDto;
import com.tadeasfort.reality_scraper.model.Token;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.repository.TokenRepository;
import com.tadeasfort.reality_scraper.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.token.expiration-hours}")
    private int tokenExpirationHours;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmailAndEnabled(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
    }

    @Transactional
    public User registerUser(RegistrationDto registrationDto) {
        if (userRepository.existsByEmail(registrationDto.getEmail().toLowerCase().trim())) {
            throw new RuntimeException("Email address is already registered");
        }

        if (!registrationDto.isPasswordMatching()) {
            throw new RuntimeException("Passwords do not match");
        }

        // Create user
        User user = new User();
        String email = registrationDto.getEmail().toLowerCase().trim();
        user.setEmail(email);
        user.setFirstName(registrationDto.getFirstName().trim());
        user.setLastName(registrationDto.getLastName().trim());
        user.setPassword(passwordEncoder.encode(registrationDto.getPassword()));

        // Check if this is a test user (email matches pattern
        // test_{number}@example.com)
        boolean isTestUser = email.matches("test_\\d+@example\\.com");
        user.setEmailVerified(isTestUser); // Test users are auto-verified
        user.setEnabled(true);
        user.setRole(User.Role.USER);

        // Save user first
        User savedUser = userRepository.save(user);

        // Try to send verification email - skip for test users
        if (!isTestUser) {
            try {
                String verificationToken = generateVerificationToken(savedUser);
                emailService.sendVerificationEmail(savedUser.getEmail(), savedUser.getFirstName(), verificationToken);
                log.info("User registered successfully: {}", savedUser.getEmail());
            } catch (Exception emailException) {
                log.error("Failed to send verification email for user: {}, rolling back user creation",
                        savedUser.getEmail(), emailException);

                // Clean up in proper order to avoid referential integrity issues
                try {
                    // First delete any tokens that might have been created
                    tokenRepository.deleteByUserAndType(savedUser, Token.TokenType.EMAIL_VERIFICATION);
                    // Then delete the user
                    userRepository.delete(savedUser);
                } catch (Exception cleanupException) {
                    log.error("Error during cleanup after email failure", cleanupException);
                }

                throw new RuntimeException(
                        "Registration failed: Unable to send verification email. Please try again or contact support if the problem persists.");
            }
        } else {
            log.info("Test user registered successfully (auto-verified): {}", savedUser.getEmail());
        }

        return savedUser;
    }

    @Transactional
    public boolean verifyEmail(String token) {
        Optional<Token> tokenOpt = tokenRepository.findValidToken(token, Token.TokenType.EMAIL_VERIFICATION,
                LocalDateTime.now());

        if (tokenOpt.isEmpty()) {
            log.warn("Invalid or expired verification token: {}", token);
            return false;
        }

        Token verificationToken = tokenOpt.get();
        User user = verificationToken.getUser();

        user.setEmailVerified(true);
        userRepository.save(user);

        verificationToken.markAsUsed();
        tokenRepository.save(verificationToken);

        // Send welcome email
        emailService.sendWelcomeEmail(user.getEmail(), user.getFirstName());

        // Publish event for email verification
        eventPublisher.publishEvent(new UserEmailVerifiedEvent(this, user.getId()));

        log.info("Email verified for user: {}", user.getEmail());
        return true;
    }

    @Transactional
    public void initiatePasswordReset(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email.toLowerCase().trim());

        if (userOpt.isEmpty()) {
            log.warn("Password reset requested for non-existent email: {}", email);
            // Don't reveal that email doesn't exist
            return;
        }

        User user = userOpt.get();

        // Delete any existing password reset tokens
        tokenRepository.deleteByUserAndType(user, Token.TokenType.PASSWORD_RESET);

        // Generate new token
        String resetToken = generatePasswordResetToken(user);
        emailService.sendPasswordResetEmail(user.getEmail(), user.getFirstName(), resetToken);

        log.info("Password reset initiated for user: {}", user.getEmail());
    }

    @Transactional
    public boolean resetPassword(String token, String newPassword) {
        Optional<Token> tokenOpt = tokenRepository.findValidToken(token, Token.TokenType.PASSWORD_RESET,
                LocalDateTime.now());

        if (tokenOpt.isEmpty()) {
            log.warn("Invalid or expired password reset token: {}", token);
            return false;
        }

        Token resetToken = tokenOpt.get();
        User user = resetToken.getUser();

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        resetToken.markAsUsed();
        tokenRepository.save(resetToken);

        log.info("Password reset completed for user: {}", user.getEmail());
        return true;
    }

    @Transactional
    public void updateUserPreferences(User user, Set<User.FlatType> flatTypes, Set<User.PragueDistrict> districts,
            Integer minPrice, Integer maxPrice, boolean notificationsEnabled, Set<String> additionalEmails) {
        user.setPreferredFlatTypes(flatTypes);
        user.setPreferredDistricts(districts);
        user.setMinPrice(minPrice);
        user.setMaxPrice(maxPrice);
        user.setNotificationsEnabled(notificationsEnabled);

        // Clean and validate additional emails
        if (additionalEmails != null) {
            Set<String> cleanedEmails = additionalEmails.stream()
                    .filter(email -> email != null && !email.trim().isEmpty())
                    .map(String::trim)
                    .map(String::toLowerCase)
                    .collect(java.util.stream.Collectors.toSet());
            user.setAdditionalEmails(cleanedEmails);
        } else {
            user.setAdditionalEmails(new java.util.HashSet<>());
        }

        userRepository.save(user);

        log.info("Preferences updated for user: {}", user.getEmail());
    }

    @Transactional
    public void updateUserPreferencesAdvanced(User user,
            Set<User.FlatType> flatTypes,
            Set<User.PragueDistrict> districts,
            Integer minPrice,
            Integer maxPrice,
            boolean notificationsEnabled,
            Set<String> additionalEmails,
            // Amenity preferences
            Boolean requiresElevator,
            Boolean requiresParking,
            Boolean requiresCellar,
            Boolean requiresBalcony,
            Boolean requiresTerrace,
            Boolean requiresGarden,
            Boolean requiresFurnished,
            // Building preferences
            Set<String> preferredBuildingTypes,
            Set<String> preferredBuildingConditions,
            Integer minYearBuilt,
            Integer maxYearBuilt,
            // Floor preferences
            Integer minFloor,
            Integer maxFloor,
            // Financial preferences
            Integer maxUtilityFees,
            Integer maxSecurityDeposit,
            // Energy efficiency preferences
            Set<String> preferredEnergyClasses) {

        // Set basic preferences
        user.setPreferredFlatTypes(flatTypes);
        user.setPreferredDistricts(districts);
        user.setMinPrice(minPrice);
        user.setMaxPrice(maxPrice);
        user.setNotificationsEnabled(notificationsEnabled);

        // Set amenity preferences
        user.setRequiresElevator(requiresElevator);
        user.setRequiresParking(requiresParking);
        user.setRequiresCellar(requiresCellar);
        user.setRequiresBalcony(requiresBalcony);
        user.setRequiresTerrace(requiresTerrace);
        user.setRequiresGarden(requiresGarden);
        user.setRequiresFurnished(requiresFurnished);

        // Set building preferences
        user.setPreferredBuildingTypes(
                preferredBuildingTypes != null ? preferredBuildingTypes : new java.util.HashSet<>());
        user.setPreferredBuildingConditions(
                preferredBuildingConditions != null ? preferredBuildingConditions : new java.util.HashSet<>());
        user.setMinYearBuilt(minYearBuilt);
        user.setMaxYearBuilt(maxYearBuilt);

        // Set floor preferences
        user.setMinFloor(minFloor);
        user.setMaxFloor(maxFloor);

        // Set financial preferences
        user.setMaxUtilityFees(maxUtilityFees);
        user.setMaxSecurityDeposit(maxSecurityDeposit);

        // Set energy efficiency preferences
        user.setPreferredEnergyClasses(
                preferredEnergyClasses != null ? preferredEnergyClasses : new java.util.HashSet<>());

        // Clean and validate additional emails
        if (additionalEmails != null) {
            Set<String> cleanedEmails = additionalEmails.stream()
                    .filter(email -> email != null && !email.trim().isEmpty())
                    .map(String::trim)
                    .map(String::toLowerCase)
                    .collect(java.util.stream.Collectors.toSet());
            user.setAdditionalEmails(cleanedEmails);
        } else {
            user.setAdditionalEmails(new java.util.HashSet<>());
        }

        userRepository.save(user);

        log.info(
                "Advanced preferences updated for user: {} (amenities: {}, building: {}, floor: {}, financial: {}, energy: {})",
                user.getEmail(),
                user.hasAmenityRequirements(),
                user.hasBuildingRequirements(),
                user.hasFloorRequirements(),
                user.hasFinancialRequirements(),
                user.hasEnergyRequirements());
    }

    @Transactional
    public void updateUserProfile(User user, String firstName, String lastName, String email) {
        boolean emailChanged = !user.getEmail().equals(email.toLowerCase().trim());

        user.setFirstName(firstName.trim());
        user.setLastName(lastName.trim());

        if (emailChanged) {
            if (userRepository.existsByEmail(email)) {
                throw new RuntimeException("Email already exists");
            }
            user.setEmail(email.toLowerCase().trim());
            user.setEmailVerified(false);

            // Generate new verification token
            String verificationToken = generateVerificationToken(user);
            emailService.sendVerificationEmail(user.getEmail(), user.getFirstName(), verificationToken);
        }

        userRepository.save(user);
        log.info("Profile updated for user: {}", user.getEmail());
    }

    @Transactional
    public void changePassword(User user, String currentPassword, String newPassword) {
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new RuntimeException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        log.info("Password changed for user: {}", user.getEmail());
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email.toLowerCase().trim());
    }

    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }

    public Optional<User> findByIdWithPreferences(Long id) {
        return userRepository.findByIdWithPreferences(id);
    }

    public Optional<User> findByIdWithPreferencesAndEmails(Long id) {
        return userRepository.findByIdWithPreferencesAndEmails(id);
    }

    public boolean isUserUnverified(String email) {
        // Test users should not be considered unverified
        if (isTestUser(email)) {
            return false;
        }

        return userRepository.findByEmail(email.toLowerCase().trim())
                .map(user -> !user.isEmailVerified())
                .orElse(false);
    }

    /**
     * Check if the given email belongs to a test user
     */
    public boolean isTestUser(String email) {
        if (email == null) {
            return false;
        }
        return email.matches("test_\\d+@example\\.com");
    }

    /**
     * Delete all test users from the database
     */
    @Transactional
    public int deleteAllTestUsers() {
        log.info("Deleting all test users from database");

        // First, find all test users
        List<User> testUsers = userRepository.findTestUsers();
        log.info("Found {} test users to delete", testUsers.size());

        if (testUsers.isEmpty()) {
            return 0;
        }

        // Delete related records first to avoid foreign key constraint violations
        for (User testUser : testUsers) {
            // Delete tokens for this user
            tokenRepository.deleteByUser(testUser);
            log.debug("Deleted tokens for test user: {}", testUser.getEmail());
        }

        // Delete apartment notifications for test users
        userRepository.deleteTestUserNotifications();
        log.debug("Deleted apartment notifications for test users");

        // Now delete the users (this will cascade delete the collection tables)
        int deletedCount = userRepository.deleteTestUsers();
        log.info("Deleted {} test users", deletedCount);
        return deletedCount;
    }

    private String generateVerificationToken(User user) {
        // Delete any existing verification tokens
        tokenRepository.deleteByUserAndType(user, Token.TokenType.EMAIL_VERIFICATION);

        String tokenValue = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(tokenExpirationHours);

        Token token = new Token(tokenValue, Token.TokenType.EMAIL_VERIFICATION, user, expiresAt);
        tokenRepository.save(token);

        return tokenValue;
    }

    private String generatePasswordResetToken(User user) {
        String tokenValue = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(tokenExpirationHours);

        Token token = new Token(tokenValue, Token.TokenType.PASSWORD_RESET, user, expiresAt);
        tokenRepository.save(token);

        return tokenValue;
    }

    @Transactional
    public void resendVerificationEmail(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email.toLowerCase().trim());

        if (userOpt.isEmpty()) {
            throw new RuntimeException("User not found");
        }

        User user = userOpt.get();

        if (user.isEmailVerified()) {
            throw new RuntimeException("Email is already verified");
        }

        String verificationToken = generateVerificationToken(user);
        emailService.sendVerificationEmail(user.getEmail(), user.getFirstName(), verificationToken);

        log.info("Verification email resent to: {}", user.getEmail());
    }

    /**
     * Find all users who have preferences set and are eligible for auto-scraping
     */
    @Transactional(readOnly = true)
    public List<User> findUsersWithPreferences() {
        return userRepository.findAllWithPreferencesAndEmails().stream()
                .filter(user -> (user.getPreferredFlatTypes() != null && !user.getPreferredFlatTypes().isEmpty()) ||
                        (user.getPreferredDistricts() != null && !user.getPreferredDistricts().isEmpty()))
                .toList();
    }
}