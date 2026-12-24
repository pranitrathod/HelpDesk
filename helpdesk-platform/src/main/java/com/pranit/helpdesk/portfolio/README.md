# portfolio

## Why this package exists

Incident intelligence and reliability: retry-safe creation, event journal, background indexing, complaint analysis and human review.

## How it fits into HelpDesk

```mermaid
flowchart TD
    Customer --> RetrySafeTicketCreator --> TicketJournal --> Outbox --> SemanticIndex --> Kafka --> Consumer --> SupportEmbeddings
    Agent --> InvestigationService --> IncidentCorrelation
    InvestigationService --> IncidentBriefs --> Redis
    IntelligenceController --> SupportEmbeddings
```

## Key classes

RetrySafeTicketCreator: deduplicate requests; TicketJournal: audit and outbox; SemanticIndex: Kafka relay and indexing; SupportEmbeddings: local vectors; IncidentCorrelation: group checkout reports; IncidentBriefs: cached guidance; InvestigationService: review and revision control; IntelligenceController: complaint analysis. Kafka path requires full-stack configuration.
