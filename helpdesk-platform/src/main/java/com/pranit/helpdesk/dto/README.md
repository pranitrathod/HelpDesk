# dto

## Why this package exists

Request and response objects that define the API contract without exposing persistence entities directly.

## How it fits into HelpDesk

```mermaid
flowchart TD
    JSONRequest --> RequestDTO --> Service --> ResponseDTO --> JSONResponse
```

## Key classes

CreateTicketRequest, TicketResponse, LoginRequest, PaymentResponse and related DTOs
