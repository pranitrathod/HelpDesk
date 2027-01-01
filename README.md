# HelpDesk · Support incident investigation

[Open HelpDesk](https://helpdesk-portfolio.onrender.com/login) · Developed by Pranit Rathod

Can different customers be reporting the same incident? HelpDesk groups related reports, retrieves a relevant runbook check, and lets a support engineer confirm or dismiss a proposed incident. Updating the evidence changes its revision so stale decisions cannot overwrite a newer investigation.

## Try the hosted application

Open Demo directory and select a full name to fill the sign-in form. Sign in with the full name or the email shown beside it. For example, Priya Nair and priya.nair@example.com open the same admin profile from any browser. Sign out to switch roles in the same browser. Demo accounts share a sample-only support queue. Use fictional information only. New customers enter a unique username and email at signup. Existing customers without an email can add one on Overview using their current password. Addresses are sign-in identifiers and mailbox ownership is not verified. Public registration never grants a staff role. Public sample accounts have shared sample tickets across browsers.

| Account | Walkthrough |
| --- | --- |
| Customer · Asha Rao | Review the ₹149 express delivery request on the keyboard ticket. Try Improve with AI on a new ticket. |
| Customer · Kabir Shah | Check a paid delivery request and an order missing after a UPI payment. |
| Customer · Neha Iyer | Check an order that was never confirmed after checkout. |
| Admin · Priya Nair, Arjun Das, Sara Roy | Review the requester, payment state and timeline. Assign an agent or request a specific payment. |
| Agent · Riya Sen, Dev Patel, Meera Joshi, Anil Singh, Zoya Khan | Respond to tickets or review the proposed incident. |

In Investigations, compare Kabir’s and Neha’s reports. Accept the group, select the affected tickets and enter a customer-safe resolution. Each selected customer receives a separate comment. The transaction checks membership and the evidence revision before changing any status. Rejected groups cannot be resolved together.

## How matching works

1. Staff can investigate open tickets from their own workspace. The server checks distinct customer IDs, even if two names happen to match.
2. The local Potion model embeds each title and description once per grouping pass. Reports are processed in timestamp and ticket ID order. A report joins the first compatible group only if every pair falls within 30 minutes and meets the cosine threshold.
3. Missing checkout confirmations use 0.60, duplicate charges 0.75, refunds and declines 0.78, and other reports 0.82. Payment outcomes must match. The server uses these cutoffs as a heuristic. Staff see affected customers, report timing and a suggested next check.
4. The board displays groups spanning at least two customers. If the model is offline, staff can still work on individual tickets. Reviews are versioned and shared resolutions require approval.

This comparison runs on demand and can take quadratic time in a large workspace. For the hosted demo it avoids sending customer reports to an external AI service.

## PostgreSQL

Render runs Spring Boot with `portfolio,postgres,neon` in that order. The Neon profile connects to the `helpdesk` database using TLS with hostname verification. Set `NEON_HOST` to the direct endpoint hostname and supply `NEON_USER` and `NEON_PASSWORD` as service secrets. Hikari keeps at most five connections and releases idle ones. The two-profile `portfolio,postgres` configuration remains available for local PostgreSQL with the HD_DB variables.

To inspect records, open the Neon SQL Editor, choose the helpdesk database and run this read-only query. Each ticket retains its own requester and payment state even after group resolution.

```sql
SELECT t.id, u.name AS customer, t.title, t.status,
       CASE WHEN c.ticket_id IS NULL THEN 'Not requested'
            WHEN c.paid_at IS NULL THEN 'Pending' ELSE 'Paid' END AS payment
FROM tickets t
JOIN app_users u ON u.id = t.requester_id
LEFT JOIN ticket_charges c ON c.ticket_id = t.id
WHERE t.duplicate_of_id IS NULL
ORDER BY t.id DESC
LIMIT 10;
```

All account credentials and roles are stored in `app_users`. Usernames and email addresses are unique case-insensitively. Demo profiles share one sample support queue and never see private customer records. The demo directory shows the seeded names and public sample email addresses. Public signup creates a private customer. Provision a private operator with `HELPDESK_STAFF_USERNAME`, `HELPDESK_STAFF_EMAIL` and `HELPDESK_STAFF_PASSWORD` as private deployment secrets; do not reuse public demo passwords. These are used only when creating a new operator account. The optional email field is null only for migrated accounts without an address; they can add it after signing in.

Existing deployments must apply `deploy/migrations/002-normalize-accounts.sql` in a transaction once before starting this release. It retains ticket IDs, receipts, comments and journals, maps duplicate user IDs to the original account, and marks known redundant seed tickets with `duplicate_of_id`. Active lists exclude those copies. The SQL initializer also enforces foreign keys, ownership, unique identifiers and payment-state checks.

## Customer checkout

Support is free unless an administrator requests a specific charge. Enter a fictional UPI address ending in `@test` or use one of the listed test card numbers with a future expiry and three-digit test CVV. Use `decline@test` for a decline. Payment instrument details stay in the browser. Only the simulated method, ticket and quoted amount are submitted. The server verifies ownership, price and ticket state, locks the ticket and returns the previous receipt on retry.

Paid tickets offer a downloadable PDF. Customers may attach one fictional receipt to a charge, under 4,000,000 bytes and up to ten pages. Attaching a receipt never confirms payment. The demo performs format checks and has no malware scanning service. Use disposable samples only.

## Deployment modes

| Feature | Render portfolio | Docker Compose |
| --- | --- | --- |
| Classification and retrieval | Spring AI EmbeddingModel backed by local Potion (64 dimensions) | Same |
| Incident correlation | Cross-customer embeddings and a 30-minute window | Same |
| Cache | Local Redis, 15-minute TTL | Redis service |
| Persistence | Neon PostgreSQL 16 over verified TLS | MySQL 8.4 with named volume |
| Ticket creation | Transactional journal | Journal and transactional outbox, Kafka consumer |

The writing assistant combines local intent retrieval with English editing rules. Customers review the draft before applying it and can undo it. No external model key is needed. Copilot ranks published articles, falls back to category guidance below the similarity threshold and always prioritizes safety escalation for critical reports. This is retrieval, not generative chat. Without model files the basic portfolio profile falls back to rules.

## Where to start in the code

The hosted app uses the `portfolio` profile. Java packages below are under [com.pranit.helpdesk](helpdesk-platform/src/main/java/com/pranit/helpdesk).

| Change | Start here |
| --- | --- |
| Role access and ticket visibility | `config/PortfolioConfiguration` checks roles. `portfolio/SupportAccessService` scopes queries to the signed-in account or staff workspace. |
| Login and initial screen | `portfolio/AccountService` loads accounts. `controller/PortfolioController` returns the initial data and handles email setup. |
| Tickets and replies | `controller/SupportTicketController` delegates to ticket services. `portfolio/TicketConversation` locks the ticket while appending a reply. |
| Payments and receipts | `controller/TicketPaymentController` handles HTTP requests. `portfolio/TicketPayments` validates the amount and records the result. |
| Incident review | `controller/InvestigationController` delegates grouping and resolution to `portfolio/InvestigationService`. `portfolio/IncidentReviewRepository` stores staff decisions. |
| Website | [frontend/src](frontend/src) contains a component for each screen. `app.component.ts` coordinates navigation. `helpdesk-api.service.ts` handles HTTP and CSRF tokens. |

The investigation response exposes `groupingAvailable`, report details and suggested actions. Model names, similarity scores and cache state stay on the server.

## Run locally

For a disposable local H2 session, run `docker build -t helpdesk .` then `docker run --rm -p 127.0.0.1:8080:8080 helpdesk`. For the full stack set DB_PASSWORD in your shell to a unique local password, then run `docker compose up --build`. Open http://localhost:8080/login.

The full stack runs the portfolio and mysql-stream profiles together. Ticket creation writes an outbox row in the same transaction. The relay sends only the ticket ID and deletes the row after Kafka acknowledges it. The consumer loads the report from MySQL and upserts one embedding per ticket. Delivery is at least once. The optional index remains scoped to the owner. The investigation service compares the current workspace reports directly so indexing delays do not prevent matching.

Run `mvn -f helpdesk-platform/pom.xml test` with JDK 17+. To include model checks, run `sh deploy/fetch-model.sh /tmp/hd-model` and export TEST_MODEL_PATH=/tmp/hd-model before running Maven.

From `frontend`, run `npm ci`, `npm run format:check` and `npm run build`. For the role walkthrough, run `node tests/portfolio-browser.cjs` from the repository root with Playwright and Chrome installed and a fresh local app on port 8080. Set `CHROME_BIN` to use a specific Chromium executable.

The [PostgreSQL integration test](tests/normalized-accounts.py) uses a separate local instance on port 8081. Follow its setup instructions with a disposable database. Both walkthroughs create records and resolve tickets.

See [deployment notes](PORTFOLIO.md) for verification and limits.
