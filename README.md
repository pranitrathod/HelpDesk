# HelpDesk · Support incident investigation

[Open HelpDesk](https://helpdesk-portfolio.onrender.com/login) · Developed by Pranit Rathod

Can different customers be reporting the same incident? HelpDesk groups related reports, retrieves a relevant runbook check, and lets a support engineer confirm or dismiss a proposed incident. Updating the evidence changes its revision so stale decisions cannot overwrite a newer investigation.

## Try the hosted application

Open Demo directory and select a full name to fill the sign-in form. The full name is the username. Sign out to switch roles in the same browser. Each browser gets its own demo workspace. Use fictional information only. Sign up creates a customer account. Public registration never grants a staff role.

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
3. Missing checkout confirmations use 0.60, duplicate charges 0.75, refunds and declines 0.78, and other reports 0.82. Payment outcomes must match. These are heuristic cutoffs. The displayed minimum measures similarity, not the probability of a common cause.
4. The board displays groups spanning at least two customers. If the model is offline, staff can still work on individual tickets. Reviews are versioned and shared resolutions require approval.

This comparison runs on demand and can take quadratic time in a large workspace. For the hosted demo it avoids sending customer reports to an external AI service.

## PostgreSQL

Render uses the `portfolio,postgres` profiles. Configure `HD_DB_HOST`, `HD_DB_PORT`, `HD_DB_NAME`, `HD_DB_USER` and `HD_DB_PASSWORD` with private database references as shown in render.yaml. Start with an empty database. Hibernate updates entity tables and the SQL scripts create auxiliary tables if missing.

Customer registrations use password hashes in `customer_accounts`. The `workspace_members` table connects logins to `app_users`. Inspect `tickets`, `ticket_journal`, `ticket_charges` and `incident_reviews` for workflow data. The browser holds a 30-day workspace cookie for sample accounts. Registered customers can sign in again on a different browser to see their own tickets. Restarting the app clears sessions but keeps database records. The free Render database has a separate expiry date.

## Customer checkout

Support is free unless an administrator requests a specific charge. Enter a fictional UPI address ending in `@test` or use one of the listed test card numbers with a future expiry and three-digit test CVV. Use `decline@test` for a decline. Payment instrument details stay in the browser. Only the simulated method, ticket and quoted amount are submitted. The server verifies ownership, price and ticket state, locks the ticket and returns the previous receipt on retry.

Paid tickets offer a downloadable PDF. Customers may attach one fictional receipt to a charge, under 4,000,000 bytes and up to ten pages. Attaching a receipt never confirms payment. The demo performs format checks and has no malware scanning service. Use disposable samples only.

## Deployment modes

| Feature | Render portfolio | Docker Compose |
| --- | --- | --- |
| Classification and retrieval | Spring AI EmbeddingModel backed by local Potion (64 dimensions) | Same |
| Incident correlation | Cross-customer embeddings and a 30-minute window | Same |
| Cache | Local Redis, 15-minute TTL | Redis service |
| Persistence | PostgreSQL 16 on a private Render connection | MySQL 8.4 with named volume |
| Ticket creation | Transactional journal | Journal and transactional outbox, Kafka consumer |

The writing assistant combines local intent retrieval with English editing rules. Customers review the draft before applying it and can undo it. No external model key is needed. Copilot ranks published articles, falls back to category guidance below the similarity threshold and always prioritizes safety escalation for critical reports. This is retrieval, not generative chat. Without model files the basic portfolio profile falls back to rules.

## Run locally

For a disposable local H2 session, run `docker build -t helpdesk .` then `docker run --rm -p 127.0.0.1:8080:8080 helpdesk`. For the full stack set DB_PASSWORD in your shell to a unique local password, then run `docker compose up --build`. Open http://localhost:8080/login.

The full stack runs the portfolio and mysql-stream profiles together. Ticket creation writes an outbox row in the same transaction. The relay sends only the ticket ID and deletes the row after Kafka acknowledges it. The consumer loads the report from MySQL and upserts one embedding per ticket. Delivery is at least once. The optional index remains scoped to the owner. Investigations compares the current workspace reports directly so indexing delays do not prevent matching.

Run `mvn -f helpdesk-platform/pom.xml test` with JDK 17+. To include model checks, run `sh deploy/fetch-model.sh /tmp/hd-model` and export TEST_MODEL_PATH=/tmp/hd-model before running Maven.

See [deployment notes](PORTFOLIO.md) for verification and limits.
