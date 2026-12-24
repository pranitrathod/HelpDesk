# HelpDesk

## Why I built HelpDesk

HelpDesk is a personal learning project that simulates a real customer support system. Customers raise complaints, support engineers investigate related issues, and administrators manage tickets.

I built it to apply what I learned about Java, Spring Boot, Angular, Spring Security, MySQL, Redis, Kafka and AI embeddings in a single application, and to understand how these technologies work together beyond basic CRUD operations.

## How it works

```mermaid
flowchart TD
    A["Customer raises a complaint"] --> B["Angular UI"]
    B --> C["Spring Boot API · Role-based security"]
    C --> D["Save ticket in database"]
    D --> E["Customer tracks ticket status"]
    D --> F["Transactional outbox"]
    F --> G["Kafka · Background processing"]
    G --> H["AI embeddings · Identify similar complaints"]
    H --> I["Group related complaints"]
    I --> J["Support engineer reviews incident and suggested runbook"]
    K["Redis · Cached investigation results"] <--> J
    J --> L["Confirm or dismiss incident"]
    M["Admin · Assign tickets and update status"] --> C
```

*The diagram shows the full Docker architecture. The hosted demo uses a simplified setup without Kafka indexing.*

## Live application

https://helpdesk-portfolio.onrender.com/login
