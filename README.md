# HelpDesk · Support incident investigation

[Open HelpDesk](https://helpdesk-portfolio.onrender.com/login) · Developed by Pranit Rathod

Can several checkout complaints be traced to the same incident? HelpDesk groups related reports, retrieves a relevant runbook check, and lets a support engineer confirm or dismiss a proposed incident. Updating the evidence changes its revision so stale decisions cannot overwrite a newer investigation.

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

## Customer checkout

Support is free unless an administrator requests a specific charge. Enter a fictional UPI address ending in `@test` or use one of the listed test card numbers with a future expiry and three-digit test CVV. Use `decline@test` for a decline. Payment instrument details stay in the browser. Only the simulated method, ticket and quoted amount are submitted. The server verifies ownership, price and ticket state, locks the ticket and returns the previous receipt on retry.

Paid tickets offer a downloadable PDF. Customers may attach one fictional receipt to a charge, under 4,000,000 bytes and up to ten pages. Attaching a receipt never confirms payment. The demo performs format checks and has no malware scanning service. Use disposable samples only.

## Deployment modes

| Feature | Render portfolio | Docker Compose |
| --- | --- | --- |
| Classification and retrieval | Spring AI EmbeddingModel backed by local Potion (64 dimensions) | Same |
| Incident correlation | Checkout rules and 30-minute window | Also checks indexed similarity for same-customer pairs |
| Cache | Local Redis, 15-minute TTL | Redis service |
| Persistence | H2, resets on restart | MySQL 8.4 with named volume |
| Ticket creation | Transactional journal | Journal and transactional outbox, Kafka consumer |

The writing assistant combines local intent retrieval with English editing rules. Customers review the draft before applying it and can undo it. No external model key is needed. Copilot ranks published articles, falls back to category guidance below the similarity threshold and always prioritizes safety escalation for critical reports. This is retrieval, not generative chat. Without model files the basic portfolio profile falls back to rules.

## Run locally

For the hosted configuration, run `docker build -t helpdesk .` then `docker run --rm -p 127.0.0.1:8080:8080 helpdesk`. For the full stack set DB_PASSWORD in your shell to a unique local password, then run `docker compose up --build`. Open http://localhost:8080/login.

The full stack runs the portfolio and mysql-stream profiles together. Ticket creation writes an outbox row in the same transaction. The relay sends only the ticket ID and deletes the row after Kafka acknowledges it. The consumer loads the report from MySQL and upserts one embedding per ticket. Delivery is at least once. Refresh Investigations after indexing. Similarity queries restrict both tickets to their owner.

Run `mvn -f helpdesk-platform/pom.xml test` with JDK 17+. To include model checks, run `sh deploy/fetch-model.sh /tmp/hd-model` and export TEST_MODEL_PATH=/tmp/hd-model before running Maven.

See [deployment notes](PORTFOLIO.md) for verification and limits.
