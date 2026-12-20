# HelpDesk

HelpDesk tracks support tickets from submission to resolution. When several customers report the same checkout issue, it groups their tickets and suggests what an agent should check first.

[Try the live demo](https://helpdesk-portfolio.onrender.com/login) · Built by Pranit Rathod

Sign in with `agent` as both username and password, then open **Investigations**. You can also use `customer` or `admin` for both fields. Each login has its own sample tickets.

## Architecture

[![Angular calls the Spring Boot API. MySQL stores tickets, Redis caches summaries, and Kafka delivers ticket IDs for background indexing.](docs/architecture.svg)](docs/architecture.svg)

## Run locally

From the repository root, run these two Docker commands.

```sh
docker build -t helpdesk .
docker run --rm -p 127.0.0.1:8080:8080 helpdesk
```

Open [localhost:8080/login](http://localhost:8080/login). This demo uses H2 and skips Kafka.

[Full setup with MySQL and Kafka](PORTFOLIO.md#docker-compose-setup) · [Backend tests](PORTFOLIO.md#run-the-backend-tests)
