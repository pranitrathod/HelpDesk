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
  const click=(p,name)=>p.getByRole('button',{name,exact:true}).click();
  const open=async p=>{await click(p,'Tickets');await click(p,'Audio issue');};
  async function member(name,code) {
    const p=await browser.newPage({baseURL:'http://localhost:8080'});
    p.setDefaultTimeout(8000);
    p.on('response', r=>{if(r.request().isNavigationRequest()) console.log('Account navigation',r.status(),new URL(r.url()).pathname);});
    p.on('pageerror',error=>console.log('Page issue',error.message));
    await p.goto('/login');
    if (!process.argv[2]) {
      await p.getByRole('link',{name:'Create account'}).click();
      if (code) await p.locator('#code').fill(code);
      else await p.locator('#mode').selectOption('create');
      await p.locator('#handle').fill(name);
      await p.locator('#secret').fill('Test-only-12345');
      if(name==='supervisor1') await p.screenshot({path:'screens/register.png',fullPage:true});
      await p.locator('#register button').click();
      await p.getByText(/Account created/).waitFor().catch(async e=>{
        console.log('Registration view',p.url(),(await p.locator('body').innerText()).slice(-440));
        await p.screenshot({path:'screens/signup-error.png'});throw e;
      });
    }
    await p.locator('#username').fill(name);
    await p.locator('#password').fill('Test-only-12345');
    await p.locator('.submit:visible').click();
    await p.locator('.identity').waitFor();
    return p;
  }
  if(process.argv[2]){
    const p=await member('asha01');
    await open(p);
    await p.locator('.detail p').filter({hasText:/Status:\s*Resolved/}).waitFor();
    await p.locator('.comment.reply').filter({hasText:'Replaced cable'}).waitFor();
    console.log('Postgres restart verified');
    await browser.close();return;
  }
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
    const admin=await member('supervisor1');
    async function invite(role) {
      await admin.getByLabel('Invite role').selectOption(role);
      await click(admin,'Generate invite');
      return admin.locator('.invites code').innerText();
    }
    const customer=await member('asha01',await invite('customer'));
    const agent=await member('support01',await invite('agent'));
    const second=await member('second02',await invite('customer'));
    await click(customer,'New ticket');
    await customer.locator('[name=title]').fill('Audio issue');
    await customer.locator('[name=description]').fill('Left speaker has no sound.');
    await click(customer,'Submit ticket');
    await customer.locator('[name=message]').fill('Please check the cable');
    await click(customer,'Post comment');
    await customer.locator('.comment').waitFor();
    const id=(await customer.locator('.detail .toolbar small').innerText()).match(/\d+/)[0];
    await second.reload();await click(second,'Tickets');
    await second.getByText('No matching tickets.').waitFor();
    assert.equal((await second.request.get('/api/demo/tickets/'+id+'/comments')).status(),404);
    await admin.reload();await open(admin);
    await click(admin,'Assign agent');
    await admin.getByText('Ticket updated.').waitFor();
    await agent.reload();await open(agent);
    await click(agent,'Reply');
    await agent.locator('[name=message]').fill('Replaced cable');
    await click(agent,'Post comment');
    await agent.locator('.comment.reply').waitFor();
    await agent.getByLabel('New status').selectOption('RESOLVED');
    await click(agent,'Update status');
    await agent.getByText('Ticket updated.').waitFor();
    await click(customer,'Refresh comments');
    await customer.locator('.comment.reply').filter({hasText:'Replaced cable'}).waitFor();
    await customer.reload();await open(customer);
    await customer.locator('.detail p').filter({hasText:/Status:\s*Resolved/}).waitFor();
    await customer.locator('.comment.reply').waitFor();
    await customer.screenshot({path:'screens/member.png',fullPage:true});
    console.log('Cross-browser accounts, customer isolation, reply and resolution verified');
  } catch(e) {
    await page.screenshot({path:'screens/failure.png',fullPage:true});
    throw e;
  } finally { await browser.close(); }
})();