const { chromium } = require('playwright');
const assert = require('node:assert/strict');

(async () => {
  const browser = await chromium.launch({channel:'chrome'});
  const page = await browser.newPage({baseURL:'http://localhost:8080'});
  page.setDefaultTimeout(10000);
  const button = name => page.getByRole('button',{name,exact:true});
  const subject = 'Keyboard stopped responding';
  async function signIn(role) {
    await button(role).click();
    await button('Sign in').click();
    await page.locator('.identity[data-role="'+role.toLowerCase()+'"]').waitFor();
  }
  async function openTicket(role) {
    await button('Sign out').click();
    await signIn(role);
    await button('Tickets').click();
    await button(subject).click();
    assert.equal(await page.locator('.detail .toolbar small').first().innerText(),ticketId);
  }
  async function capture(name) {
    for (const width of [390,1280]) {
      await page.setViewportSize({width,height:850});
      await page.screenshot({path:'screens/'+name+'-'+width+'.png',fullPage:true});
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1));
    }
  }
  let ticketId;
  try {
    await page.goto('/login');
    await capture('login');
    await signIn('Customer');
    await button('Knowledge base').click();
    await page.locator('summary').first().click();
    await capture('knowledge');
    await page.getByLabel('Search articles').fill('xyz-unmatched-123');
    await page.getByText(/No articles found/).waitFor();
    await page.getByLabel('Search articles').fill('warranty');
    await page.locator('summary').first().waitFor();
    await button('New ticket').click();
    await page.locator('[name=title]').fill(subject);
    await page.locator('[name=description]').fill('Keys no longer respond after charging.');
    await button('Submit ticket').click();
    await page.getByText('Ticket created.').waitFor();
    ticketId=await page.locator('.detail .toolbar small').first().innerText();
    console.log('Customer created',ticketId);
    await openTicket('Admin');
    await button('Assign demo agent').click();
    await page.getByText('Ticket updated.').waitFor();
    console.log('Admin assigned',ticketId);
    await openTicket('Agent');
    await page.getByText(/Demo support agent/).first().waitFor();
    await page.getByLabel('New status').selectOption('RESOLVED');
    await button('Update status').click();
    await page.getByText('Ticket updated.').waitFor();
    console.log('Agent resolved',ticketId);
    await openTicket('Customer');
    await page.locator('.detail p').filter({hasText:/Status:\s*Resolved/}).waitFor();
    assert.equal(await page.locator('.triage').count(),0);
    await page.locator('.history li').filter({hasText:/Assigned\s*Admin/i}).waitFor();
    await page.locator('.history li').filter({hasText:/Resolved\s*Support agent/i}).waitFor();
    await capture('resolved');
    await page.reload();
    await button('Tickets').click();
    await page.getByLabel('Filter status').selectOption('RESOLVED');
    await button(subject).waitFor();
    console.log('Customer verified after login and reload',ticketId);
    const other=await browser.newPage();
    await other.goto('http://localhost:8080/login');
    await other.getByRole('button',{name:'Agent',exact:true}).click();
    await other.getByRole('button',{name:'Sign in',exact:true}).click();
    await other.locator('.identity').waitFor();
    await other.getByRole('button',{name:'Tickets',exact:true}).click();
    await other.locator('tbody tr').first().waitFor();
    assert.equal(await other.getByText(subject).count(),0);
    console.log('Separate browser isolated');
  } catch(e) {
    await page.screenshot({path:'screens/failure.png',fullPage:true});
    throw e;
  } finally { await browser.close(); }
})();