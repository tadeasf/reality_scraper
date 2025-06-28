# Reality Scraper Stress Testing

This document describes how to set up and run stress tests for the Reality Scraper application to evaluate its performance under concurrent user load.

## Overview

The stress testing solution includes:

1. **Backend modifications** to support test users (`test_{number}@example.com`)
2. **Python Playwright scripts** for concurrent user simulation
3. **Automated workflow** that tests the complete user journey

## Test User Features

Test users (emails matching `test_{number}@example.com`) have special handling:

- ✅ **Auto-verified email** - No email verification required
- ✅ **Auto-start scraping** - Scraping jobs start immediately after setting preferences
- ✅ **Receive notifications** - Can receive apartment notifications without email verification
- ✅ **Bypass verification checks** - Can access all features without email confirmation

## Setup Instructions

### 1. Install Python Dependencies

```bash
# Create virtual environment (recommended)
python -m venv stress_test_env
source stress_test_env/bin/activate  # On Windows: stress_test_env\Scripts\activate

# Install dependencies
pip install -r stress_test_requirements.txt

# Install Playwright browsers
playwright install chromium
```

### 2. Prepare the Application

Make sure your Reality Scraper application is running:

```bash
# Start the application (default port 8080)
./mvnw spring-boot:run

# Or if using Docker
docker-compose up
```

### 3. Backend Changes

The following backend modifications have been made to support test users:

- `UserService.java` - Auto-verifies test users during registration
- `UserScrapingJob.java` - Allows test users to run scraping jobs without email verification
- `ScrapingJobService.java` - Auto-starts scraping jobs for test users
- `ScrapingController.java` - Bypasses email verification checks for test users
- `DashboardController.java` - Allows test users to auto-start scraping

## Running Stress Tests

### Simple Stress Test (Recommended)

The simple stress test focuses on core functionality and is easier to debug:

```bash
# Basic test with 10 users
python simple_stress_test.py

# Custom configuration
python simple_stress_test.py --users 20 --concurrent 5 --url http://localhost:8080

# Show browsers for debugging
python simple_stress_test.py --users 3 --visible
```

**Options:**
- `--users, -u`: Number of users to simulate (default: 10)
- `--concurrent, -c`: Maximum concurrent browsers (default: 5)
- `--url, -l`: Base URL of the application (default: http://localhost:8080)
- `--visible, -v`: Show browsers instead of headless mode

### Advanced Stress Test (Full Features)

The advanced stress test includes more features like detailed metrics and reporting:

```bash
# Basic test
python stress_test.py --users 10 --ramp-up 5

# Advanced configuration
python stress_test.py \
  --users 50 \
  --ramp-up 10 \
  --base-url http://localhost:8080 \
  --max-browsers 10 \
  --output results.json \
  --verbose

# Large scale test
python stress_test.py --users 100 --ramp-up 30 --max-browsers 20
```

**Options:**
- `--users, -u`: Number of concurrent users (default: 10)
- `--ramp-up, -r`: Ramp-up duration in seconds (default: 5)
- `--base-url, -b`: Application URL (default: http://localhost:8080)
- `--headless/--no-headless`: Browser mode (default: headless)
- `--max-browsers, -m`: Maximum concurrent browsers (default: 10)
- `--timeout, -t`: Page timeout in milliseconds (default: 30000)
- `--output, -o`: Save detailed report to JSON file
- `--verbose, -v`: Enable verbose logging

## Test Workflow

Each simulated user follows this workflow:

1. **Registration** (`test_{id}@example.com`)
   - Navigate to registration page
   - Fill form with test data
   - Submit registration
   - Auto-verification for test users

2. **Login**
   - Redirected to login page
   - Enter credentials
   - Authenticate successfully

3. **Set Preferences**
   - Navigate to preferences page
   - Select apartment types (3+kk, 4+kk, etc.)
   - Select Prague districts (1, 2, 3)
   - Set price range and amenities
   - Save preferences

4. **Verify Scraping**
   - Navigate to scraping dashboard
   - Verify auto-start of scraping job
   - Check job status

## Performance Targets

### Recommended Limits

- **Small test**: 10-20 users, 5 concurrent browsers
- **Medium test**: 20-50 users, 10 concurrent browsers  
- **Large test**: 50-100 users, 20 concurrent browsers

### Success Criteria

- **Success rate**: > 90% of users complete successfully
- **Response time**: Average < 30 seconds per user workflow
- **No critical errors**: Database, memory, or connection issues

## Monitoring During Tests

### Application Metrics

Monitor these during stress tests:

```bash
# CPU and memory usage
top -p $(pgrep java)

# Database connections
# Check your database monitoring tools

# Application logs
tail -f logs/application.log

# Check for errors
grep ERROR logs/application.log
```

### System Resources

```bash
# Overall system load
htop

# Memory usage
free -h

# Disk I/O
iostat -x 1

# Network connections
netstat -an | grep :8080 | wc -l
```

## Troubleshooting

### Common Issues

1. **Browser timeout errors**
   - Increase `--timeout` value
   - Reduce concurrent browsers with `--concurrent`

2. **Memory issues**
   - Reduce number of concurrent browsers
   - Increase JVM heap size: `-Xmx4g`

3. **Database connection errors**
   - Check database connection pool settings
   - Monitor database performance

4. **Port exhaustion**
   - Reduce concurrent users
   - Check system limits: `ulimit -n`

### Debug Mode

Run with visible browsers to debug issues:

```bash
python simple_stress_test.py --users 3 --visible
```

### Log Analysis

Check application logs for patterns:

```bash
# Test user registrations
grep "Test user registered" logs/application.log

# Scraping job creation
grep "Auto-created scraping job" logs/application.log

# Errors during test
grep "test_.*@example.com" logs/application.log | grep ERROR
```

## Cleanup

### Remove Test Users

Test users can be cleaned up from the database:

```sql
-- Remove test users and related data
DELETE FROM apartment_notifications WHERE user_id IN (
    SELECT id FROM users WHERE email LIKE 'test_%@example.com'
);

DELETE FROM tokens WHERE user_id IN (
    SELECT id FROM users WHERE email LIKE 'test_%@example.com'
);

DELETE FROM users WHERE email LIKE 'test_%@example.com';
```

### Stop Running Jobs

```bash
# Check for running scraping jobs
curl http://localhost:8080/api/admin/jobs

# Stop all jobs if needed (admin endpoint)
curl -X POST http://localhost:8080/api/admin/jobs/stop-all
```

## Scaling Recommendations

Based on test results, consider these optimizations:

### Application Level
- Connection pool tuning
- Cache optimization
- Async processing improvements
- Database indexing

### Infrastructure Level
- Horizontal scaling (multiple instances)
- Load balancing
- Database optimization
- Resource allocation

### Monitoring
- Set up application performance monitoring
- Database performance tracking
- System resource alerts
- Error rate monitoring

## Example Results

A successful test run should show:

```
==================================================
STRESS TEST RESULTS
==================================================
Total Users: 20
Successful: 19
Failed: 1
Success Rate: 95.0%
Average Duration: 15.3s
```

## Next Steps

After successful stress testing:

1. **Analyze bottlenecks** from test results
2. **Optimize identified issues**
3. **Run larger scale tests**
4. **Set up continuous performance testing**
5. **Monitor production performance**

## Support

For issues with stress testing:

1. Check application logs
2. Review system resources
3. Verify database performance
4. Test with smaller user counts first
5. Use visible browser mode for debugging 