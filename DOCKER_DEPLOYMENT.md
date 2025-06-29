# Docker Deployment Guide for Reality Scraper

This guide explains how to deploy the Reality Scraper application using Docker and Docker Compose.

## Prerequisites

- Docker and Docker Compose installed on your server
- Git to clone the repository (or download the source code directly)

## Deployment Steps

### 1. Clone the Repository

```bash
git clone <your-repository-url>
cd reality_scraper
```

### 2. Configure Environment Variables

Create a `.env` file in the root directory with your configuration:

```bash
# Database
POSTGRES_DB=reality_scraper_db
POSTGRES_USER=reality_scraper_user
POSTGRES_PASSWORD=your_secure_password

# Redis
REDIS_PORT=10248

# Application
SERVER_PORT=10583
SPRING_PROFILES_ACTIVE=prod
APP_BASE_URL=https://your-domain.com

# Email Configuration
EMAIL_HOST=your-smtp-server.com
EMAIL_PORT=465
EMAIL_USERNAME=your-email@example.com
EMAIL_PASSWORD=your_email_password
EMAIL_FROM=noreply@your-domain.com

# Security
COOKIE_SECURE=true
REQUIRE_SSL=true
SSL_ENABLED=true
COOKIE_DOMAIN=your-domain.com

# Stripe (if using)
STRIPE_SECRET_KEY=sk_live_your_stripe_key
STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret
STRIPE_MONTHLY_PRICE_ID=price_monthly_id
STRIPE_YEARLY_PRICE_ID=price_yearly_id

# Scraping Configuration
SCRAPING_DEFAULT_INTERVAL=1
SCRAPING_MAX_CONCURRENT=100
SCRAPING_REQUEST_DELAY=2000

# Logging Configuration (optional)
LOG_FILE_PATH=/app/logs/reality_scraper.log
```

Adjust the values according to your environment.

### 3. Build and Start the Application

```bash
docker compose up -d
```

This command builds the application image and starts all services defined in the compose.yaml file in detached mode.

### 4. Verify Deployment

Check if all containers are running:

```bash
docker compose ps
```

You should see three containers running: app, postgres, and redis.

### 5. Access the Application

Access your application at:
- http://localhost:10583 (if running locally)
- https://your-domain.com (if deployed to a server with proper DNS configuration)

### 6. View Logs

Application logs are stored in the container and persisted through a Docker volume:

```bash
# View logs for all services
docker compose logs

# View logs for a specific service
docker compose logs app
docker compose logs postgres
docker compose logs redis

# Follow logs in real-time
docker compose logs -f app

# Access application-specific logs
docker compose exec app cat /app/logs/reality_scraper.log
docker compose exec app cat /app/logs/scraping-jobs.log
```

### 7. Stopping the Application

```bash
docker compose down
```

To remove all data volumes as well:

```bash
docker compose down -v
```

### 8. Updating the Application

To update the application with a new version:

```bash
git pull
docker compose down
docker compose up -d --build
```

## Production Considerations

1. **SSL/TLS**: For production, configure SSL/TLS either through a reverse proxy like Nginx or by enabling Spring Boot's built-in SSL support.

2. **Backups**: Set up regular backups of the PostgreSQL database:

   ```bash
   docker compose exec postgres pg_dump -U reality_scraper_user reality_scraper_db > backup_$(date +%Y%m%d).sql
   ```

3. **Monitoring**: Consider adding monitoring solutions like Prometheus and Grafana.

4. **Memory Settings**: Adjust Java memory settings by adding environment variables to the app service:

   ```yaml
   environment:
     - 'JAVA_OPTS=-Xms512m -Xmx1024m'
   ```

5. **Security**: Ensure all passwords and sensitive data are stored securely and not committed to version control.

6. **Logging**: The application is configured to write logs to `/app/logs/` inside the container, which is mounted as a Docker volume. You can customize the log path by setting the `LOG_FILE_PATH` environment variable.

## Troubleshooting

1. **Database Connection Issues**:
   - Check if the PostgreSQL container is running
   - Verify database credentials in the .env file
   - Check network connectivity between containers

2. **Application Startup Issues**:
   - View application logs: `docker compose logs app`
   - Check if all required environment variables are set

3. **Redis Connection Issues**:
   - Check if the Redis container is running
   - Verify Redis connection settings in application.properties

4. **Permission Issues**:
   - If you're experiencing permission issues with logs, you can run:
     ```bash
     docker compose exec app sh -c "mkdir -p /app/logs && chmod 777 /app/logs"
     ```
   - This is a temporary fix; for a permanent solution, rebuild the container 