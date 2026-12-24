# event

## Why this package exists

Ticket event contract and non-portfolio Kafka publisher. The portfolio profile uses TicketJournal instead.

## How it fits into HelpDesk

```mermaid
flowchart TD
    TicketService --> TicketEventPublisher --> KafkaTicketEventPublisher --> Kafka
```

## Key classes

TicketEvent, TicketEventPublisher, KafkaTicketEventPublisher
