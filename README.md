# HelpDesk

A customer support application for reporting issues with purchased products, assigning support tickets and tracking their resolution. I use this project to explore backend design with Spring Boot and how those services are consumed by an Angular frontend.

![HelpDesk overview showing the next SLA deadline and active ticket queue](docs/overview.webp)

## Run locally

The simplest way to run the demo is with Docker.

```sh
docker build -t helpdesk .
docker run --rm -p 8080:8080 helpdesk
```

Open http://localhost:8080.

The demo profile uses an in-memory H2 database and sample data. It does not need MySQL, Kafka or payment credentials. See [deployment notes](PORTFOLIO.md) for the Render configuration.

## What is implemented

- Ticket creation, assignment, status changes and SLA deadlines
- Deadline-ordered support queue and a ticket history showing who acted and when
- Ticket comments with replies
- Service catalog and knowledge-base articles
- Customer feedback and payment gateway abstractions
- Angular dashboard, ticket search and complaint classification

The Docker portfolio runs a 64-dimensional pretrained Potion embedding model inside the JVM. The copilot routes complaints by cosine similarity. The agent investigation board groups checkout reports within 30 minutes, ranks ticket and runbook evidence, and records a human decision against its evidence revision. Redis caches each session-scoped brief for 15 minutes. Log in as `agent` / `agent` to try Investigations. The demo uses an in-memory database and a loopback-only Redis process.

The optional `portfolio,investigator` profile requires PostgreSQL with pgvector, Kafka, Redis and an OpenAI API key. It adds asynchronous indexing through a transactional outbox and Spring AI briefs with validated source IDs. The public portfolio runs local inference. Model weights and vocabulary come from [minishlab/potion-base-2M](https://huggingface.co/minishlab/potion-base-2M), pinned and checked during the Docker build.

## Two-minute demo

1. Open the overview and review the active ticket with the earliest SLA deadline.
2. Assign the ticket to the demo agent, post a follow-up, then mark it resolved.
3. Read the ticket history to see the actors and timestamps. Return to the overview to see the next deadline move up.

The Angular queue sorts active tickets by deadline, then by ID for ties. This client-side sort fits the twelve-ticket session cap. For a larger queue, move the ordering and pagination into the database. In the portfolio profile, the event publisher inserts the history row inside the ticket service transaction. A rollback removes both writes. The history endpoint also checks session ownership before returning any events.

## Backend structure

```text
helpdesk-platform/
  src/main/java/com/pranit/helpdesk/
    controller/     REST endpoints
    dto/            request and response objects
    domain/         JPA entities and business state
    service/        application logic
    repository/     data access
    event/          ticket events
    payment/        gateway adapters
    exception/      API error handling
frontend/           Angular application
helpdesk/           earlier backend implementation
```

The main backend module is `helpdesk-platform`. Ticket requests pass through validation before reaching the service layer. The service calculates the SLA, persists the ticket and publishes a domain event. Payment providers are behind a common interface so the service does not depend directly on a particular gateway.

| Priority | SLA |
| --- | --- |
| Critical | 4 hours |
| High | 8 hours |
| Medium | 24 hours |
| Low | 72 hours |

## API examples

| Method | Endpoint |
| --- | --- |
| POST | `/api/v1/tickets` |
| GET | `/api/v1/tickets/{id}` |
| PATCH | `/api/v1/tickets/{id}/assignee` |
| PATCH | `/api/v1/tickets/{id}/status` |
| POST | `/api/v1/tickets/{id}/comments` |

These are the original backend endpoints. The public demo uses separate session-scoped endpoints under `/api/demo`; original APIs and real payments are blocked in that profile.

## Stack

Java 17, Spring Boot 3.4, Spring Data JPA, Spring Security, MySQL, Kafka, Angular 20, TypeScript and Docker.

## Limitations

The hosted demo is intended for exploration, not production use. Data resets after a server restart, the portfolio event publisher records ticket history in H2, and real payment integrations require separate credentials and testing. The original backend requires an existing MySQL schema and additional security hardening before production deployment.
