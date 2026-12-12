# Deployment notes

Render builds Dockerfile from portfolio/angular-demo. Health check is /actuator/health. Redis binds only to loopback unless a separate Redis host or URL is configured. Render free services can sleep. The hosted application has no external Kafka or MySQL connection by default.

For a hosted full stack, provision an isolated MySQL database and Kafka cluster, set SPRING_PROFILES_ACTIVE=portfolio,mysql-stream and configure DB_URL, DB_USERNAME, DB_PASSWORD and KAFKA_BOOTSTRAP_SERVERS as service secrets. Use TLS and the broker provider’s Spring Kafka authentication settings. Never point the demo at production data. The mysql-stream profile uses Hibernate update and mysql-journal.sql. The optional investigator profile is a separate PostgreSQL and OpenAI configuration and must not be combined with mysql-stream.

## Verify Compose

Log in as agent, open Investigations and refresh after a few seconds. Run the following locally.

```sh
docker compose exec mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -uhelpdesk helpdesk -e "select count(*) from incident_outbox; select count(*) from incident_vectors;"'
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 --describe --group helpdesk-investigation-v1
```

Expect an empty outbox after acknowledgement, one vector per seeded ticket after processing and zero consumer lag once caught up. The outbox and consumer are asynchronous. Check service logs if indexing stalls.

## Limits

These accounts are public demos. Session ownership is ephemeral even with persistent storage. The demo caps total user records at 200 and tickets per workspace at 12. Use disposable local volumes. Compose uses a single broker and a private development network without transport encryption. Payments are simulated.
