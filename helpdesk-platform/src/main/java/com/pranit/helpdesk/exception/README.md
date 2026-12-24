# exception

## Why this package exists

Centralized API error handling and domain-specific exceptions.

## How it fits into HelpDesk

```mermaid
flowchart TD
    Service --> Exception --> GlobalExceptionHandler --> ApiError
```

## Key classes

ConflictException, ResourceNotFoundException, InvalidTicketStateException, PaymentGatewayException
