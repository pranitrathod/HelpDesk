# HelpDesk backend

[Project overview and Docker quick start](../README.md) · [Angular client](../frontend/README.md) · [Database and deployment](../PORTFOLIO.md)

This module runs the HelpDesk website on **Java 17 and Spring Boot 3.4**. The `portfolio` profile serves the sign-in page, Angular assets and session-authenticated API. The hosted service adds `postgres,neon` for persistence. The API used by this website lives under `/api/demo`.

## Run from source

For the complete application in one container, use the [Docker quick start](../README.md#run-locally). For Java development, install JDK 17, Maven 3.9 and Node.js 22.12+ with npm. Start in the repository root.

```sh
cd frontend
npm ci
npm run build
cd ../helpdesk-platform
mvn spring-boot:run -Dspring-boot.run.profiles=portfolio -Dspring-boot.run.arguments=--spring.web.resources.static-locations=file:../frontend/dist/helpdesk/browser/
```

Open [localhost:8080/login](http://localhost:8080/login). This starts a fresh H2 database. Rebuild Angular after editing the UI and refresh the page. The [frontend guide](../frontend/README.md) includes a watch command.

**Local matching model.** Docker includes the model. For source development, run these commands in a POSIX shell from the repository root **before** starting Maven in that shell. The download script uses `curl` and `sha256sum`.

```sh
export HELPDESK_MODEL_PATH="$HOME/.cache/helpdesk/potion"
sh deploy/fetch-model.sh "$HELPDESK_MODEL_PATH"
```

With `HELPDESK_MODEL_PATH` unset, editing rules and ticket management remain available. Staff can review individual tickets, while automatic grouping is unavailable.

## API and authorization

[PortfolioConfiguration](src/main/java/com/pranit/helpdesk/config/PortfolioConfiguration.java) checks the role for each route. [SupportAccessService](src/main/java/com/pranit/helpdesk/portfolio/SupportAccessService.java) checks ticket ownership and workspace membership. A ticket outside the caller's scope returns `404`.

After form login, `GET /api/demo/bootstrap` returns the user's role, visible tickets, reference data, charges and CSRF token. The client sends the session cookie and `X-CSRF-TOKEN` on writes. Paths below are relative to `/api/demo`.

| Operation | Endpoint | Access |
| --- | --- | --- |
| Suggest wording or create a ticket | `POST /draft`, `POST /tickets` | Customer |
| Read the timeline and conversation | `GET /tickets/{id}/history`, `GET /tickets/{id}/comments` | Owner or staff in scope |
| Comment or reply | `POST /tickets/{id}/comments` | Owner or staff in scope |
| Assign an agent or request a charge | `PATCH /tickets/{id}/assign`, `POST /tickets/{id}/charge` | Admin |
| Change status or request guidance | `PATCH /tickets/{id}/status`, `POST /intelligence` | Agent or admin |
| Review related reports | `GET /investigations`, `POST /investigations/review` | Agent or admin |
| Resolve accepted reports | `POST /investigations/resolve` | Agent or admin |
| Complete checkout or upload a receipt | `POST /payments`, `POST /tickets/{id}/proof` | Customer who owns the ticket |
| Download a receipt or attachment | `GET /tickets/{id}/receipt`, `GET /tickets/{id}/proof` | Owner or staff in scope |

## Transaction boundaries

| Operation | Guarantee | Implementation |
| --- | --- | --- |
| Ticket creation | A customer-scoped `Idempotency-Key` returns the original ticket on retry. Reusing the key for different content returns `409`. The server assigns priority. | [RetrySafeTicketCreator](src/main/java/com/pranit/helpdesk/portfolio/RetrySafeTicketCreator.java) |
| Replies | A row lock protects the comment count and insert for one ticket. A reply must reference a comment on that ticket. | [TicketConversation](src/main/java/com/pranit/helpdesk/portfolio/TicketConversation.java) |
| Checkout | The server locks the ticket, verifies ownership and amount, and returns an existing receipt on a paid retry. Uploading a PDF leaves the payment state unchanged. | [TicketPayments](src/main/java/com/pranit/helpdesk/portfolio/TicketPayments.java) |
| History | Ticket events and their actor IDs are recorded in the same transaction as the business operation. | [TicketJournal](src/main/java/com/pranit/helpdesk/portfolio/TicketJournal.java) |

## Incident review

[IncidentCorrelation](src/main/java/com/pranit/helpdesk/portfolio/IncidentCorrelation.java) compares active reports in the staff workspace. Every pair in a proposed group must have compatible topics, fall within 30 minutes and meet the topic's similarity cutoff. The group must include at least two customers. A declined payment and a successful payment with a missing order stay separate.

[InvestigationService](src/main/java/com/pranit/helpdesk/portfolio/InvestigationService.java) recomputes the evidence revision before resolving a group. The revision includes ticket details and the referenced FAQ. This protects staff from applying an old decision after the evidence changes.

```mermaid
sequenceDiagram
    participant Staff as Agent or admin
    participant App as Investigation service
    participant DB as PostgreSQL
    Staff->>App: Submit revision, ticket IDs and reply
    App->>DB: Lock workspace and check approval
    App->>DB: Lock selected tickets in ID order
    App->>App: Recheck scope, membership and revision
    alt Current evidence and accepted group
        App->>DB: Save replies, statuses and history together
        DB-->>App: Commit
        App-->>Staff: Tickets resolved
    else Evidence changed or approval missing
        App->>DB: Roll back
        App-->>Staff: Conflict, refresh the investigation
    end
```

Redis caches the suggested brief for 15 minutes per revision. Approval and resolution always use database records. The optional Kafka index runs independently of this check.

## Tests

Run from the repository root. Set `TEST_MODEL_PATH` to the downloaded model directory to include matching tests.

```sh
TEST_MODEL_PATH="$HELPDESK_MODEL_PATH" mvn -f helpdesk-platform/pom.xml test
```

The [PostgreSQL integration test](../tests/normalized-accounts.py) uses a fresh local instance on port 8081 with the test operator defined in its header. It creates users, resolves a group and exercises checkout. Use a disposable database. The [browser suite](../frontend/README.md#browser-tests) covers the deployed API contract through the UI.
