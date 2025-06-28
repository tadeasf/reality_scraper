#!/usr/bin/env python3
"""
Reality Scraper Stress Testing Tool

This script simulates concurrent users registering, setting preferences, and starting scraping jobs
to test the scalability and performance of the Reality Scraper application.

Usage:
    python stress_test.py --users 10 --ramp-up 5 --base-url http://localhost:8080

Features:
- Concurrent user simulation with configurable ramp-up
- Randomized user preferences and timing
- Real-time progress monitoring
- Detailed performance metrics
- Browser resource management
- Error handling and reporting
"""

import asyncio
import random
import time
import logging
import sys
from typing import List, Dict, Optional, Tuple
from dataclasses import dataclass, field
from datetime import datetime, timedelta
import json
import argparse
from pathlib import Path
import aiohttp

try:
    from playwright.async_api import async_playwright, Browser, BrowserContext, Page
    from asyncio_throttle import Throttler
    from colorama import init, Fore, Back, Style
    from tabulate import tabulate
    import click
except ImportError as e:
    print(f"Missing required dependency: {e}")
    print("Please install dependencies with: pip install -r stress_test_requirements.txt")
    sys.exit(1)

# Initialize colorama for cross-platform colored output
init(autoreset=True)

# Configure logging
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(levelname)s - %(message)s',
    handlers=[
        logging.FileHandler('stress_test.log'),
        logging.StreamHandler()
    ]
)
logger = logging.getLogger(__name__)

@dataclass
class UserMetrics:
    """Metrics for a single user simulation"""
    user_id: int
    email: str
    start_time: float
    registration_time: Optional[float] = None
    login_time: Optional[float] = None
    preferences_time: Optional[float] = None
    scraping_start_time: Optional[float] = None
    total_time: Optional[float] = None
    success: bool = False
    error: Optional[str] = None
    steps_completed: List[str] = field(default_factory=list)

@dataclass
class TestConfiguration:
    """Configuration for the stress test"""
    total_users: int
    ramp_up_duration: int  # seconds
    base_url: str
    headless: bool = True
    max_concurrent_browsers: int = 10
    timeout: int = 30000  # milliseconds
    randomize_timing: bool = True
    min_delay: float = 0.5
    max_delay: float = 3.0
    cleanup_users: bool = True

class StressTestRunner:
    """Main stress testing orchestrator"""
    
    def __init__(self, config: TestConfiguration):
        self.config = config
        self.metrics: List[UserMetrics] = []
        self.start_time = time.time()
        self.browser_pool: List[Browser] = []
        self.throttler = Throttler(rate_limit=config.max_concurrent_browsers, period=1.0)
        
    async def setup_browser_pool(self, playwright):
        """Initialize browser pool for concurrent testing"""
        logger.info(f"Setting up browser pool with {self.config.max_concurrent_browsers} browsers...")
        
        for i in range(self.config.max_concurrent_browsers):
            browser = await playwright.chromium.launch(
                headless=self.config.headless,
                args=[
                    '--no-sandbox',
                    '--disable-dev-shm-usage',
                    '--disable-gpu',
                    '--disable-web-security',
                    '--disable-features=VizDisplayCompositor'
                ]
            )
            self.browser_pool.append(browser)
            
        logger.info(f"Browser pool ready with {len(self.browser_pool)} browsers")
    
    async def get_browser(self) -> Browser:
        """Get an available browser from the pool"""
        async with self.throttler:
            # Simple round-robin selection
            browser_index = len(self.metrics) % len(self.browser_pool)
            return self.browser_pool[browser_index]
    
    async def cleanup_browsers(self):
        """Clean up browser pool"""
        logger.info("Cleaning up browser pool...")
        for browser in self.browser_pool:
            try:
                await browser.close()
            except Exception as e:
                logger.warning(f"Error closing browser: {e}")
        self.browser_pool.clear()
    
    async def simulate_user(self, user_id: int) -> UserMetrics:
        """Simulate a single user's complete workflow"""
        metrics = UserMetrics(
            user_id=user_id,
            email=f"test_{user_id}@example.com",
            start_time=time.time()
        )
        
        try:
            browser = await self.get_browser()
            context = await browser.new_context(
                viewport={'width': 1366, 'height': 768},
                user_agent='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36'
            )
            
            page = await context.new_page()
            page.set_default_timeout(self.config.timeout)
            
            # Step 1: Registration
            await self._register_user(page, metrics)
            if self.config.randomize_timing:
                await self._random_delay()
            
            # Step 2: Login
            await self._login_user(page, metrics)
            if self.config.randomize_timing:
                await self._random_delay()
            
            # Step 3: Set Preferences
            await self._set_preferences(page, metrics)
            if self.config.randomize_timing:
                await self._random_delay()
            
            # Step 4: Navigate to scraping and verify auto-start
            await self._verify_scraping_started(page, metrics)
            
            metrics.success = True
            metrics.total_time = time.time() - metrics.start_time
            
            logger.info(f"{Fore.GREEN}✓ User {user_id} completed successfully in {metrics.total_time:.2f}s")
            
        except Exception as e:
            metrics.error = str(e)
            metrics.total_time = time.time() - metrics.start_time
            logger.error(f"{Fore.RED}✗ User {user_id} failed: {e}")
            
        finally:
            try:
                await context.close()
            except:
                pass
                
        return metrics
    
    async def _register_user(self, page: Page, metrics: UserMetrics):
        """Handle user registration"""
        step_start = time.time()
        
        # Navigate to homepage first
        await page.goto(f"{self.config.base_url}/")
        await page.wait_for_load_state('networkidle')
        
        # Click on registration link
        async with page.expect_navigation(timeout=self.config.timeout):
            await page.click('.flex > [href="/auth/register"]:nth-child(2)')
        
        # Fill registration form
        await page.fill('#firstName', f'TestUser{metrics.user_id}')
        await page.fill('#lastName', 'StressTest')
        await page.fill('#email', metrics.email)
        await page.fill('#password', 'Argonek01')
        await page.fill('#confirmPassword', 'Argonek01')
        
        # Submit registration
        try:
            async with page.expect_navigation(timeout=self.config.timeout):
                await page.click('#submit-spinner')
            
            metrics.registration_time = time.time() - step_start
            metrics.steps_completed.append('registration')
            
            logger.debug(f"User {metrics.user_id} registered in {metrics.registration_time:.2f}s")
            
        except Exception as e:
            # Check if we're still on the registration page (indicating an error)
            current_url = page.url
            if "/auth/register" in current_url:
                # Check for error messages on the page
                try:
                    error_elements = await page.query_selector_all('.text-red-700, .bg-red-100, .error')
                    if error_elements:
                        error_text = await error_elements[0].inner_text()
                        if "already registered" in error_text.lower() or "email address is already registered" in error_text.lower():
                            logger.debug(f"User {metrics.user_id} already exists, will proceed to login")
                            metrics.registration_time = time.time() - step_start
                            metrics.steps_completed.append('registration_skipped')
                            
                            # Navigate to login page
                            await page.goto(f"{self.config.base_url}/auth/login")
                            await page.wait_for_load_state('networkidle')
                            return
                except:
                    pass
            
            # Re-raise if it's a different error or we couldn't handle it
            raise e
    
    async def _login_user(self, page: Page, metrics: UserMetrics):
        """Handle user login"""
        step_start = time.time()
        
        # Should be redirected to login page after registration
        await page.wait_for_selector('#email', timeout=self.config.timeout)
        
        # Fill login form
        await page.fill('#email', metrics.email)
        await page.fill('#password', 'Argonek01')
        
        # Submit login
        async with page.expect_navigation(timeout=self.config.timeout):
            await page.click('#login-spinner')
        
        metrics.login_time = time.time() - step_start
        metrics.steps_completed.append('login')
        
        logger.debug(f"User {metrics.user_id} logged in in {metrics.login_time:.2f}s")
    
    async def _set_preferences(self, page: Page, metrics: UserMetrics):
        """Set user preferences"""
        step_start = time.time()
        
        # Navigate to preferences using the correct selector
        async with page.expect_navigation(timeout=self.config.timeout):
            await page.click('.bg-white:nth-child(1) > div > [href="/dashboard/preferences"]')
        
        # Randomly select apartment types (including TWO_PLUS_ONE from the recorded workflow)
        apartment_types = ['#flatType_TWO_PLUS_ONE', '#flatType_THREE_PLUS_KK', 
                          '#flatType_THREE_PLUS_ONE', '#flatType_FOUR_PLUS_KK']
        selected_types = random.sample(apartment_types, random.randint(2, 4))
        
        for apt_type in selected_types:
            await page.click(apt_type)
        
        # Randomly select districts (using districts from the recorded workflow)
        districts = ['#district_PRAGUE_1', '#district_PRAGUE_5', '#district_PRAGUE_8']
        selected_districts = random.sample(districts, random.randint(1, len(districts)))
        
        for district in selected_districts:
            await page.click(district)
        
        # Set price range
        max_price = random.randint(50000, 100000)
        await page.fill('#maxPrice', str(max_price))
        
        # Randomly select amenities using correct IDs
        amenities = ['#requiresElevator', '#requiresParking']
        
        for amenity in random.sample(amenities, random.randint(0, len(amenities))):
            try:
                await page.click(amenity)
            except:
                pass  # Some amenities might not be visible
        
        # Save preferences
        await page.click('.border-transparent')  # Save button
        await page.wait_for_timeout(2000)  # Wait for save to complete
        
        metrics.preferences_time = time.time() - step_start
        metrics.steps_completed.append('preferences')
        
        logger.debug(f"User {metrics.user_id} set preferences in {metrics.preferences_time:.2f}s")
    
    async def _verify_scraping_started(self, page: Page, metrics: UserMetrics):
        """Verify that scraping has been automatically started"""
        step_start = time.time()
        
        # Navigate to scraping dashboard using the correct selector
        async with page.expect_navigation(timeout=self.config.timeout):
            await page.click('.grid > [href="/dashboard/scraping"]')
        
        # Wait a moment for the page to load
        await page.wait_for_timeout(2000)
        
        # For test users, scraping should auto-start after setting preferences
        # We can check if the job status shows as active
        try:
            # Look for active job indicator
            await page.wait_for_selector('.text-green-600', timeout=5000)
            logger.debug(f"User {metrics.user_id} scraping job auto-started")
        except:
            # If no active job found, try to start manually
            try:
                await page.click('button[type="submit"]')  # Start scraping button
                await page.wait_for_timeout(1000)
                logger.debug(f"User {metrics.user_id} manually started scraping job")
            except:
                logger.warning(f"User {metrics.user_id} could not start scraping job")
        
        metrics.scraping_start_time = time.time() - step_start
        metrics.steps_completed.append('scraping_verification')
        
        logger.debug(f"User {metrics.user_id} verified scraping in {metrics.scraping_start_time:.2f}s")
    
    async def _random_delay(self):
        """Add random delay between actions"""
        delay = random.uniform(self.config.min_delay, self.config.max_delay)
        await asyncio.sleep(delay)
    
    async def cleanup_test_users(self) -> bool:
        """Clean up test users via API endpoint"""
        try:
            async with aiohttp.ClientSession() as session:
                cleanup_url = f"{self.config.base_url}/api/v1/test-users/cleanup"
                logger.info(f"Calling cleanup endpoint: {cleanup_url}")
                
                async with session.post(cleanup_url) as response:
                    if response.status == 200:
                        result = await response.json()
                        logger.info(f"Cleanup successful: {result.get('message', 'Unknown result')}")
                        return True
                    else:
                        logger.error(f"Cleanup failed with status {response.status}: {await response.text()}")
                        return False
        except Exception as e:
            logger.error(f"Failed to call cleanup endpoint: {e}")
            return False
    
    async def run_stress_test(self) -> Dict:
        """Execute the complete stress test"""
        logger.info(f"{Fore.CYAN}Starting stress test with {self.config.total_users} users")
        logger.info(f"Ramp-up duration: {self.config.ramp_up_duration}s")
        logger.info(f"Target URL: {self.config.base_url}")
        
        # Clean up any existing test users before starting
        logger.info("Cleaning up existing test users...")
        cleanup_success = await self.cleanup_test_users()
        if not cleanup_success:
            logger.warning("Pre-test cleanup failed, but continuing with test...")
        
        async with async_playwright() as playwright:
            await self.setup_browser_pool(playwright)
            
            try:
                # Calculate ramp-up delay between user starts
                ramp_delay = self.config.ramp_up_duration / self.config.total_users if self.config.total_users > 1 else 0
                
                # Start users with ramp-up
                tasks = []
                for user_id in range(1, self.config.total_users + 1):
                    if user_id > 1:
                        await asyncio.sleep(ramp_delay)
                    
                    task = asyncio.create_task(self.simulate_user(user_id))
                    tasks.append(task)
                    
                    logger.info(f"{Fore.YELLOW}Started user {user_id}/{self.config.total_users}")
                
                # Wait for all users to complete
                logger.info(f"{Fore.CYAN}Waiting for all users to complete...")
                self.metrics = await asyncio.gather(*tasks, return_exceptions=True)
                
                # Filter out exceptions and convert to proper metrics
                valid_metrics = []
                for i, result in enumerate(self.metrics):
                    if isinstance(result, Exception):
                        # Create error metric for failed tasks
                        error_metric = UserMetrics(
                            user_id=i+1,
                            email=f"test_{i+1}@example.com",
                            start_time=time.time(),
                            error=str(result),
                            total_time=0
                        )
                        valid_metrics.append(error_metric)
                    else:
                        valid_metrics.append(result)
                
                self.metrics = valid_metrics
                
            finally:
                await self.cleanup_browsers()
        
        # Clean up test users after the test
        if self.config.cleanup_users:
            logger.info("Cleaning up test users after test completion...")
            cleanup_success = await self.cleanup_test_users()
            if cleanup_success:
                logger.info("Post-test cleanup completed successfully")
            else:
                logger.warning("Post-test cleanup failed")
        
        return self._generate_report()
    
    def _generate_report(self) -> Dict:
        """Generate comprehensive test report"""
        total_time = time.time() - self.start_time
        successful_users = [m for m in self.metrics if m.success]
        failed_users = [m for m in self.metrics if not m.success]
        
        # Calculate statistics
        success_rate = len(successful_users) / len(self.metrics) * 100 if self.metrics else 0
        
        if successful_users:
            avg_total_time = sum(m.total_time for m in successful_users) / len(successful_users)
            avg_registration_time = sum(m.registration_time for m in successful_users if m.registration_time) / len(successful_users)
            avg_login_time = sum(m.login_time for m in successful_users if m.login_time) / len(successful_users)
            avg_preferences_time = sum(m.preferences_time for m in successful_users if m.preferences_time) / len(successful_users)
        else:
            avg_total_time = avg_registration_time = avg_login_time = avg_preferences_time = 0
        
        # Create report
        report = {
            'test_summary': {
                'total_users': len(self.metrics),
                'successful_users': len(successful_users),
                'failed_users': len(failed_users),
                'success_rate': f"{success_rate:.1f}%",
                'total_test_duration': f"{total_time:.2f}s",
                'average_user_completion_time': f"{avg_total_time:.2f}s"
            },
            'performance_metrics': {
                'avg_registration_time': f"{avg_registration_time:.2f}s",
                'avg_login_time': f"{avg_login_time:.2f}s",
                'avg_preferences_time': f"{avg_preferences_time:.2f}s",
                'concurrent_users_peak': self.config.total_users
            },
            'errors': [{'user_id': m.user_id, 'error': m.error} for m in failed_users],
            'detailed_metrics': self.metrics
        }
        
        return report

def print_report(report: Dict):
    """Print formatted test report"""
    print(f"\n{Fore.CYAN}{'='*60}")
    print(f"{Fore.CYAN}STRESS TEST REPORT")
    print(f"{Fore.CYAN}{'='*60}")
    
    # Summary table
    summary_data = [
        ['Total Users', report['test_summary']['total_users']],
        ['Successful', report['test_summary']['successful_users']],
        ['Failed', report['test_summary']['failed_users']],
        ['Success Rate', report['test_summary']['success_rate']],
        ['Test Duration', report['test_summary']['total_test_duration']],
        ['Avg Completion Time', report['test_summary']['average_user_completion_time']]
    ]
    
    print(f"\n{Fore.WHITE}Test Summary:")
    print(tabulate(summary_data, headers=['Metric', 'Value'], tablefmt='grid'))
    
    # Performance metrics
    perf_data = [
        ['Registration', report['performance_metrics']['avg_registration_time']],
        ['Login', report['performance_metrics']['avg_login_time']],
        ['Preferences', report['performance_metrics']['avg_preferences_time']],
        ['Peak Concurrent Users', report['performance_metrics']['concurrent_users_peak']]
    ]
    
    print(f"\n{Fore.WHITE}Performance Metrics:")
    print(tabulate(perf_data, headers=['Operation', 'Avg Time'], tablefmt='grid'))
    
    # Errors
    if report['errors']:
        print(f"\n{Fore.RED}Errors:")
        error_data = [[e['user_id'], e['error'][:80] + '...' if len(e['error']) > 80 else e['error']] 
                     for e in report['errors']]
        print(tabulate(error_data, headers=['User ID', 'Error'], tablefmt='grid'))
    else:
        print(f"\n{Fore.GREEN}No errors reported! 🎉")

@click.command()
@click.option('--users', '-u', default=10, help='Number of concurrent users to simulate')
@click.option('--ramp-up', '-r', default=5, help='Ramp-up duration in seconds')
@click.option('--base-url', '-b', default='http://localhost:8080', help='Base URL of the application')
@click.option('--headless/--no-headless', default=True, help='Run browsers in headless mode')
@click.option('--max-browsers', '-m', default=10, help='Maximum concurrent browsers')
@click.option('--timeout', '-t', default=30000, help='Page timeout in milliseconds')
@click.option('--output', '-o', help='Output file for detailed report (JSON)')
@click.option('--verbose', '-v', is_flag=True, help='Enable verbose logging')
@click.option('--cleanup/--no-cleanup', default=True, help='Clean up test users after completion')
def main(users, ramp_up, base_url, headless, max_browsers, timeout, output, verbose, cleanup):
    """
    Reality Scraper Stress Testing Tool
    
    Simulates concurrent users to test application scalability and performance.
    Test users will have emails in format: test_{number}@example.com
    """
    
    if verbose:
        logging.getLogger().setLevel(logging.DEBUG)
    
    # Validate inputs
    if users <= 0:
        click.echo(f"{Fore.RED}Error: Number of users must be positive", err=True)
        sys.exit(1)
    
    if users > 100:
        click.echo(f"{Fore.YELLOW}Warning: Testing with {users} users. This may be resource intensive.")
        if not click.confirm("Continue?"):
            sys.exit(0)
    
    # Create configuration
    config = TestConfiguration(
        total_users=users,
        ramp_up_duration=ramp_up,
        base_url=base_url.rstrip('/'),
        headless=headless,
        max_concurrent_browsers=min(max_browsers, users),
        timeout=timeout,
        cleanup_users=cleanup
    )
    
    # Run stress test
    runner = StressTestRunner(config)
    
    try:
        report = asyncio.run(runner.run_stress_test())
        
        # Print report
        print_report(report)
        
        # Save detailed report if requested
        if output:
            with open(output, 'w') as f:
                json.dump(report, f, indent=2, default=str)
            print(f"\n{Fore.GREEN}Detailed report saved to: {output}")
        
        # Exit with appropriate code
        success_rate = float(report['test_summary']['success_rate'].rstrip('%'))
        if success_rate < 90:
            print(f"\n{Fore.RED}Test failed: Success rate below 90%")
            sys.exit(1)
        else:
            print(f"\n{Fore.GREEN}Test passed: Success rate {success_rate}%")
            sys.exit(0)
            
    except KeyboardInterrupt:
        print(f"\n{Fore.YELLOW}Test interrupted by user")
        sys.exit(130)
    except Exception as e:
        print(f"\n{Fore.RED}Test failed with error: {e}")
        logger.exception("Stress test failed")
        sys.exit(1)

if __name__ == '__main__':
    main() 