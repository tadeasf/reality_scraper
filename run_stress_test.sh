#!/bin/bash

# Reality Scraper Stress Test Runner
# Simple script to run stress tests with predefined configurations

set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Default values
USERS=10
CONCURRENT=5
RAMP_UP=5
URL="http://localhost:8080"
SCRIPT="stress_test.py"
HEADLESS="--headless"

# Function to print colored output
print_color() {
    printf "${1}${2}${NC}\n"
}

# Function to check if application is running
check_app() {
    print_color $BLUE "Checking if application is running..."
    if curl -s "$URL/actuator/health" > /dev/null 2>&1; then
        print_color $GREEN "✓ Application is running at $URL"
    else
        print_color $RED "✗ Application is not responding at $URL"
        print_color $YELLOW "Please start the application first:"
        echo "  ./mvnw spring-boot:run"
        echo "  OR"
        echo "  docker-compose up"
        exit 1
    fi
}

# Function to check Python dependencies
check_deps() {
    print_color $BLUE "Checking Python dependencies..."
    
    if ! command -v python3 &> /dev/null; then
        print_color $RED "✗ Python 3 is not installed"
        exit 1
    fi
    
    if ! python3 -c "import playwright" 2>/dev/null; then
        print_color $YELLOW "⚠ Playwright not found. Installing dependencies..."
        pip install -r stress_test_requirements.txt
        playwright install chromium
    fi
    
    print_color $GREEN "✓ Dependencies are ready"
}

# Function to run stress test
run_test() {
    local users=$1
    local concurrent=$2
    local description=$3
    
    print_color $BLUE "Running $description..."
    print_color $YELLOW "Users: $users, Concurrent: $concurrent"
    
    python3 $SCRIPT --users $users --ramp-up $RAMP_UP --base-url $URL --max-browsers $concurrent $HEADLESS
    
    if [ $? -eq 0 ]; then
        print_color $GREEN "✓ $description completed successfully"
    else
        print_color $RED "✗ $description failed"
        return 1
    fi
}

# Function to show usage
usage() {
    echo "Reality Scraper Stress Test Runner"
    echo ""
    echo "Usage: $0 [OPTIONS] [TEST_TYPE]"
    echo ""
    echo "Test Types:"
    echo "  small    - 10 users, 5 concurrent (default)"
    echo "  medium   - 25 users, 8 concurrent"
    echo "  large    - 50 users, 12 concurrent"
    echo "  custom   - specify custom parameters"
    echo ""
    echo "Options:"
    echo "  -u, --users NUM      Number of users (for custom test)"
    echo "  -c, --concurrent NUM Max concurrent browsers (for custom test)"
    echo "  -l, --url URL        Application URL (default: http://localhost:8080)"
    echo "  -r, --ramp-up NUM    Ramp-up duration in seconds (default: 5)"
    echo "  -v, --visible        Show browsers (not headless)"
    echo "  -h, --help           Show this help"
    echo ""
    echo "Examples:"
    echo "  $0                   # Run small test"
    echo "  $0 medium            # Run medium test"
    echo "  $0 custom -u 20 -c 6 # Custom test with 20 users"
    echo "  $0 small -v          # Small test with visible browsers"
}

# Parse command line arguments
while [[ $# -gt 0 ]]; do
    case $1 in
        -u|--users)
            USERS="$2"
            shift 2
            ;;
        -c|--concurrent)
            CONCURRENT="$2"
            shift 2
            ;;
        -l|--url)
            URL="$2"
            shift 2
            ;;
        -r|--ramp-up)
            RAMP_UP="$2"
            shift 2
            ;;
        -v|--visible)
            HEADLESS="--no-headless"
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        small|medium|large|custom)
            TEST_TYPE="$1"
            shift
            ;;
        *)
            print_color $RED "Unknown option: $1"
            usage
            exit 1
            ;;
    esac
done

# Set default test type if not specified
if [ -z "$TEST_TYPE" ]; then
    TEST_TYPE="small"
fi

# Main execution
print_color $BLUE "Reality Scraper Stress Test Runner"
print_color $BLUE "=================================="

# Check prerequisites
check_app
check_deps

# Run the appropriate test
case $TEST_TYPE in
    small)
        run_test 10 5 "Small Stress Test"
        ;;
    medium)
        run_test 25 8 "Medium Stress Test"
        ;;
    large)
        print_color $YELLOW "⚠ Large test will use significant system resources"
        read -p "Continue? (y/N): " -n 1 -r
        echo
        if [[ $REPLY =~ ^[Yy]$ ]]; then
            run_test 50 12 "Large Stress Test"
        else
            print_color $YELLOW "Test cancelled"
            exit 0
        fi
        ;;
            custom)
            run_test $USERS $CONCURRENT "Custom Stress Test ($USERS users, $RAMP_UP sec ramp-up)"
        ;;
    *)
        print_color $RED "Invalid test type: $TEST_TYPE"
        usage
        exit 1
        ;;
esac

print_color $GREEN "Stress test completed!" 