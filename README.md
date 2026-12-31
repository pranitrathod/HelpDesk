# HelpDesk · Support incident investigation

[Open HelpDesk](https://helpdesk-portfolio.onrender.com/login) · Developed by Pranit Rathod

Can several checkout complaints be traced to the same incident? HelpDesk groups related reports, retrieves a relevant runbook check, and lets a support engineer confirm or dismiss a proposed incident. Updating the evidence changes its revision so stale decisions cannot overwrite a newer investigation.

## Try the hosted application

Select a demo role and sign in. Use fictional data. Sign out and choose another role in the same browser to keep working on the same tickets. A separate browser gets a separate workspace.

| Account | Walkthrough |
| --- | --- |
| agent | Open Investigations, compare the proposed checkout group with the separate refund, then save a review. |
| customer | Try Improve with AI on a ticket description. Submit it and find the latest ticket in the SLA queue. |
| admin | Review an incident, open a linked report and assign the ticket. |

Spring Security enforces role permissions on the server. These shared demo accounts do not grant access to anyone else's tickets. The UI is Angular, the API uses Java 17 and Spring Boot, and the Docker build verifies the pinned Potion model checksums.

## Customer checkout

Payments offers one optional device diagnosis per active ticket. The server checks ticket ownership and catalog price, then locks the ticket during confirmation. Repeated confirmations return the existing receipt. Choose Test decline to try a failure, then retry with simulated UPI or Visa. No provider is called. Receipts expire with the demo workspace.

## Deployment modes

| Feature | Render portfolio | Docker Compose |
| --- | --- | --- |
| Classification and retrieval | Spring AI EmbeddingModel backed by local Potion (64 dimensions) | Same |
| Incident correlation | Checkout rules and 30-minute window | Also requires indexed vector similarity |
| Cache | Local Redis, 15-minute TTL | Redis service |
| Persistence | H2, resets on restart | MySQL 8.4 with named volume |
| Ticket creation | Transactional journal | Journal and transactional outbox, Kafka consumer |

No external model key is needed. Copilot ranks published articles, falls back to category guidance below the similarity threshold and always prioritizes safety escalation for critical reports. This is retrieval, not generative chat. Without model files the basic portfolio profile falls back to rules.

## Run locally

For the hosted configuration, run `docker build -t helpdesk .` then `docker run --rm -p 127.0.0.1:8080:8080 helpdesk`. For the full stack set DB_PASSWORD in your shell to a unique local password, then run `docker compose up --build`. Open http://localhost:8080/login.

The full stack runs the portfolio and mysql-stream profiles together. Ticket creation writes an outbox row in the same transaction. The relay sends only the ticket ID and deletes the row after Kafka acknowledges it. The consumer loads the report from MySQL and upserts one embedding per ticket. Delivery is at least once. Refresh Investigations after indexing. Similarity queries restrict both tickets to their owner.

Run `mvn -f helpdesk-platform/pom.xml test` with JDK 17+. To include model checks, run `sh deploy/fetch-model.sh /tmp/hd-model` and export TEST_MODEL_PATH=/tmp/hd-model before running Maven.

See [deployment notes](PORTFOLIO.md) for verification and limits.
