# HelpDesk

[Open the live app](https://helpdesk-portfolio.onrender.com/login) · [Run locally](#run-locally) · [Architecture](#architecture) · [Backend](helpdesk-platform/README.md) · [Frontend](frontend/README.md)

HelpDesk is a support platform for product issues, order problems and payment disputes. Customers track each request in a private conversation. Support teams manage assignments, service deadlines and related incidents in one queue.

When several customers report a successful payment with no order confirmation, HelpDesk can flag the reports as one possible incident. An agent reviews the evidence, selects the affected tickets and sends a shared resolution. Each customer sees the reply in their own ticket. Payment records and conversation histories stay separate.

## Run locally

Install Git and start Docker Desktop or Docker Engine. Run these commands in a terminal. The first build downloads the application dependencies and the matching model.

```sh
git clone https://github.com/pranitrathod/HelpDesk.git
cd HelpDesk
docker build -t helpdesk:local .
docker run --rm --name helpdesk-local -p 127.0.0.1:8080:8080 helpdesk:local
```

Open **[localhost:8080/login](http://localhost:8080/login)** once the [health endpoint](http://localhost:8080/actuator/health) reports `UP`. The image includes the website, Java application, local model and Redis. This setup uses an in-memory H2 database and needs no API keys.

- **Sign in** through **Demo directory**. Select a name to fill in the credentials, then choose **Sign in**.
- **Stop** with `Ctrl+C`. A new container starts with fresh sample records. For persistent storage, see [PostgreSQL setup](PORTFOLIO.md#local-postgresql).
- **If port 8080 is busy**, change the mapping to `127.0.0.1:8081:8080` and open [localhost:8081/login](http://localhost:8081/login).

## Workspaces and access

| Role | Example account | Available actions |
| --- | --- | --- |
| Customer | Asha Rao | Open tickets, improve descriptions, reply to staff, track status and download receipts. |
| Agent | Riya Sen | Review the SLA queue, respond to customers, investigate related reports and resolve tickets. |
| Admin | Priya Nair | Manage the support queue, assign agents, request a payment and review incident decisions. |

Demo accounts share a sample workspace. Keep personal information out of shared tickets. **Sign up** creates a separate customer account accessible by username or email. Demo agents and admins cannot see these private tickets.

Checkout is simulated. Only the customer who owns a payment request can complete it. The payment screen lists accepted test card numbers and UPI IDs. No funds move.

## Architecture

[![HelpDesk hosted architecture. Angular calls a Spring Boot service on Render. The service runs the local matching model, caches investigation briefs in Redis and stores records in Neon PostgreSQL.](docs/helpdesk-architecture.svg)](docs/helpdesk-architecture.svg)

Spring Boot serves the Angular build and the API from one origin. Spring Security checks the signed-in role, and the application limits ticket access to the owner or the appropriate staff workspace.

- **Incident detection** compares active tickets from different customers within a 30-minute window. Staff confirm each proposed group. The server rechecks the evidence before committing a shared resolution.
- **Persistence** keeps accounts, tickets, comments, decisions and payment records in PostgreSQL. Redis caches investigation summaries for 15 minutes. Losing a cached summary does not remove a ticket or a decision.
- **Writing assistance** combines local text matching with editing rules. Customers can review and undo suggested wording before submitting a ticket.

## Project documentation

| Guide | Contents |
| --- | --- |
| [Java backend](helpdesk-platform/README.md) | API access, business rules, database transactions and integration tests |
| [Angular frontend](frontend/README.md) | Local development, screen components, API client and browser tests |
| [Deployment and storage](PORTFOLIO.md) | Neon, local PostgreSQL, optional MySQL and Kafka stack, database checks |
| [Continuous integration](.github/workflows/portfolio-smoke.yml) | Java tests, Docker build, API checks and browser verification |

Development happens on `main`. Render deploys the tested revision from `portfolio/angular-demo`. The [Dockerfile](Dockerfile) builds `frontend/` and `helpdesk-platform/`. The older `Old-helpdesk-impl/` module is separate.

Developed by [Pranit Rathod](https://github.com/pranitrathod).
