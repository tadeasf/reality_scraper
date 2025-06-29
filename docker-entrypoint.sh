#!/bin/sh
set -e

# Create logs directory if it doesn't exist
mkdir -p /app/logs

# Ensure proper permissions
if [ "$(id -u)" = "0" ]; then
  # If running as root (during build), set ownership to spring user
  chown -R spring:spring /app/logs
fi

# Execute the main command
exec "$@" 