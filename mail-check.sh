#!/bin/sh
# Script to check mail server connectivity and update /etc/hosts if needed

MAIL_HOST=${EMAIL_HOST:-mail.tadeasfort.com}
MAIL_PORT=${EMAIL_PORT:-465}

echo "Checking mail server connectivity to $MAIL_HOST:$MAIL_PORT..."

# Try to resolve the hostname
if nslookup $MAIL_HOST > /dev/null 2>&1; then
  echo "DNS resolution successful for $MAIL_HOST"
  
  # Test connectivity
  if nc -z -w5 $MAIL_HOST $MAIL_PORT > /dev/null 2>&1; then
    echo "Connection to $MAIL_HOST:$MAIL_PORT successful"
    exit 0
  else
    echo "Warning: Could not connect to $MAIL_HOST:$MAIL_PORT"
  fi
else
  echo "Warning: DNS resolution failed for $MAIL_HOST"
fi

echo "Mail server connectivity check completed with warnings"
exit 0 