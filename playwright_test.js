const playwright = require('playwright');
(async () => {
  const browser = await playwright['chromium'].launch({
    // headless: false, slowMo: 100, // Uncomment to visualize test
  });
  const page = await browser.newPage();

  // Load "https://najdibyt.jevrej.cz/"
  await page.goto('https://najdibyt.jevrej.cz/');

  // Resize window to 1665 x 1337
  await page.setViewportSize({ width: 1665, height: 1337 });

  // Click on <a> "Registrovat se"
  await Promise.all([
    page.click('.flex > [href="/auth/register"]:nth-child(2)'),
    page.waitForNavigation()
  ]);

  // Click on <input> #firstName
  await page.click('#firstName');

  // Fill "Test" on <input> #firstName
  await page.fill('#firstName', 'Test');

  // Press Tab on input
  await page.press('#firstName', 'Tab');

  // Fill "Example" on <input> #lastName
  await page.fill('#lastName', 'Example');

  // Press Tab on input
  await page.press('#lastName', 'Tab');

  // Fill "test@example.com" on <input> #email
  await page.fill('#email', 'test@example.com');

  // Press Tab on input
  await page.press('#email', 'Tab');

  // Fill "Argonek01" on <input> #password
  await page.fill('#password', 'Argonek01');

  // Press Tab on input
  await page.press('#password', 'Tab');

  // Fill "Argonek01" on <input> #confirmPassword
  await page.fill('#confirmPassword', 'Argonek01');

  // Click on <span> #submit-spinner
  await Promise.all([
    page.click('#submit-spinner'),
    page.waitForNavigation()
  ]);

  // Click on <input> #email
  await page.click('#email');

  // Fill "test@" on <input> #email
  await page.fill('#email', 'test@');

  // Press ArrowDown on input
  await page.press('#email', 'ArrowDown');

  // Fill "test@example.com" on <input> #email
  await page.fill('#email', 'test@example.com');

  // Press Tab on input
  await page.press('#email', 'Tab');

  // Fill "Argonek01" on <input> #password
  await page.fill('#password', 'Argonek01');

  // Press Enter on input
  await Promise.all([
    page.press('#password', 'Enter'),
    page.waitForNavigation()
  ]);

  // Click on <a> "Nastavit předvolby"
  await Promise.all([
    page.click('.bg-white:nth-child(1) > div > [href="/dashboard/preferences"]'),
    page.waitForNavigation()
  ]);

  // Click on <label> "3+kk"
  await page.click('.bg-white:nth-child(2) > .mb-6:nth-child(2) .flex:nth-child(6) > .ml-2');

  // Click on <label> "3+1"
  await page.click('.mb-6:nth-child(2) .flex:nth-child(7) > .ml-2');

  // Click on <label> "4+kk"
  await page.click('.mb-6:nth-child(2) .flex:nth-child(8) > .ml-2');

  // Click on <label> "4+1"
  await page.click('.mb-6:nth-child(2) .flex:nth-child(9) > .ml-2');

  // Click on <input> #flatType_FIVE_PLUS_KK
  await page.click('#flatType_FIVE_PLUS_KK');

  // Click on <input> #flatType_FIVE_PLUS_ONE
  await page.click('#flatType_FIVE_PLUS_ONE');

  // Scroll wheel by X:0, Y:342
  await page.mouse.wheel(0, 342);

  // Click on <input> #district_PRAGUE_1
  await page.click('#district_PRAGUE_1');

  // Click on <input> #district_PRAGUE_2
  await page.click('#district_PRAGUE_2');

  // Click on <input> #district_PRAGUE_3
  await page.click('#district_PRAGUE_3');

  // Click on <input> #maxPrice
  await page.click('#maxPrice');

  // Fill "100000" on <input> #maxPrice
  await page.fill('#maxPrice', '100000');

  // Scroll wheel by X:0, Y:684
  await page.mouse.wheel(0, 684);

  // Scroll wheel by X:0, Y:-228
  await page.mouse.wheel(0, -228);

  // Click on <label> "Výtah požadován"
  await page.click('.grid-cols-1 > .flex:nth-child(1) > .ml-2');

  // Click on <label> "Parkování požadováno"
  await page.click('.grid-cols-1 > .flex:nth-child(2) > .ml-2');

  // Scroll wheel by X:0, Y:1254
  await page.mouse.wheel(0, 1254);

  // Click on <button> "Uložit předvolby"
  await page.click('.border-transparent');

  // Scroll wheel by X:0, Y:-3876
  await page.mouse.wheel(0, -3876);

  // Click on <a> "Nástěnka"
  await Promise.all([
    page.click('.items-center > [href="/dashboard"]'),
    page.waitForNavigation()
  ]);

  // Click on <a> "Monitoring bytů"
  await Promise.all([
    page.click('.grid > [href="/dashboard/scraping"]'),
    page.waitForNavigation()
  ]);

  // Click on <a> "Verify Email"
  await Promise.all([
    page.click('.flex > [href="/dashboard/profile"]'),
    page.waitForNavigation()
  ]);

  await browser.close();
})();