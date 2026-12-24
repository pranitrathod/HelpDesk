# service

## Why this package exists

Business service contracts used by controllers; also contains repository interfaces.

## How it fits into HelpDesk

```mermaid
flowchart TD
    Controller --> ServiceInterface --> Implementation --> Repository
```

## Key classes

TicketService, PaymentService, KnowledgeBaseService, CustomerFeedbackService, ServiceCatalogService
