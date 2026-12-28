// Run against an isolated portfolio container with the built-in demo accounts.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');

async function exercise(browser, role) {
  const page = await browser.newPage({ baseURL: 'http://localhost:8080' });
  page.setDefaultTimeout(12000);
  const button = name => page.getByRole('button', { name, exact: true });
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  let analyses = 0;
  page.on('response', response => {
    if (response.status() >= 500 && response.status() !== 503) errors.push(response.url());
  });
  page.on('request', request => {
    if (request.url().endsWith('/api/demo/intelligence')) analyses++;
  });
  try {
    await page.goto('/login');
    await page.locator('[name=username]').fill(role);
    await page.locator('[name=password]').fill(role);
    await button('Sign in').click();
    await page.locator('.identity[data-role=' + role + '] svg').waitFor();
    assert.equal(await page.getByText('AI Copilot').count(), 0);
    assert.equal(await button('Investigations').count(), role === 'customer' ? 0 : 1);
    await button('Tickets').click();
    await page.getByLabel('Search tickets').fill('  PAID TWICE ');
    await page.getByLabel('Filter status').selectOption('OPEN');
    await button('Paid twice at checkout').waitFor();
    assert.equal(await page.locator('tbody tr').count(), 1);
    await button('Paid twice at checkout').click();
    await page.locator('.detail').waitFor();
    if (role === 'customer') {
      assert.equal(await page.locator('.triage').count(), 0);
      assert.equal(await button('Update status').count(), 0);
      await button('New ticket').click();
      await page.locator('[name=title]').fill('   ');
      await page.locator('[name=description]').fill('The left earbud is silent.');
      assert.ok(await button('Submit ticket').isDisabled());
      await page.locator('[name=title]').fill('Earbud audio check');
      await button('Submit ticket').click();
      await page.getByText('Ticket created.').waitFor();
      const input = page.locator('[name=message]');
      await input.fill('   ');
      assert.ok(await button('Post comment').isDisabled());
      await input.fill('Tested another device.');
      await button('Post comment').click();
      await button('Reply').click();
      await input.fill('Same issue.');
      await button('Post comment').click();
      await page.locator('.comment.reply').waitFor();
      assert.equal(analyses, 0);
      await button('Back to tickets').click();
      assert.equal(await page.getByLabel('Search tickets').inputValue(), '');
      assert.equal(await page.getByLabel('Filter status').inputValue(), 'ALL');
      await button('Earbud audio check').click();
      await page.locator('.comment.reply').waitFor();
    } else {
      const triage = page.locator('.triage');
      await triage.getByText('Recommended next step').waitFor();
      assert.match(await triage.innerText(), /Billing/);
      assert.doesNotMatch(await triage.innerText(), /sentiment|potion|cosine|spring ai/i);
      assert.equal(await button('Assign demo agent').count(), role === 'admin' ? 1 : 0);
      if (role === 'admin') {
        await button('Assign demo agent').click();
        await page.getByText('Ticket updated.').waitFor();
      }
      await button('Back to tickets').click();
      await page.getByLabel('Search tickets').fill('');
      await page.route('**/api/demo/intelligence', route => route.fulfill({status:503}), {times:1});
      await button('Wireless headphones not charging').click();
      await triage.getByRole('button', {name:'Retry'}).click();
      await triage.getByText('Recommended next step').waitFor();
      assert.equal(analyses, 3);
      assert.match(await triage.innerText(), /Product defect/);
      assert.match(await triage.innerText(), /inspection/);
      assert.doesNotMatch(await triage.innerText(), /refund|Billing/);
    }
    for (const width of [1280, 390]) {
      await page.setViewportSize({width, height: 840});
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - innerWidth);
      console.log(role, width, 'horizontal overflow', overflow);
      await page.screenshot({path:'screens/'+role+'-'+width+'.png', fullPage:true});
      assert.ok(overflow <= 1);
    }
    if (role !== 'customer') {
      await button('Investigations').click();
      await page.getByText('Incident investigations').waitFor();
      await button('Refresh evidence').click();
      await page.locator('article.investigation').first().waitFor();
    }
    await page.reload();
    await page.locator('.identity').waitFor();
    await button('Tickets').click();
    await page.getByLabel('Search tickets').fill('nonexistent-example-97001');
    await page.getByText('No matching tickets.').waitFor();
    assert.deepEqual(errors, []);
    console.log('PASS',role);
  } finally {
    await page.close();
  }
}

(async () => {
  const browser = await chromium.launch({channel:'chrome'});
  try {
    for (const role of ['customer','agent','admin']) {
      try { await exercise(browser,role); }
      catch (error) { console.error(role,error); process.exitCode=1; }
    }
  } finally { await browser.close(); }
})();
