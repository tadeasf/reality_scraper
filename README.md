# Reality Scraper

A Spring Boot web application for monitoring real estate listings from major Czech property websites, with automated scheduling, data analysis, and subscription capabilities.

## Core Features

- 🏠 **Property Monitoring**: Tracks 5 major Czech real estate websites (sReality, iDNES reality, eReality, byty.cz, and bezrealitky.cz)
- 📊 **Personalized Dashboard**: Filter and view apartments matching your preferences
- 📧 **Email Notifications**: Receive hourly alerts about new matching apartments
- 🌐 **Multilingual**: Full Czech and English language support
- 💳 **Subscription Model**: Free trial with premium features via Stripe payments
- 🔍 **Enhanced Data**: Comprehensive apartment details including contact information

## Technology Stack

[![Java 21](https://img.shields.io/badge/Java-21-blue.svg)](https://openjdk.java.net/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.3-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-latest-blue.svg)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-red.svg)](https://redis.io/)
[![Stripe](https://img.shields.io/badge/Stripe-Payments-6772e5.svg)](https://stripe.com/)
[![Thymeleaf](https://img.shields.io/badge/Thymeleaf-3-green.svg)](https://www.thymeleaf.org/)
[![HTMX](https://img.shields.io/badge/HTMX-Latest-blue.svg)](https://htmx.org/)

## Architecture

```mermaid
graph TD
    subgraph "User Interface"
        A["Web Browser<br/>(Thymeleaf/HTMX)"]
    end

    subgraph "Backend"
        B["Spring Boot Application<br/>(REST API & MVC)"]
        G["Quartz Scheduler<br/>(Background Jobs)"]
    end

    subgraph "Data & Caching"
        C["PostgreSQL<br/>(Application Data)"]
        D["Redis<br/>(Session & Cache)"]
    end

    subgraph "External Services"
        F["Real Estate Websites<br/>(Web Scraping)"]
        H["SMTP Server<br/>(Email Notifications)"]
        S["Stripe<br/>(Payment Processing)"]
    end

    A -- "HTTPS/Web Requests" --> B
    B -- "Data Persistence" --> C
    B -- "Caching & Sessions" --> D
    B -- "HTTP Scraping" --> F
    B -- "Email Notifications" --> H
    B -- "Payment Processing" --> S
    G -- "Scheduled Tasks" --> B
```

## Documentation

Detailed documentation is available in the `docs/` directory:

- [Development Guide](docs/DEVELOPMENT.md) - Setup, quality improvements, and testing
- [Localization Implementation](docs/LOCALIZATION_IMPLEMENTATION.md) - Czech/English language support
- [Stripe Setup](docs/STRIPE_SETUP.md) - Subscription system configuration
- [Release Workflow](docs/RELEASE_WORKFLOW.md) - Automated versioning and deployment
- [Scraper Enhancements](docs/SCRAPER_ENHANCEMENTS.md) - Detailed data extraction capabilities

## Prerequisites

- Java 21 or higher
- Maven 3.6+ (or use included Maven wrapper)
- Docker and Docker Compose

## Quick Start

### 1. Clone the Repository

```bash
git clone <repository-url>
cd reality_scraper
```

### 2. Environment Configuration

Create a `.env` file in the project root:

```env
# Database Configuration
POSTGRES_DB=reality_scraper_db
POSTGRES_USER=reality_scraper_user
POSTGRES_PASSWORD=your_secure_password
POSTGRES_HOST=localhost
POSTGRES_PORT=10247

# Redis Configuration
REDIS_HOST=localhost
REDIS_PORT=10248

# Application Configuration
SERVER_PORT=10583
APP_BASE_URL=http://localhost:10583

# Email Configuration (Optional)
EMAIL_HOST=your-smtp-server.com
EMAIL_PORT=465
EMAIL_USERNAME=your-email@domain.com
EMAIL_PASSWORD=your-email-password
EMAIL_FROM=noreply@yourdomain.com

# Security & Session
SESSION_TIMEOUT=30m

# Scraping Configuration
SCRAPING_DEFAULT_INTERVAL=1
SCRAPING_MAX_CONCURRENT=5
SCRAPING_REQUEST_DELAY=2000

# Stripe Configuration
STRIPE_SECRET_KEY=sk_test_your_secret_key_here
STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret_here
STRIPE_MONTHLY_PRICE_ID=price_your_monthly_price_id
STRIPE_YEARLY_PRICE_ID=price_your_yearly_price_id

# Development
SPRING_PROFILES_ACTIVE=dev
LOG_LEVEL=INFO
```

### 3. Start Infrastructure Services

```bash
docker compose up -d
```

This will start:
- PostgreSQL database on port 10247
- Redis server on port 10248

### 4. Run the Application

#### Option A: Build and Run from Source

```bash
# Using Maven wrapper (recommended)
./mvnw clean install
./mvnw spring-boot:run

# Or using system Maven
mvn clean install
mvn spring-boot:run
```

#### Option B: Download from GitHub Releases

1. Go to the [Releases](https://github.com/your-username/reality_scraper/releases) page
2. Download the latest `reality_scraper-x.x.x.jar` file
3. Run the application:

```bash
java -jar reality_scraper-x.x.x.jar
```

### 5. Access the Application

- **Web Interface**: http://localhost:10583
- **API Documentation**: http://localhost:10583/swagger-ui.html
- **Health Check**: http://localhost:10583/actuator/health

## Business Model

The application offers a subscription-based service:
- **Free Trial**: 24 hours after email verification and preference setup
- **Monthly Subscription**: €20/month (~500 CZK)
- **Yearly Subscription**: €200/year (~5000 CZK, saves 2 months)

Premium features include:
- Hourly apartment monitoring
- Email notifications for new matches
- Complete dashboard access
- Enhanced apartment details

## Configuration

The application uses Spring Boot's configuration system with support for:

- Environment variables
- `.env` file (automatically loaded)
- `application.properties`
- Command line arguments

Key configuration areas:

- **Database**: PostgreSQL connection settings
- **Redis**: Caching and session storage
- **Email**: SMTP configuration for notifications
- **Scraping**: Job scheduling and request limits
- **Security**: Session timeouts and authentication
- **Stripe**: API keys and product IDs
- **Localization**: Language settings and message sources

## Development

### Running in Development Mode

```bash
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

Development features:
- Hot reload with Spring Boot DevTools
- Debug logging enabled
- H2 console available (if configured)
- OpenAPI documentation accessible

### Building for Production

```bash
./mvnw clean package -Pproduction
```

### Testing

```bash
# Run all tests
./mvnw test

# Run with coverage
./mvnw test jacoco:report

# Run specific scraper tests
./mvnw test -Dtest=SrealityScraperTest
```

## API Documentation

The application includes comprehensive API documentation via Swagger/OpenAPI:

- **Swagger UI**: `/swagger-ui.html`
- **API Docs**: `/api-docs`
- **Dev Portal**: `/dev/docs` (only in dev profile)

## Monitoring

Health checks and metrics are available through Spring Boot Actuator:

- **Health**: `/actuator/health`
- **Info**: `/actuator/info`

## Troubleshooting

### Common Issues

1. **Database Connection Failed**
   - Ensure PostgreSQL is running: `docker compose ps`
   - Check connection settings in `.env` file

2. **Redis Connection Issues**
   - Verify Redis is accessible: `docker compose logs redis`
   - Check Redis port configuration

3. **Port Already in Use**
   - Change `SERVER_PORT` in `.env` file
   - Check for conflicting services: `netstat -tulpn | grep :10583`

4. **Stripe Webhook Failures**
   - Verify webhook secret matches
   - Check Stripe logs in dashboard
   - Ensure HTTPS is enabled for production

### Logs

Application logs are available at:
- Console output during development
- Application-specific logs in `logs/` directory

## Support

For issues and questions, please check the application logs and ensure all prerequisites are met.
