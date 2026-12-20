# HelpDesk

HelpDesk helps support agents spot when several customers may be reporting the same problem. It suggests which tickets belong together and what to check next. **The agent makes the final decision.**

[Try the live demo](https://helpdesk-portfolio.onrender.com/login) · [Architecture](#architecture) · [Run locally](#run-locally) · Built by Pranit Rathod

## Architecture

Follow the blue arrows from Angular through Spring Security to the API. The green arrows show how a new ticket reaches Kafka and how the worker saves its vector back to MySQL.

[![Angular calls the Spring Boot API. MySQL stores records, Kafka delivers ticket IDs for indexing, and Redis caches summaries.](docs/architecture.svg)](docs/architecture.svg)

The controllers, services, relay and worker run in **one Java 17 Spring Boot application**. All API routes shown start with `/api/demo`. The quick demo uses H2 instead of MySQL and skips Kafka indexing.

### Three engineering decisions

- **Keep ticket creation independent of Kafka.** Spring Boot saves the ticket and a pending event in one MySQL transaction. A background task sends the ticket ID to Kafka and removes the event only after acknowledgement. If delivery fails, the event stays available for retry.
- **Keep the evidence current.** Each proposed group has a revision. If the evidence changes while an agent is reviewing it, the server rejects the outdated decision and asks the agent to refresh.
- **Keep AI suggestions grounded in support guides.** Copilot uses a local model to find relevant published articles. If the match is weak, it gives general guidance for the category. Critical safety reports always take priority. Neither Docker setup needs an external AI key.

## Try it in two minutes

![Three checkout tickets arrive within 30 minutes and go to an agent for review. A refund request stays separate.](docs/incident-flow.svg)

Sign in with **agent** as both the username and password.

1. Open **Investigations** and select **Refresh evidence**.
2. Compare the checkout reports with the separate refund ticket. Read the suggested check from the support guide.
3. Add a note and choose **Accept grouping** or **Reject grouping**. If the evidence changes before you save, refresh and review it again.

You can also try these accounts. Each login gets its own sample tickets, so switching roles starts a separate workspace. Use fictional data only.

| Username | Password | What to try |
| --- | --- | --- |
| customer | customer | Open **AI Copilot** and enter “I was charged twice for one payment.” Then create a ticket and check its deadline. |
| agent | agent | Review related tickets and update ticket status. |
| admin | admin | Assign a ticket to an agent and check its history. |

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
