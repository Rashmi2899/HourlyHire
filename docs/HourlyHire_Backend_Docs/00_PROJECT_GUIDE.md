# HourlyHire Backend — Project and Integration Guide

**Document type:** Modular-monolith implementation specification  
**Stack:** Java 21, Spring Boot, Maven, PostgreSQL, Flyway  
**API base:** `/api/v1`  
**Architecture:** One Spring Boot application, one Maven project, one PostgreSQL database, six team-owned development groups.

## 1. Purpose and authority

This guide coordinates the six module specifications in this folder.

The original HourlyHire architecture document defines ten logical modules: `shared`, `identity`, `workforce`, `discovery`, `workmanagement`, `trust`, `notification`, `administration`, `ai`, and `payment`. For team allocation, this project groups related responsibilities into six development groups. **Grouping does not erase module boundaries**: separate packages, service interfaces, repositories, and ownership rules must remain clear.

### Six development groups

| Group | Package ownership | Original logical modules represented |
|---|---|---|
| 1. Foundation & Identity | `shared`, `identity` | Shared, Identity |
| 2. Workforce & Discovery | `workforce` (including discovery feature package) | Workforce, Discovery |
| 3. Work Management | `workmanagement` | Work Management |
| 4. Trust & Notification | `trust`, `notification` | Trust, Notification |
| 5. Administration | `administration` | Administration |
| 6. AI & Payment | `integrations.ai`, `integrations.payment` | AI, Payment |

## 2. Project-wide architecture rules

1. All six groups build into **one application** and **one Maven project**.
2. Use one PostgreSQL database. Use Flyway for schema evolution.
3. A module owns its tables and repositories. Other modules must not call its repositories directly.
4. Cross-module calls go through public application-service interfaces or defined application events.
5. REST APIs use `/api/v1`, lowercase plural resource names, DTOs, and consistent response/error envelopes.
6. Never expose JPA entities directly from controllers.
7. Enforce authentication, role/permission checks, resource ownership, organization scope, and valid state transitions.
8. Kafka is optional and should be introduced only where asynchronous processing justifies it. In-process application events are sufficient for the initial modular monolith unless approved otherwise.
9. Never commit passwords, tokens, API keys, payment secrets, or real personal data.
10. Keep the application runnable after each integration. Add unit and integration tests for each group.

## 3. Recommended root package layout

```text
src/main/java/com/hourlyhire/
  HourlyhireApplication.java
  shared/
    config/
    security/
    exception/
    response/
    observability/
  identity/
  workforce/
    employer/
    worker/
    category/
    availability/
    servicearea/
    discovery/
  workmanagement/
    booking/
    attendance/
    hours/
    completion/
  trust/
    review/
    complaint/
    dispute/
  notification/
  administration/
    audit/
    reporting/
  integrations/
    ai/
    payment/
```

Use the detailed file trees in each module specification. Create classes only when the feature needs them; do not generate empty boilerplate.

## 4. Shared API conventions

### Success response

```json
{
  "success": true,
  "message": "Resource retrieved successfully",
  "data": {},
  "timestamp": "2026-10-21T09:30:00Z",
  "path": "/api/v1/resources/123"
}
```

For list endpoints, `data` is an array and include pagination metadata:

```json
{
  "success": true,
  "message": "Resources retrieved successfully",
  "data": [],
  "pagination": {
    "page": 0,
    "size": 20,
    "totalElements": 0,
    "totalPages": 0,
    "hasNext": false,
    "hasPrevious": false
  },
  "timestamp": "2026-10-21T09:30:00Z",
  "path": "/api/v1/resources"
}
```

### Error response

```json
{
  "success": false,
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Please correct the invalid fields.",
    "details": [
      {
        "field": "email",
        "code": "INVALID_FORMAT",
        "message": "Enter a valid email address."
      }
    ]
  },
  "timestamp": "2026-10-21T09:30:00Z",
  "path": "/api/v1/resources",
  "correlationId": "req-example"
}
```

Use HTTP status codes consistently: `200`, `201`, `202`, `204`, `400`, `401`, `403`, `404`, `409`, `429`, `500`, `503`. Use `422` only if the whole team explicitly adopts it. Return `204 No Content` with no body for successful operations that intentionally have no response body.

### Naming and transport

- URLs: lowercase plural nouns, e.g. `/api/v1/workers`.
- Java classes: `PascalCase`; methods/fields: `camelCase`.
- JSON fields: `camelCase`.
- DB tables/columns: `snake_case`.
- Enum constants and error codes: `UPPER_SNAKE_CASE`.
- Timestamps: ISO-8601 with UTC `Z` or explicit offset.
- Money: decimal amount plus ISO currency, e.g. `{"amount":"1250.00","currency":"INR"}`.
- Pagination: `page=0&size=20&sort=createdAt,desc`; default size 20, maximum 100, allowlist sortable fields.

## 5. Database conventions

- Use PostgreSQL `BIGINT` identity primary keys initially unless the team approves UUID/public IDs. Do not mix identifier strategies without a reason.
- Add `created_at` and `updated_at` (`TIMESTAMPTZ`) to mutable business tables.
- Use `TIMESTAMPTZ` for instants; use `DATE` for calendar dates; use `NUMERIC(12,2)` for money.
- Use foreign keys, unique constraints, check constraints, and indexes for actual invariants.
- Prefer explicit status columns backed by Java enums and documented state transitions.
- Avoid hard deletes for financial, audit, booking, and dispute records. Define retention/anonymization policy.
- Do not create cross-module JPA relationships that force entity coupling. Store the other module's identifier and validate through its application service.
- Every migration filename must have a unique, coordinated Flyway version, e.g. `V1__...sql`. Never let two developers independently use the same version number.

## 6. Cross-module contracts

| Consumer | Provider | Contract |
|---|---|---|
| Workforce | Identity | Identity application service for account/user existence and status |
| Discovery | Workforce | Workforce query/application service |
| Work Management | Identity | Current actor identity/role from security context |
| Work Management | Workforce | Validate worker/employer, service area, availability |
| Work Management | Notification | Publish booking/attendance/completion events |
| Trust | Work Management | Verify completed booking and participants |
| Notification | All modules | Receive typed application events; do not query other modules' repositories |
| Administration | All modules | Use explicitly exposed admin/query services or reporting projections |
| Payment | Work Management | Validate booking and payable amount through application service |
| AI | Workforce/Discovery | Consume approved, minimized DTOs through service interfaces |

## 7. Build and integration sequence

1. Foundation: application startup, configuration, DB connectivity, shared API/error/security infrastructure.
2. Identity: registration, login, JWT, role checks.
3. Workforce: employer/worker profiles, categories, skills, availability, service areas.
4. Discovery: filtering/search/pagination.
5. Work Management: booking, attendance, hours, completion.
6. Trust and Notification: reviews/complaints/disputes and delivery.
7. Administration: audit and reporting.
8. Payment and AI integrations.
9. Full integration, security testing, API documentation and operational checks.

## 8. Required team decisions before production

The architecture source does not fully define these business policies. Product owner/team must approve them before coding production behaviour:

- User roles and whether one account can hold both worker and employer profiles.
- Whether profile verification/KYC is required and what evidence is stored.
- Booking lifecycle, cancellation windows, rescheduling, no-show, approval and completion rules.
- Attendance method (manual, OTP, geofence, QR, or other).
- Worker rate model, overtime, breaks, platform fees, taxes, currency and payout timing.
- Refund, dispute and chargeback policies.
- Review eligibility, moderation and edit window.
- Complaint/dispute workflow and SLA.
- Notification channels, templates, consent, retries and retention.
- Admin permissions and report definitions.
- AI use cases, provider, data handling, consent and human review.
- Data retention, deletion, privacy, and legal/compliance requirements.

Do not invent these policies in code. Use configuration or explicit domain rules once approved.

## 9. File-by-file AI code-generation instruction

Give the AI tool this guide plus the relevant module specification and the existing repository:

> You are implementing one module of the HourlyHire modular-monolith backend. Read the complete project guide and the assigned module specification first. Inspect the existing repository before changing anything. Preserve the existing package name, Java/Spring Boot/Maven versions, dependencies, naming conventions and working code. Do not create another Spring Boot application or another Maven project. Generate code file by file in the exact package structure. For each file, state its path and complete contents. Implement DTO validation, service-layer business rules, repository queries, transactions, authorization/ownership checks, consistent API responses and exception mapping. Do not expose JPA entities from controllers. Do not access another module's repository; use its public application-service interface or a typed event. Add Flyway migrations with a migration version coordinated with the team. Add unit and integration tests. Do not invent unresolved business policies: list questions and use clearly marked TODOs/configuration where approval is required. After generating each file, explain its responsibility and how it connects to the other files. Ensure the project compiles and tests pass before proceeding to the next feature. Never overwrite unrelated files.

## 10. Source vs proposed design

The ten logical modules, modular-monolith rules, example Booking layer structure, API conventions, response envelopes, pagination, validation, security and Flyway direction are taken from the supplied HourlyHire architecture PDF.

The detailed table designs and endpoint inventories in the six module documents are **proposed implementation designs** derived from those responsibilities. They are not claimed to be an already-approved schema. Review business assumptions with the team before final migrations.
