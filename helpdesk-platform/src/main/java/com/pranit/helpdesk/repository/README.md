# repository

## Why this package exists

Database access interfaces for tickets, users, articles, payments and feedback.

## How it fits into HelpDesk

```mermaid
flowchart TD
    Service --> Repository --> JPA --> Database
```

## Key classes

TicketRepository, UserRepository, KnowledgeArticleRepository, PaymentTransactionRepository and related repositories
