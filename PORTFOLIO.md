# Deployment notes

Render builds Dockerfile from portfolio/angular-demo. Health check is /actuator/health. Redis binds only to loopback unless a separate Redis host or URL is configured. Render free services can sleep. The hosted application has no external Kafka or MySQL connection by default.

For a hosted full stack, provision an isolated MySQL database and Kafka cluster, set SPRING_PROFILES_ACTIVE=portfolio,mysql-stream and configure DB_URL, DB_USERNAME, DB_PASSWORD and KAFKA_BOOTSTRAP_SERVERS as service secrets. Use TLS and the broker provider’s Spring Kafka authentication settings. Never point the demo at production data. The mysql-stream profile uses Hibernate update and mysql-journal.sql. The optional investigator profile is a separate PostgreSQL and OpenAI configuration and must not be combined with mysql-stream.

## Docker Compose setup

Run these commands from the repository root with Docker Compose installed and port 8080 free. Set a unique local database password in your terminal.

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

## Verify Compose

Log in as agent, open Investigations and refresh after a few seconds. Run the following locally.

```sh
docker compose exec mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -uhelpdesk helpdesk -e "select count(*) from incident_outbox; select count(*) from incident_vectors;"'
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 --describe --group helpdesk-investigation-v1
```

Expect an empty outbox after acknowledgement, one vector per seeded ticket after processing and zero consumer lag once caught up. The outbox and consumer are asynchronous. Check service logs if indexing stalls.

## Limits

These accounts are public demos. Session ownership is ephemeral even with persistent storage. The demo caps total user records at 200 and tickets per workspace at 12. Use disposable local volumes. Compose uses a single broker and a private development network without transport encryption. Payments are simulated.

## How investigations work

![Three checkout tickets arrive within 30 minutes and go to an agent for review. A refund request stays separate.](docs/incident-flow.svg)

Sign in with **agent** as both the username and password.

1. Open **Investigations** and select **Refresh evidence**.
2. Compare the checkout reports with the separate refund ticket. Read the suggested check from the support guide.
3. Add a note and choose **Accept grouping** or **Reject grouping**. If the evidence changes before you save, refresh and review it again.

### Three engineering decisions

- **Keep ticket creation independent of Kafka.** Spring Boot saves the ticket and a pending event in one MySQL transaction. A background task sends the ticket ID to Kafka and removes the event only after acknowledgement. If delivery fails, the event stays available for retry.
- **Keep the evidence current.** Each proposed group has a revision. If the evidence changes while an agent is reviewing it, the server rejects the outdated decision and asks the agent to refresh.
- **Keep AI suggestions grounded in support guides.** Copilot uses a local model to find relevant published articles. If the match is weak, it gives general guidance for the category. Critical safety reports always take priority. Neither Docker setup needs an external AI key.
