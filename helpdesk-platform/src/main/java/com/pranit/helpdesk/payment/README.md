# payment

## Why this package exists

Payment provider integration abstractions and signature verification.

## How it fits into HelpDesk

```mermaid
flowchart TD
    PaymentService --> GatewayRegistry --> GatewayClient --> Provider
```

## Key classes

PaymentGatewayClient, PaymentGatewayRegistry, RazorpayPaymentGatewayClient, JuspayPaymentGatewayClient, PaymentSignatureVerifier
