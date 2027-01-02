# Deployment and storage

[Project overview](README.md) · [Java backend](helpdesk-platform/README.md) · [Angular client](frontend/README.md)

| Environment | Spring profiles in order | Data store | Additional services |
| --- | --- | --- | --- |
| [Quick start](README.md#run-locally) | `portfolio` | In-memory H2 | Redis in the container |
| [Local PostgreSQL](#local-postgresql) | `portfolio,postgres` | PostgreSQL | Redis in the app container |
| [Hosted site](https://helpdesk-portfolio.onrender.com/login) | `portfolio,postgres,neon` | Neon PostgreSQL | Redis in the Render container |
| [Docker Compose](#optional-mysql-and-kafka-stack) | `portfolio,mysql-stream` | MySQL 8.4 | Redis and Kafka containers |

## Local PostgreSQL

Use a dedicated database. The application updates tables and initializes the sample workspace on first startup. If you already have PostgreSQL, provide the five `HD_DB_*` variables in [application-postgres.yml](helpdesk-platform/src/main/resources/application-postgres.yml) and activate `portfolio,postgres`.

For a self-contained setup, build `helpdesk:local` as shown in the [quick start](README.md#run-locally) and stop any other instance using port 8080. Run these commands once in Bash. Choose a local password when prompted.

```bash
read -rsp "Local database password: " POSTGRES_PASSWORD
echo
export POSTGRES_PASSWORD
export HD_DB_PASSWORD="$POSTGRES_PASSWORD"

docker network create helpdesk-net
docker run -d --name helpdesk-db --network helpdesk-net \
  -e POSTGRES_DB=helpdesk -e POSTGRES_USER=helpdesk -e POSTGRES_PASSWORD \
  -v helpdesk-pgdata:/var/lib/postgresql/data postgres:16
```

Run `docker exec helpdesk-db pg_isready -U helpdesk -d helpdesk` until it reports that the database is accepting connections. Start the app in the same shell.

```bash
docker run -d --name helpdesk-app --network helpdesk-net \
  -p 127.0.0.1:8080:8080 -e SPRING_PROFILES_ACTIVE=portfolio,postgres \
  -e HD_DB_HOST=helpdesk-db -e HD_DB_PORT=5432 -e HD_DB_NAME=helpdesk \
  -e HD_DB_USER=helpdesk -e HD_DB_PASSWORD helpdesk:local
unset POSTGRES_PASSWORD HD_DB_PASSWORD
```

Open [localhost:8080/login](http://localhost:8080/login). Use `docker logs helpdesk-app` to diagnose startup. Stop both containers with `docker stop helpdesk-app helpdesk-db`. To resume, run `docker start helpdesk-db`, check readiness, then run `docker start helpdesk-app`. Records persist in the `helpdesk-pgdata` volume.

## Render and Neon

[render.yaml](render.yaml) selects the `portfolio/angular-demo` branch and the root [Dockerfile](Dockerfile). The build packages Angular in the Spring Boot JAR and verifies the local model files. [start.sh](deploy/start.sh) starts Redis on loopback unless an external Redis host or URL is configured.

Set `NEON_HOST` to the direct endpoint hostname and provide `NEON_USER` and `NEON_PASSWORD` as service secrets. The [Neon profile](helpdesk-platform/src/main/resources/application-neon.yml) connects to the `helpdesk` database over TLS with hostname verification. The health endpoint excludes the database probe in this mode. Verify database access separately with a signed-in request.

Public registration creates customers. To provision a private admin, set `HELPDESK_STAFF_USERNAME`, `HELPDESK_STAFF_EMAIL` and `HELPDESK_STAFF_PASSWORD` as secrets before startup. These settings create a new account if the username is available. Changing them does not reset an existing password. Demo staff can access only the shared demo workspace.

### Inspect ticket ownership and payment status

In the Neon SQL Editor, select the `helpdesk` database. This read-only query lists the ten newest nonduplicate tickets, including those without a payment request.

```sql
SELECT t.id, u.name AS customer, t.title, t.status,
       CASE WHEN c.ticket_id IS NULL THEN 'Not requested'
            WHEN c.paid_at IS NULL THEN 'Pending'
            ELSE 'Paid' END AS payment
FROM tickets t
JOIN app_users u ON u.id = t.requester_id
LEFT JOIN ticket_charges c ON c.ticket_id = t.id AND c.customer_id = t.requester_id
WHERE t.duplicate_of_id IS NULL
ORDER BY t.created_at DESC, t.id DESC
LIMIT 10;
```

### Existing databases

The [account normalization migration](deploy/migrations/002-normalize-accounts.sql) applies only to the legacy schema with `workspace_members`. Skip it on fresh or already migrated databases. For an upgrade, back up the database, pause writes and run it once in a transaction before starting the new version. It remaps duplicate demo identities and preserves ticket IDs and history. [PostgreSQL constraints](helpdesk-platform/src/main/resources/postgres-integrity.sql) enforce unique account identifiers and ticket ownership.

## Optional MySQL and Kafka stack

The [Compose file](compose.yaml) defines a separate local environment for event processing. Set `DB_PASSWORD` in your shell to a development password, then run `docker compose up --build` from the repository root. Use the same password on restarts with the existing MySQL volume. Stop with `docker compose down` to keep the named volumes.

A ticket creation transaction also inserts an outbox row. The relay publishes the ticket ID to `helpdesk.investigation.ticket-created.v1` and removes the row after Kafka acknowledges it. The consumer reads the ticket from MySQL and indexes it by ID. The investigation screen compares current reports directly, so it can operate while the consumer catches up.

```sh
docker compose exec mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -uhelpdesk helpdesk -e "select count(*) from incident_outbox; select count(*) from incident_vectors;"'
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 --describe --group helpdesk-investigation-v1
```

After processing completes, the outbox and consumer lag should reach zero. This configuration uses a single development broker and unencrypted internal connections.

## Application limits

The website permits 12 nonduplicate tickets per requester and checks a 20-comment limit on direct replies and comments. Checkout is simulated. A customer may attach one PDF per charge, under 4,000,000 bytes and up to ten pages. Receipt validation checks the file format and size. It does not scan for malware.
