# HelpDesk

HelpDesk lets customers report problems and helps support agents spot tickets that may have the same cause.

Imagine three customers report that money left their accounts, but their orders never appeared. A fourth asks about a refund. HelpDesk groups the checkout reports, keeps the refund separate and suggests what to check next. An agent reviews the evidence and decides whether the tickets belong together.

[Open the demo](https://helpdesk-portfolio.onrender.com/login) · Built by Pranit Rathod

## Try it in two minutes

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

## Architecture

The browser runs Angular. One Java 17 Spring Boot application serves the UI and handles API requests. Spring Security checks what each role can do.

```mermaid
flowchart TD
    UI["Angular in the browser"] -->|HTTP| Auth
    subgraph App["Spring Boot application"]
        Auth["Spring Security"] --> Tickets["Ticket management"]
        Auth --> Copilot["AI Copilot"]
        Auth --> Review["Incident investigations"]
        Copilot --> Model["Local Potion model via Spring AI"]
        Review --> Model
    end
    Tickets -->|Tickets and history| DB[("H2 or MySQL")]
    Copilot -->|Published articles| DB
    Review -->|Reports and decisions| DB
    Review -->|Cache summaries| Redis[("Redis")]
    subgraph Stream["Background indexing with Docker Compose"]
        Relay["Outbox relay"] -->|Ticket ID| Kafka["Kafka"]
        Kafka --> Worker["Ticket indexing"]
    end
    DB -.->|Pending IDs in MySQL| Relay
    Worker -.->|Read ticket and save vector| DB
```

### How HelpDesk makes suggestions

- **AI Copilot** identifies the complaint category and priority. It compares the complaint with published support articles and suggests a relevant one. If no article matches closely enough, it gives general guidance for the category. Critical safety reports always take priority.
- **Investigations** looks for checkout reports filed within 30 minutes of the first report. An agent can accept or reject a group. Redis stores the summary for 15 minutes, while the database stores the decision.
- **Docker Compose** adds a similarity check. When a ticket is created, Spring Boot saves the ticket and a pending event together in MySQL. The relay sends the ticket ID to Kafka and removes the event after Kafka confirms receipt. A background worker converts the ticket text into a list of numbers called a vector. HelpDesk compares these vectors to find similar reports.

The relay and worker run inside Spring Boot. Both Docker setups use the local Potion model and require no external AI key.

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
