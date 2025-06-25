# Reality Scraper - Development Guide

## Quality of Life Improvements

### 1. User Authentication Changes

**Fixed**: Users can now log in without email verification, but scraping jobs require email verification.

- ✅ Users can sign up and log in immediately
- ✅ Users can set preferences without email verification  
- ✅ Scraping jobs only start after email verification
- ✅ Clear messaging about email verification requirements

### 2. API Documentation (Swagger/OpenAPI)

**Added**: Auto-generated API documentation with interactive testing.

**Access the API docs:**
- **Swagger UI**: http://localhost:10583/swagger-ui.html
- **OpenAPI JSON**: http://localhost:10583/api-docs
- **Dev Portal**: http://localhost:10583/dev/docs (only in dev profile)

**Available API endpoints:**
- `GET /api/v1/apartments` - Get user's apartments
- `GET /api/v1/apartments/district/{district}` - Filter by district
- `GET /api/v1/apartments/flat-type/{flatType}` - Filter by flat type  
- `GET /api/v1/apartments/price-range` - Filter by price range
- `GET /api/v1/apartments/statistics` - Get apartment statistics
- `GET /api/v1/user/profile` - Get user profile

### 3. Testing Infrastructure

**Added**: Comprehensive test suite for critical components.

**Test Categories:**
- **Scraper Tests**: `SrealityScraperTest` - Unit tests for URL building and parameter validation
- **Scraper Integration**: `SrealityScraperIntegrationTest` - WireMock-based integration tests
- **Email Tests**: `EmailServiceSimpleTest` - Basic email service validation

**Running Tests:**
```bash
# Run all tests
./mvnw test

# Run specific test class
./mvnw test -Dtest=SrealityScraperTest

# Run with test profile
./mvnw test -Dspring.profiles.active=test
```

### 4. Email Testing

**Added**: Email service testing infrastructure with GreenMail.

**Features:**
- Test email configuration without real SMTP
- Validate email content and recipients
- Test verification and notification emails

### 5. Scraping Configuration Updates

**Changed**: Default scraping interval from 6 hours to 1 hour.

**Configuration:**
```properties
app.scraping.default-interval-hours=1
app.scraping.max-concurrent-jobs=5
app.scraping.request-delay-ms=2000
```

## Development Workflow

### 1. Testing Scraping

```bash
# Run scraper unit tests
./mvnw test -Dtest=SrealityScraperTest

# Run scraper integration tests (with WireMock)
./mvnw test -Dtest=SrealityScraperIntegrationTest
```

### 2. Testing APIs

1. Start the application in dev mode
2. Navigate to http://localhost:10583/swagger-ui.html
3. Authenticate by logging into the web interface first
4. Test API endpoints interactively

### 3. Email Testing

```bash
# Run email tests
./mvnw test -Dtest=EmailServiceSimpleTest

# For integration email testing, use GreenMail setup in EmailServiceTest
```

## Dependencies Added

```xml
<!-- SpringDoc OpenAPI for Swagger -->
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.6.0</version>
</dependency>

<!-- WireMock for HTTP service testing -->
<dependency>
    <groupId>com.github.tomakehurst</groupId>
    <artifactId>wiremock-jre8</artifactId>
    <scope>test</scope>
</dependency>

<!-- GreenMail for email testing -->
<dependency>
    <groupId>com.icegreen</groupId>
    <artifactId>greenmail-junit5</artifactId>
    <scope>test</scope>
</dependency>

<!-- Testcontainers for integration testing -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
```

## Configuration

### API Documentation
```properties
springdoc.api-docs.enabled=true
springdoc.swagger-ui.enabled=true
springdoc.swagger-ui.path=/swagger-ui.html
springdoc.api-docs.path=/api-docs
```

### Security Configuration
- Swagger UI endpoints are publicly accessible
- API endpoints require authentication
- Dev endpoints only available in dev profile

## Next Steps

1. **Add more scraper modules**: Create similar test suites for other real estate sites
2. **Enhanced email testing**: Add comprehensive email content validation
3. **API rate limiting**: Implement rate limiting for API endpoints
4. **Integration tests**: Add end-to-end tests with Testcontainers
5. **Performance testing**: Add load tests for scraping operations 