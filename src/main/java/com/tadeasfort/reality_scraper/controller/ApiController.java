package com.tadeasfort.reality_scraper.controller;

import com.tadeasfort.reality_scraper.model.Apartment;
import com.tadeasfort.reality_scraper.model.User;
import com.tadeasfort.reality_scraper.service.ApartmentService;
import com.tadeasfort.reality_scraper.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Najdi Byt API", description = "API endpoints for apartment search and user management")
public class ApiController {

        private final ApartmentService apartmentService;
        private final UserService userService;

        @Operation(summary = "Get apartments matching user preferences", description = "Returns paginated list of apartments that match the authenticated user's preferences")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved apartments"),
                        @ApiResponse(responseCode = "401", description = "User not authenticated"),
                        @ApiResponse(responseCode = "403", description = "Access denied")
        })
        @SecurityRequirement(name = "session")
        @GetMapping("/apartments")
        public ResponseEntity<Page<Apartment>> getUserApartments(
                        @AuthenticationPrincipal User user,
                        @Parameter(description = "Page number (0-based)", example = "0") @RequestParam(defaultValue = "0") int page,
                        @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

                Pageable pageable = PageRequest.of(page, size);
                Page<Apartment> apartments = apartmentService.findApartmentsByUserPreferences(user, pageable);
                return ResponseEntity.ok(apartments);
        }

        @Operation(summary = "Get apartments by district", description = "Returns apartments filtered by Prague district")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved apartments"),
                        @ApiResponse(responseCode = "400", description = "Invalid district parameter")
        })
        @GetMapping("/apartments/district/{district}")
        public ResponseEntity<Page<Apartment>> getApartmentsByDistrict(
                        @Parameter(description = "Prague district", example = "PRAGUE_1") @PathVariable User.PragueDistrict district,
                        @Parameter(description = "Page number (0-based)", example = "0") @RequestParam(defaultValue = "0") int page,
                        @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

                Pageable pageable = PageRequest.of(page, size);
                Page<Apartment> apartments = apartmentService.findByDistrict(district, pageable);
                return ResponseEntity.ok(apartments);
        }

        @Operation(summary = "Get apartments by flat type", description = "Returns apartments filtered by flat type (1+kk, 2+1, etc.)")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved apartments"),
                        @ApiResponse(responseCode = "400", description = "Invalid flat type parameter")
        })
        @GetMapping("/apartments/flat-type/{flatType}")
        public ResponseEntity<Page<Apartment>> getApartmentsByFlatType(
                        @Parameter(description = "Flat type", example = "TWO_PLUS_KK") @PathVariable User.FlatType flatType,
                        @Parameter(description = "Page number (0-based)", example = "0") @RequestParam(defaultValue = "0") int page,
                        @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

                Pageable pageable = PageRequest.of(page, size);
                Page<Apartment> apartments = apartmentService.findByFlatType(flatType, pageable);
                return ResponseEntity.ok(apartments);
        }

        @Operation(summary = "Get apartments by price range", description = "Returns apartments within specified price range")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved apartments"),
                        @ApiResponse(responseCode = "400", description = "Invalid price parameters")
        })
        @GetMapping("/apartments/price-range")
        public ResponseEntity<Page<Apartment>> getApartmentsByPriceRange(
                        @Parameter(description = "Minimum price in CZK", example = "15000") @RequestParam BigDecimal minPrice,
                        @Parameter(description = "Maximum price in CZK", example = "30000") @RequestParam BigDecimal maxPrice,
                        @Parameter(description = "Page number (0-based)", example = "0") @RequestParam(defaultValue = "0") int page,
                        @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {

                Pageable pageable = PageRequest.of(page, size);
                Page<Apartment> apartments = apartmentService.findByPriceRange(minPrice, maxPrice, pageable);
                return ResponseEntity.ok(apartments);
        }

        @Operation(summary = "Get apartment statistics", description = "Returns statistical information about apartments in the system")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved statistics")
        })
        @GetMapping("/apartments/statistics")
        public ResponseEntity<ApartmentService.ApartmentStatistics> getApartmentStatistics() {
                ApartmentService.ApartmentStatistics stats = apartmentService.getApartmentStatistics();
                return ResponseEntity.ok(stats);
        }

        @Operation(summary = "Get apartments by source", description = "Returns statistics of active apartments grouped by source")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved source statistics")
        })
        @GetMapping("/apartments/by-source")
        public ResponseEntity<Iterable<ApartmentService.SourceStats>> getApartmentsBySource() {
                return ResponseEntity.ok(apartmentService.getActiveApartmentsBySource());
        }

        @Operation(summary = "Get user profile", description = "Returns the authenticated user's profile information")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully retrieved user profile"),
                        @ApiResponse(responseCode = "401", description = "User not authenticated")
        })
        @SecurityRequirement(name = "session")
        @GetMapping("/user/profile")
        public ResponseEntity<UserProfileDto> getUserProfile(@AuthenticationPrincipal User user) {
                UserProfileDto profile = new UserProfileDto(
                                user.getId(),
                                user.getEmail(),
                                user.getFirstName(),
                                user.getLastName(),
                                user.isEmailVerified(),
                                user.isNotificationsEnabled(),
                                user.getPreferredFlatTypes(),
                                user.getPreferredDistricts(),
                                user.getMinPrice(),
                                user.getMaxPrice());
                return ResponseEntity.ok(profile);
        }

        @Operation(summary = "Clean up test users", description = "Removes all test users (test_*@example.com) from the database. Used for testing purposes.")
        @ApiResponses(value = {
                        @ApiResponse(responseCode = "200", description = "Successfully cleaned up test users"),
                        @ApiResponse(responseCode = "500", description = "Failed to clean up test users")
        })
        @PostMapping("/test-users/cleanup")
        public ResponseEntity<TestUserCleanupResponse> cleanupTestUsers() {
                try {
                        int deletedCount = userService.deleteAllTestUsers();
                        return ResponseEntity.ok(new TestUserCleanupResponse(true, deletedCount,
                                        "Successfully deleted " + deletedCount + " test users"));
                } catch (Exception e) {
                        return ResponseEntity.status(500).body(new TestUserCleanupResponse(false, 0,
                                        "Failed to delete test users: " + e.getMessage()));
                }
        }

        // DTO for user profile response
        public record UserProfileDto(
                        Long id,
                        String email,
                        String firstName,
                        String lastName,
                        boolean emailVerified,
                        boolean notificationsEnabled,
                        java.util.Set<User.FlatType> preferredFlatTypes,
                        java.util.Set<User.PragueDistrict> preferredDistricts,
                        Integer minPrice,
                        Integer maxPrice) {
        }

        // DTO for test user cleanup response
        public record TestUserCleanupResponse(
                        boolean success,
                        int deletedCount,
                        String message) {
        }
}