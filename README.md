# HelpDesk

HelpDesk is a ticketing application for customers, support agents and administrators. Customers report problems and track replies. Support teams assign tickets, investigate related complaints and record how each issue was resolved.

[Open the demo](https://helpdesk-portfolio.onrender.com/login) · [Try each role](#try-each-role) · [Run locally](#run-locally) · Built by Pranit Rathod

## How the project works

Follow a missing UPI order from sign-in to closure. Read the numbered steps down the left. The right side shows what happens on a retry, how Kafka processes a new ticket and when an agent can investigate related reports.

[![End-to-end ticket flow from login, optional Copilot guidance and ticket creation through assignment, investigation, comments, resolution and closure.](docs/architecture.svg)](docs/architecture.svg)

## How a request moves through the system

Angular sends requests to one Java 17 Spring Boot application. Spring Security checks the session, role and CSRF token for changes. The backend verifies that the ticket belongs to the current workspace.

| User action | API under `/api/demo` | What happens next |
| --- | --- | --- |
| Sign in | `GET /bootstrap` | Angular receives the role, sample tickets, service catalog, published guides and CSRF token. |
| Ask Copilot | `POST /intelligence` | Spring AI uses the local Potion model to classify the complaint and find a guide. Rules set priority and flag safety issues. The customer still decides whether to submit. |
| File a ticket | `POST /tickets` | Spring Boot checks the retry key, saves the ticket and history, then returns the ticket ID and deadline. Critical tickets get 4 hours, high 8, medium 24 and low 72. |
| Assign an agent | `PATCH /tickets/{id}/assign` | An admin assigns the workspace agent. The ticket moves to `IN_PROGRESS`. |
| Discuss the issue | `GET` or `POST /tickets/{id}/comments` | Users can read comments or reply within the same ticket. |
| Find related reports | `GET /investigations` | HelpDesk groups checkout reports and suggests a check from the support guide. Redis caches the summary for 15 minutes. |
| Review a group | `POST /investigations/review` | An agent or admin accepts or rejects the group. If the evidence changed, the API returns `409 Conflict` and asks for a refresh. |
| Update or close | `PATCH /tickets/{id}/status` | Spring Boot validates the change and records it. A ticket cannot go directly from `OPEN` to `CLOSED`. |
| Check the timeline | `GET /tickets/{id}/history` | Angular displays creation, assignment, comment and status events. |

### What happens in the background?

The **quick demo** uses H2 and groups checkout reports by workflow and time. The **Docker Compose setup** adds MySQL and Kafka so HelpDesk can also compare the meaning of reports.

1. Spring Boot saves the ticket, its history and a pending event in one MySQL transaction. The customer can see the ticket before indexing finishes.
2. A background task sends only the ticket ID to Kafka. It removes the pending event after Kafka confirms delivery. If the send fails, the task can retry.
3. A consumer in the same Spring Boot app reads the ticket from MySQL. Potion converts its text into a vector, a list of numbers used to compare reports. The consumer skips tickets it has already indexed.
4. When an agent opens **Investigations**, the app checks the workspace, checkout workflow, 30-minute window and vector similarity. The agent decides whether the reports belong together.

The **Payments** screen simulates checkout in the browser. It never charges a customer or verifies a real bank transaction.

## Try each role

Each demo login starts a separate workspace with sample tickets. Use fictional data. Use the sample tickets in each role to try that part of the workflow.

| Username | Password | What to try |
| --- | --- | --- |
| customer | customer | Ask Copilot about a missing UPI order. Create a ticket, check its deadline and add a comment. |
| admin | admin | Open a sample ticket, assign it and check the history for the change. |
| agent | agent | Open **Investigations**, refresh the evidence and review the checkout group. Return to **Tickets** to record a reply, resolve the issue and close the ticket. |

## Run locally

Install Docker Desktop or Docker Engine with Compose. Run the commands from the repository root. Choose one setup at a time because both use port 8080.

### Quick demo

Use this setup to explore the app. It runs in one container with Redis and an in-memory H2 database. Restarting the container clears the data.

```sh
docker build -t helpdesk .
docker run --rm -p 127.0.0.1:8080:8080 helpdesk
```

Open [localhost:8080/login](http://localhost:8080/login) and sign in as **agent**. Press Ctrl+C in the terminal to stop the app.

### Full setup with MySQL, Kafka and Redis

Use this setup to try background indexing. Set a unique local database password in your terminal.

**Windows PowerShell**

```powershell
$env:DB_PASSWORD = Read-Host "Enter a local database password"
docker compose up --build
```

**Bash**

```bash
read -rsp "Enter a local database password: " DB_PASSWORD
export DB_PASSWORD
docker compose up --build
```

Open [localhost:8080/login](http://localhost:8080/login). If the investigation is empty, wait a few seconds for indexing and select **Refresh evidence**.

Press Ctrl+C, then run `docker compose down` to stop the services. MySQL keeps its data in a Docker volume. Each new demo session still gets a separate workspace.

## Run the backend tests

With JDK 17 or later and Maven installed, run the following command from the repository root.

```sh
mvn -f helpdesk-platform/pom.xml test
```

Tests that need the local model are skipped unless you set `TEST_MODEL_PATH`. To include them, run these commands in Bash or Git Bash.

```bash
export TEST_MODEL_PATH="$(mktemp -d)"
sh deploy/fetch-model.sh "$TEST_MODEL_PATH" && mvn -f helpdesk-platform/pom.xml test
```

## Where to find the code

| Start here | What it contains |
| --- | --- |
| [Angular frontend](frontend/src/) | Screens, forms and API calls |
| [Spring Boot backend](helpdesk-platform/src/main/java/com/pranit/helpdesk/) | Controllers, services, database access and security |
| [Investigation code](helpdesk-platform/src/main/java/com/pranit/helpdesk/portfolio/) | Complaint routing, ticket grouping, summaries and indexing |
| [Backend tests](helpdesk-platform/src/test/java/com/pranit/helpdesk/portfolio/) | Access checks, review decisions, model responses and retries |
| [Deployment notes](PORTFOLIO.md) | Demo limits and commands to verify Kafka and MySQL |
