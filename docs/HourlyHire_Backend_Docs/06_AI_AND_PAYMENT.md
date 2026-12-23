# Group 6 — AI & Payment Integrations

**Package ownership:** `com.hourlyhire.integrations.ai` and `com.hourlyhire.integrations.payment`  
**Purpose:** Isolate external AI and payment-provider integrations while keeping them inside the HourlyHire modular monolith.

AI and Payment are separate logical capabilities. They are grouped for team allocation only. Keep separate service interfaces, configuration, persistence and security boundaries.

## 1. AI scope

- Integrate approved AI provider(s) through provider adapters.
- Implement only product-approved AI-assisted features.
- Validate and minimize input data.
- Track requests, provider status, latency and safe error metadata.
- Support timeout, retry and fallback rules where appropriate.
- Do not allow AI to make unreviewed high-impact decisions unless explicitly approved.

The original architecture only specifies provider integration and approved AI-assisted features. Exact AI use cases and provider are not specified and must be selected by the product owner.

## 2. Payment scope

- Create payment records for an approved payable booking.
- Initiate provider payment/checkout.
- Verify provider callbacks/webhooks.
- Track payment status and provider references.
- Process refunds under approved policy.
- Track payout obligations and payout provider references.
- Reconcile internal records against provider records.
- Record fees and currency/amount details.

Never store card numbers, CVV, bank passwords or raw payment credentials. Prefer provider-hosted checkout/tokenization and follow the provider's compliance guidance.

## 3. Proposed package/file structure

```text
integrations/
  ai/
    controller/AiFeatureController.java
    service/AiFeatureService.java
    service/impl/AiFeatureServiceImpl.java
    provider/AiProvider.java
    provider/ApprovedAiProviderAdapter.java
    dto/AiRequest.java
    dto/AiResponse.java
    config/AiProperties.java
  payment/
    controller/PaymentController.java
    controller/PaymentWebhookController.java
    service/PaymentService.java
    service/RefundService.java
    service/PayoutService.java
    service/ReconciliationService.java
    service/impl/PaymentServiceImpl.java
    repository/PaymentRepository.java
    repository/RefundRepository.java
    repository/PayoutRepository.java
    entity/Payment.java
    entity/Refund.java
    entity/Payout.java
    entity/PaymentWebhookEvent.java
    provider/PaymentProvider.java
    provider/ApprovedPaymentProviderAdapter.java
    webhook/PaymentWebhookVerifier.java
    dto/request/CreatePaymentRequest.java
    dto/response/PaymentResponse.java
    config/PaymentProperties.java
```

## 4. Proposed Payment database schema

### `payments`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| public_id | VARCHAR(40) | UNIQUE |
| booking_id | BIGINT | NOT NULL, logical Work Management ID |
| payer_user_id | BIGINT | NOT NULL, Identity ID |
| payee_user_id | BIGINT | nullable, Identity ID |
| amount | NUMERIC(12,2) | NOT NULL, CHECK > 0 |
| currency | CHAR(3) | NOT NULL |
| platform_fee | NUMERIC(12,2) | nullable until fee policy approved |
| provider | VARCHAR(60) | NOT NULL |
| provider_payment_id | VARCHAR(200) | nullable |
| idempotency_key | VARCHAR(120) | NOT NULL, UNIQUE |
| status | VARCHAR(40) | NOT NULL |
| initiated_at | TIMESTAMPTZ | NOT NULL |
| paid_at | TIMESTAMPTZ | nullable |
| failed_at | TIMESTAMPTZ | nullable |
| failure_code | VARCHAR(100) | nullable, sanitized |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `refunds`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| payment_id | BIGINT | FK → payments.id |
| amount | NUMERIC(12,2) | NOT NULL, CHECK > 0 |
| currency | CHAR(3) | NOT NULL |
| reason | VARCHAR(1000) | nullable |
| provider_refund_id | VARCHAR(200) | nullable |
| status | VARCHAR(40) | NOT NULL |
| requested_by_user_id | BIGINT | NOT NULL, Identity ID |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |
| completed_at | TIMESTAMPTZ | nullable |

### `payouts`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | NOT NULL, logical Work Management ID |
| payee_user_id | BIGINT | NOT NULL, Identity ID |
| gross_amount | NUMERIC(12,2) | NOT NULL |
| fee_amount | NUMERIC(12,2) | NOT NULL DEFAULT 0 |
| net_amount | NUMERIC(12,2) | NOT NULL |
| currency | CHAR(3) | NOT NULL |
| provider_payout_id | VARCHAR(200) | nullable |
| status | VARCHAR(40) | NOT NULL |
| initiated_at | TIMESTAMPTZ | nullable |
| paid_at | TIMESTAMPTZ | nullable |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `payment_webhook_events`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| provider | VARCHAR(60) | NOT NULL |
| provider_event_id | VARCHAR(200) | NOT NULL |
| event_type | VARCHAR(120) | NOT NULL |
| received_at | TIMESTAMPTZ | NOT NULL |
| processed_at | TIMESTAMPTZ | nullable |
| processing_status | VARCHAR(30) | NOT NULL |
| safe_payload_reference | VARCHAR(500) | nullable; prefer not to persist raw payload |
| error_summary | VARCHAR(500) | nullable |

Unique `(provider, provider_event_id)` for idempotent processing.

### Relationships

```text
payments (1) ---- (*) refunds
payments.booking_id -> Work Management booking (logical reference)
payments.payer_user_id -> Identity user (logical reference)
payments.payee_user_id -> Identity user (logical reference)
payouts.booking_id -> Work Management booking (logical reference)
payment_webhook_events are deduplicated by provider + provider_event_id
```

If multiple payment attempts per booking are allowed, model that explicitly; do not assume one payment per booking. A ledger/accounting model may be required before production and is not included in this starter schema.

## 5. Proposed Payment API

- `POST /api/v1/payments` — create/initiate payment for an eligible booking.
- `GET /api/v1/payments/{paymentId}` — get payment status for authorized participant/admin.
- `GET /api/v1/bookings/{bookingId}/payments` — list payments for authorized participant.
- `POST /api/v1/payments/{paymentId}/refunds` — request refund if policy permits.
- `GET /api/v1/payments/{paymentId}/refunds` — list refunds.
- `POST /api/v1/payment-webhooks/{provider}` — provider webhook endpoint.
- `GET /api/v1/admin/payouts` — authorized admin payout list.
- `POST /api/v1/admin/payouts/{payoutId}/process` — process payout if manual approval is required.

Webhook endpoints are provider-facing and authenticate through provider signature verification, not ordinary user JWT alone.

## 6. Payment state handling

Possible payment states: `CREATED`, `PENDING`, `SUCCEEDED`, `FAILED`, `CANCELLED`, `REFUND_PENDING`, `PARTIALLY_REFUNDED`, `REFUNDED`.

Possible refund states: `REQUESTED`, `PENDING`, `SUCCEEDED`, `FAILED`, `REJECTED`.

Possible payout states: `PENDING`, `PROCESSING`, `PAID`, `FAILED`, `CANCELLED`.

These are proposed states. Final states/transitions must match the chosen provider and approved business policy. Do not let a client directly set payment status.

## 7. Payment workflow

1. Authenticated payer requests payment for a booking.
2. Payment calls Work Management's public service to verify booking eligibility and obtain server-calculated payable summary.
3. Payment creates an idempotent internal payment record.
4. Provider adapter initiates provider transaction/checkout.
5. Store provider reference and return safe checkout/status information.
6. Provider webhook arrives; verify signature and deduplicate provider event ID.
7. Update payment status in a transaction.
8. Publish `PaymentStatusChangedEvent` for Notification/Administration.
9. Refund/payout processing follows approved policies and is reconciled against provider status.

Never trust amount, fee, payee, or booking status supplied by the client. The server obtains payable amounts from approved business logic.

## 8. AI integration design

Use an interface so provider implementation can be replaced:

```java
public interface AiProvider {
    AiResponse generate(AiRequest request);
}
```

Service must:
- Validate feature is enabled and caller authorized.
- Validate request size/type.
- Minimize personal data sent to provider.
- Apply timeouts and bounded retries.
- Handle provider failure safely.
- Record usage metadata without storing sensitive prompts unnecessarily.
- Clearly identify AI-generated output and require human review for sensitive decisions where applicable.

Potential use cases must be approved before endpoints and tables are finalized. Do not infer that resume screening, worker ranking, pricing or automated rejection is in scope.

## 9. Security and reliability

### Payment
- Keep provider secrets in environment/secret management.
- Verify webhook signatures and timestamps.
- Enforce idempotency for create/refund/webhook operations.
- Use `BigDecimal`, never floating point, for money.
- Always include currency.
- Do not expose provider secret fields or raw webhook payloads.
- Restrict refunds and payouts by explicit permission and state.
- Reconcile provider state; never assume redirect success means payment succeeded.
- Add audit events for refunds and payouts.

### AI
- Use allowlisted providers and approved features.
- Do not send passwords, tokens, payment data or unnecessary personal data.
- Set request timeouts and rate limits.
- Avoid logging sensitive prompts/responses.
- Treat provider output as untrusted input; validate before using it.

## 10. Tests

- Payment amount comes from Work Management contract, not request body.
- Idempotent payment creation.
- Provider timeout/failure.
- Valid/invalid webhook signature.
- Duplicate webhook event.
- Invalid state transition.
- Refund amount cannot exceed refundable balance.
- Currency consistency and decimal precision.
- Payout authorization and reconciliation.
- AI feature authorization, provider timeout and sensitive-data minimization.
- Provider adapters tested with mocks/sandbox, never real charges in automated tests.

## 11. AI file-generation prompt

> Implement `integrations.ai` and `integrations.payment` as separate capabilities. For Payment, use BigDecimal, explicit currency, provider adapter interfaces, idempotency, signed webhook verification, safe persistence and Work Management's payable-summary contract. Never accept client-supplied payable amounts or trust redirect results as payment confirmation. For AI, implement only approved use cases behind an `AiProvider` interface and minimize personal data. Add migrations, DTOs, services, controllers, tests and configuration. Do not invent provider, fee, tax, refund, payout, ledger, AI use-case or compliance policies; list decisions required from the product owner.
