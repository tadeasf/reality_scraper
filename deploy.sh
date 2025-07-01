#!/bin/bash
# Deployment script for Reality Scraper

set -e

echo "Starting deployment process..."

# Check if .env file exists
if [ ! -f .env ]; then
  echo "Error: .env file not found. Please create it from env.txt template."
  exit 1
fi

# Pull the latest changes
echo "Pulling latest changes from git repository..."
git pull

# Backup the database (optional)
echo "Creating database backup..."
BACKUP_FILE="db_backup_$(date +%Y%m%d_%H%M%S).sql"
docker compose exec postgres pg_dump -U reality_scraper_user -d reality_scraper_db > "backups/$BACKUP_FILE"
echo "Database backup created: backups/$BACKUP_FILE"

# Stop the containers
echo "Stopping containers..."
docker compose down

# Rebuild and start the containers
echo "Building and starting containers..."
docker compose up -d --build

# Wait for the application to start
echo "Waiting for the application to start..."
sleep 30

# Check if the application is running
echo "Checking application health..."
if curl -s http://localhost:10583/actuator/health | grep -q "UP"; then
  echo "Deployment successful! Application is running."
else
  echo "Warning: Application might not be fully started. Please check the logs."
  echo "You can check the logs with: docker compose logs -f app"
fi

echo "Deployment completed." 