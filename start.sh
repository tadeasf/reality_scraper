#!/bin/bash

# Get the latest JAR file in the directory
JAR_FILE=$(ls -t reality-scraper-*.jar | head -1)

if [ -z "$JAR_FILE" ]; then
  echo "Error: No JAR file found"
  exit 1
fi

echo "Using JAR file: $JAR_FILE"

# Set environment variable for docker-compose
export jar_name=$JAR_FILE

# Stop existing containers
echo "Stopping existing containers..."
docker compose down

# Start containers
echo "Starting containers with the latest JAR..."
docker compose up -d

echo "Deployment completed successfully!" 