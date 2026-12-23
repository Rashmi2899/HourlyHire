# Group 5 — Administration

**Package ownership:** `com.hourlyhire.administration`  
**Purpose:** Provide authorized operational administration, audit records and reporting.

## 1. Scope

- Admin-only operational workflows.
- User/profile moderation actions through module application-service contracts.
- Complaint/dispute oversight where authorized.
- Audit trail for sensitive administrative and business actions.
- Operational and business reports.
- Dashboard summaries and paginated report data.
- Export functionality only if explicitly approved.

Administration must not directly manipulate another module's repositories or entities. It orchestrates exposed application services and consumes approved reporting projections/read models.

## 2. Proposed package/file structure

```text
administration/
  controller/
    AdminUserController.java
    AdminDashboardController.java
  service/
    AdminUserManagementService.java
    AdminDashboardService.java
    AuditService.java
    ReportingService.java
  service/impl/
    AdminUserManagementServiceImpl.java
    AdminDashboardServiceImpl.java
    AuditServiceImpl.java
    ReportingServiceImpl.java
  audit/
    entity/AuditLog.java
    repository/AuditLogRepository.java
    dto/AuditLogResponse.java
    event/AuditEventListener.java
  reporting/
    repository/AdminReportQueryRepository.java
    dto/DashboardSummaryResponse.java
    dto/BookingReportRow.java
    dto/WorkforceReportRow.java
    dto/PaymentReportRow.java
  dto/
    request/AdminStatusChangeRequest.java
    response/AdminActionResponse.java
```

## 3. Proposed database schema

### `audit_logs`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| actor_user_id | BIGINT | nullable for system actor; Identity ID |
| actor_role | VARCHAR(50) | nullable |
| action | VARCHAR(120) | NOT NULL |
| target_module | VARCHAR(60) | NOT NULL |
| target_type | VARCHAR(100) | NOT NULL |
| target_id | VARCHAR(100) | NOT NULL |
| outcome | VARCHAR(30) | NOT NULL |
| reason | VARCHAR(1000) | nullable |
| correlation_id | VARCHAR(100) | nullable |
| ip_address | INET | nullable; collect only under approved privacy policy |
| metadata | JSONB | nullable; allowlisted non-sensitive metadata only |
| occurred_at | TIMESTAMPTZ | NOT NULL |

Indexes: `(target_module, target_type, target_id)`, `(actor_user_id, occurred_at DESC)`, `(occurred_at DESC)`. Audit records should be append-only to application roles; corrections should be new records, not edits.

### Optional `report_snapshots`
Only add this table if asynchronous or precomputed reports are needed.

| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| report_type | VARCHAR(80) | NOT NULL |
| requested_by_user_id | BIGINT | NOT NULL, Identity ID |
| parameters | JSONB | nullable, validated and non-sensitive |
| status | VARCHAR(30) | NOT NULL |
| storage_reference | VARCHAR(500) | nullable, private object-storage key |
| created_at | TIMESTAMPTZ | NOT NULL |
| completed_at | TIMESTAMPTZ | nullable |
| expires_at | TIMESTAMPTZ | nullable |

Do not implement snapshots or exports unless required by the product scope.

## 4. Relationships and data ownership

```text
audit_logs.actor_user_id -> Identity user ID (logical reference)
report_snapshots.requested_by_user_id -> Identity user ID (logical reference)

Administration queries other module-owned data through:
- module application-service interfaces,
- dedicated reporting/query interfaces,
- approved read-only projections.
```

Do not add JPA `@ManyToOne` relationships from `AuditLog` to every module's entity. Store target module/type/id as audit metadata.

## 5. API proposal

- `GET /api/v1/admin/dashboard`
- `GET /api/v1/admin/audit-logs`
- `GET /api/v1/admin/audit-logs/{auditLogId}`
- `GET /api/v1/admin/reports/workforce`
- `GET /api/v1/admin/reports/bookings`
- `GET /api/v1/admin/reports/hours`
- `GET /api/v1/admin/reports/payments` (when Payment module is available)
- `POST /api/v1/admin/users/{userId}/suspend`
- `POST /api/v1/admin/users/{userId}/activate`

These endpoints are proposals. Every action must call the owning module's public service; Administration must not update the Identity table directly.

## 6. Dashboard/report definitions

Proposed metrics:
- Total registered users, active workers and active employers.
- Bookings by status and date range.
- Completed/cancelled bookings.
- Hours submitted and approved.
- Complaints/disputes by status.
- Payment totals/refunds only when Payment data and accounting definitions are approved.

For every metric document:
- Exact business definition.
- Included statuses.
- Time zone and date boundary.
- Whether counts are distinct users, records or transactions.
- Whether deleted/suspended/anonymized records are included.
- Data freshness and permission rules.

Do not create ambiguous metrics such as “active worker” without an agreed definition.

## 7. Audit requirements

Record at least:
- Actor (user or system).
- Action and target.
- Timestamp.
- Outcome.
- Reason for sensitive admin action.
- Correlation/request ID.
- Allowlisted metadata.

Never store passwords, access tokens, payment secrets, full sensitive documents or unrestricted request bodies in audit metadata. Restrict audit read access and define retention policy.

## 8. Security

- All admin APIs require explicit admin permission, not merely a role name supplied by the client.
- Apply pagination and date-range limits.
- Restrict reports by the caller's permission and permitted data scope.
- Mask personal data unless operationally required and authorized.
- Log all sensitive admin actions.
- Use service contracts for cross-module commands and queries.
- Prevent mass status changes without explicit authorization and audit reason.

## 9. Tests

- Non-admin receives 403.
- Admin action invokes correct owning-module service.
- Audit event created for success and failure where policy requires.
- Audit metadata excludes secrets.
- Audit records cannot be edited/deleted by ordinary application paths.
- Report metric definitions and date boundaries.
- Pagination, filters and authorization.
- Failure in one downstream module is handled without corrupting another module's data.

## 10. AI file-generation prompt

> Implement Administration only. Build audit logging as append-only records and reporting through explicit module query contracts/projections. Do not inject repositories or entities from Identity, Workforce, Work Management, Trust, Notification or Payment. Add admin authorization, audit reasons, safe metadata, pagination and tests. Define each report metric precisely. Do not invent operational definitions, admin permission matrix, data retention, export or anonymization policies; list them for product approval.
