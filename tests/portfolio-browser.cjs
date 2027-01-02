const { chromium } = require("playwright");
const assert = require("node:assert/strict");

(async () => {
  const browser = await chromium.launch(
    process.env.CHROME_BIN
      ? { executablePath: process.env.CHROME_BIN }
      : { channel: "chrome" },
  );
  const page = await browser.newPage({ baseURL: "http://localhost:8080" });
  const pageErrors = [];
  page.on("pageerror", (error) => pageErrors.push(error.message));
  const internalLabels =
    /spring[ -]?ai|embeddings?|cosine similarity|potion retrieval|pgvector|lowest pair similarity|required per pair/i;
  async function checkLabels() {
    assert.doesNotMatch(await page.locator("body").innerText(), internalLabels);
  }
  page.on("response", (response) => {
    if (response.status() >= 400)
      console.log(response.status(), response.url());
  });
  page.setDefaultTimeout(10000);
  const button = (name) => page.getByRole("button", { name, exact: true });
  const subject = "Keyboard stopped responding";
  async function chooseProfile(tab, name) {
    await tab.locator("#directory summary").click();
    await tab.locator(".profile").filter({ hasText: name }).click();
    assert.equal(await tab.locator("#username").inputValue(), name);
  }
  async function signIn(role) {
    const profiles = {
      Customer: "Asha Rao",
      Agent: "Riya Sen",
      Admin: "Priya Nair",
    };
    await chooseProfile(page, profiles[role]);
    await button("Sign in").click();
    await page
      .locator('.identity[data-role="' + role.toLowerCase() + '"]')
      .waitFor();
  }
  async function openTicket(role) {
    await button("Sign out").click();
    await signIn(role);
    await button("Tickets").click();
    await button(subject).click();
    assert.equal(
      await page.locator(".detail .toolbar small").first().innerText(),
      ticketId,
    );
  }
  async function capture(name) {
    await checkLabels();
    for (const width of [390, 1280]) {
      await page.setViewportSize({ width, height: 850 });
      await page.screenshot({
        path: "screens/" + name + "-" + width + ".png",
        fullPage: true,
      });
      assert.ok(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth + 1,
        ),
      );
    }
  }
  const conversation = page.locator('textarea[name="message"]');
  const customerPrompt = "Add an update or ask the support team a question…";
  const staffPrompt =
    "Share an update with the customer or ask for more details…";
  const update = "I tried a second USB port and the keys still do not respond.";
  const reply = "Thanks for checking. We have arranged a replacement.";
  let ticketId;
  try {
    await page.goto("/login");
    await capture("login");
    await signIn("Agent");
    await button("Investigations").click();
    await page.getByText("2 customers", { exact: true }).waitFor();
    await checkLabels();
    await button("Sign out").click();
    await signIn("Customer");
    assert.equal(await button("Investigations").count(), 0);
    await checkLabels();
    await button("FAQ").click();
    await page.locator("summary").first().click();
    await capture("knowledge");
    await page.getByLabel("Search articles").fill("xyz-unmatched-123");
    await page.getByText(/No articles found/).waitFor();
    await page.getByLabel("Search articles").fill("warranty");
    await page.locator("summary").first().waitFor();
    await button("New ticket").click();
    await page.locator("[name=title]").fill(subject);
    await page
      .locator("[name=description]")
      .fill("Keys no longer respond after charging.");
    assert.equal(await page.locator("[name=priority]").count(), 0);
    await button("✦ Improve with AI").click();
    await button("Use suggestion").waitFor();
    await checkLabels();
    await button("Use suggestion").click();
    assert.match(
      await page.locator("[name=description]").inputValue(),
      /Please/,
    );
    await button("Submit ticket").click();
    await page.getByText("Ticket created.").waitFor();
    ticketId = await page.locator(".detail .toolbar small").first().innerText();
    console.log("Customer created", ticketId);
    assert.equal(
      await conversation.getAttribute("placeholder"),
      customerPrompt,
    );
    await conversation.fill(update);
    await button("Post comment").click();
    await page.getByText(update, { exact: true }).waitFor();
    await button("Overview").click();
    await page.locator(".activity.newest").getByText(subject).waitFor();
    await button("Payments").click();
    await page.getByText("Express delivery for replacement keyboard").waitFor();
    await page.getByLabel("UPI ID").fill("decline@test");
    await button("Review payment").click();
    await page.getByRole("button", { name: /^Pay ₹/ }).click();
    await page.getByText(/Payment declined/).waitFor();
    await page.getByRole("radio", { name: /Debit or credit card/ }).click();
    await page.getByLabel("Name on test card").fill("Asha Rao");
    await page.getByLabel("Test card number").fill("4242424242424242");
    await page.getByLabel("Expiry").fill("12/39");
    await page.getByLabel("Test CVV").fill("123");
    await capture("checkout");
    await button("Review payment").click();
    await page.getByRole("button", { name: /^Pay ₹/ }).click();
    await page.getByText("Payment successful").waitFor();
    const download = page.waitForEvent("download");
    await page.getByText("Download PDF").click();
    const file = await download;
    await file.saveAs("screens/receipt.pdf");
    await button("Tickets").click();
    await button("Replace a damaged keyboard").click();
    const input = page.locator("input[type=file]");
    await input.setInputFiles({
      name: "oversize.pdf",
      mimeType: "application/pdf",
      buffer: Buffer.alloc(4000000),
    });
    await page.getByText(/Select a non-empty PDF/).waitFor();
    await input.setInputFiles("screens/receipt.pdf");
    await page.getByText(/Receipt attached. Payment/).waitFor();
    await page.reload();
    await button("Payments").click();
    await button("View receipt").click();
    await page.getByText("Payment successful").waitFor();
    await openTicket("Admin");
    assert.equal(await button("Payments").count(), 0);
    await button("Investigations").click();
    await page.getByText("2 customers", { exact: true }).waitFor();
    await page.getByText("2 open tickets", { exact: true }).waitFor();
    await page.getByText("Reported within 30 minutes").waitFor();
    await checkLabels();
    console.log("Admin and agent reviewed the same group of two reports");
    await page
      .getByLabel("Investigation notes")
      .first()
      .fill("Check order confirmation");
    await button("Accept grouping").first().click();
    await page.getByText("Accepted", { exact: true }).first().waitFor();
    await page
      .getByLabel("Investigation notes")
      .first()
      .fill("Reviewed confirmation logs");
    await button("Save notes").first().click();
    await page.getByText("Review saved.").waitFor();
    await page.reload();
    await button("Investigations").click();
    assert.equal(
      await page.getByLabel("Investigation notes").first().inputValue(),
      "Reviewed confirmation logs",
    );
    await capture("investigation");
    await page
      .getByLabel("Shared resolution")
      .fill("Your order confirmation has been restored.");
    await button("Resolve 2 tickets").click();
    await page.getByText(/2 tickets resolved/).waitFor();
    for (const [login, report] of [
      ["Kabir Shah", "UPI payment succeeded but order is missing"],
      ["Neha Iyer", "No order confirmation after checkout"],
    ]) {
      await button("Sign out").click();
      await chooseProfile(page, login);
      await button("Sign in").click();
      await button("Tickets").click();
      await button(report).click();
      await page
        .getByText("Your order confirmation has been restored.")
        .waitFor();
      await page
        .locator(".detail p")
        .filter({ hasText: /Status:\s*Resolved/ })
        .waitFor();
      assert.equal(await page.getByText(subject).count(), 0);
    }
    await button("Sign out").click();
    await signIn("Admin");
    await button("Tickets").click();
    await button(subject).click();
    assert.equal(await conversation.getAttribute("placeholder"), staffPrompt);
    await page.locator(".billing summary").click();
    await page.getByLabel("Reason").fill("Replacement shipping");
    await page.getByLabel("Amount (INR)").fill("89");
    await button("Send payment request").click();
    await page
      .locator(".notice")
      .filter({ hasText: "Payment requested." })
      .waitFor();
    await page.getByLabel("Assign to").selectOption({ index: 2 });
    await button("Assign agent").click();
    await page.getByText("Ticket updated.").waitFor();
    console.log("Admin assigned", ticketId);
    await button("Sign out").click();
    await chooseProfile(page, "Meera Joshi");
    await button("Sign in").click();
    await button("Tickets").click();
    await button(subject).click();
    assert.equal(await button("Payments").count(), 0);
    await page
      .getByText(/Meera Joshi/)
      .first()
      .waitFor();
    await page.getByText("Recommended next step").waitFor();
    await checkLabels();
    assert.equal(await conversation.getAttribute("placeholder"), staffPrompt);
    await page
      .locator(".comment")
      .filter({ hasText: update })
      .getByRole("button", { name: "Reply" })
      .click();
    await page.getByPlaceholder("Write a reply…").waitFor();
    await conversation.fill(reply);
    await button("Post comment").click();
    await page.getByText(reply, { exact: true }).waitFor();
    assert.equal(await conversation.getAttribute("placeholder"), staffPrompt);
    await page.getByLabel("New status").selectOption("RESOLVED");
    await button("Update status").click();
    await page.getByText("Ticket updated.").waitFor();
    console.log("Agent resolved", ticketId);
    await openTicket("Customer");
    await page.locator(".comment.reply").filter({ hasText: reply }).waitFor();
    assert.equal(
      await conversation.getAttribute("placeholder"),
      customerPrompt,
    );
    console.log("Customer update and staff reply verified");
    await page
      .locator(".detail p")
      .filter({ hasText: /Status:\s*Resolved/ })
      .waitFor();
    assert.equal(await page.locator(".triage").count(), 0);
    await page
      .locator(".history li")
      .filter({ hasText: /Assigned\s*Priya/i })
      .waitFor();
    await page
      .locator(".history li")
      .filter({ hasText: /Resolved\s*Meera/i })
      .waitFor();
    await capture("resolved");
    await page.reload();
    await button("Tickets").click();
    await page.getByLabel("Filter status").selectOption("RESOLVED");
    await button(subject).waitFor();
    console.log("Customer verified after login and reload", ticketId);
    const other = await browser.newPage();
    await other.goto("http://localhost:8080/login");
    await chooseProfile(other, "Riya Sen");
    await other.getByRole("button", { name: "Sign in", exact: true }).click();
    await other.locator(".identity").waitFor();
    await other.getByRole("button", { name: "Tickets", exact: true }).click();
    await other.locator("tbody tr").first().waitFor();
    await other.getByRole("button", { name: subject, exact: true }).waitFor();
    console.log("Separate browser sees the same ticket");
    await button("Sign out").click();
    await button("New here? Sign up").click();
    await page.locator("#name").fill("Test Member");
    const username = "test" + Date.now();
    const email = username + "@example.org";
    await page.locator("#email").fill(email);
    await page.locator("#username").fill(username);
    await page.locator("#password").fill("sampletest123");
    await button("Sign up").click();
    await page.getByText(/Account created/).waitFor();
    await page.locator("#username").fill(username);
    await page.locator("#password").fill("sampletest123");
    await button("Sign in").click();
    await page.locator('.identity[data-role="customer"]').waitFor();
    await button("Tickets").click();
    assert.equal(await page.locator("tbody tr").count(), 0);
    await button("Sign out").click();
    await page
      .getByLabel("Username or email address")
      .fill(email.toUpperCase());
    await page.locator("#password").fill("sampletest123");
    await button("Sign in").click();
    await page.locator('.identity[data-role="customer"]').waitFor();
    assert.match(await page.locator(".identity").innerText(), /Test Member/);
    await checkLabels();
    assert.deepEqual(pageErrors, []);
    console.log("Registration and email sign-in passed");
  } catch (e) {
    await page.screenshot({ path: "screens/failure.png", fullPage: true });
    throw e;
  } finally {
    await browser.close();
  }
})();
