# service/impl

## Why this package exists

Concrete business operations behind service contracts.

## How it fits into HelpDesk

```mermaid
flowchart TD
    Controller --> ServiceInterface --> ServiceImpl --> Repository --> Database
```

## Key classes

TicketServiceImpl, PaymentServiceImpl, KnowledgeBaseServiceImpl, CustomerFeedbackServiceImpl, ServiceCatalogServiceImpl
