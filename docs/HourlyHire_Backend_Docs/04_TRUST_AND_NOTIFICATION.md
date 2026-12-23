# Group 4 — Trust & Notification

**Package ownership:** `com.hourlyhire.trust` and `com.hourlyhire.notification`  
**Purpose:** Support marketplace trust/safety workflows and deliver user notifications.

These are two separate logical modules grouped for team allocation. Keep their packages, persistence and service ownership separate.

## 1. Trust scope

- Reviews and ratings after eligible completed work.
- Review visibility and moderation.
- Complaints raised by permitted participants.
- Dispute records and status tracking.
- Admin resolution outcome and internal notes where authorized.
- Audit-sensitive changes to complaint/dispute status.

The precise complaint/dispute workflow, evidence policy, review eligibility and moderation rules require product approval.

## 2. Notification scope

- In-app notification records.
- Email and other approved delivery channels.
- Event handling from other modules.
- Delivery attempts, retries and status tracking.
- User notification preferences/consent where required.
- Templates and safe variable substitution.

Do not make Notification the owner of business workflows. It delivers messages; the originating module owns the business decision.

## 3. Proposed package/file structure

```text
trust/
  review/
    controller/ReviewController.java
    service/ReviewService.java
    service/impl/ReviewServiceImpl.java
    repository/ReviewRepository.java
    entity/Review.java
    dto/request/CreateReviewRequest.java
    dto/response/ReviewResponse.java
  complaint/
    controller/ComplaintController.java
    service/ComplaintService.java
    repository/ComplaintRepository.java
    entity/Complaint.java
    entity/ComplaintEvidenceReference.java
  dispute/
    controller/DisputeController.java
    service/DisputeService.java
    repository/DisputeRepository.java
    entity/Dispute.java
    entity/DisputeStatusHistory.java
  api/
    TrustQueryService.java

notification/
  controller/NotificationController.java
  service/NotificationService.java
  service/NotificationDispatchService.java
  repository/NotificationRepository.java
  repository/NotificationDeliveryAttemptRepository.java
  entity/Notification.java
  entity/NotificationDeliveryAttempt.java
  entity/NotificationPreference.java
  entity/NotificationTemplate.java
  channel/NotificationChannel.java
  channel/EmailNotificationChannel.java
  event/NotificationEventHandler.java
  event/BookingNotificationListener.java
  dto/NotificationResponse.java
```

## 4. Proposed Trust database schema

### `reviews`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | NOT NULL, logical Work Management ID |
| reviewer_user_id | BIGINT | NOT NULL, Identity ID |
| reviewee_user_id | BIGINT | NOT NULL, Identity ID |
| rating | SMALLINT | NOT NULL, CHECK 1–5 |
| comment | VARCHAR(2000) | nullable |
| status | VARCHAR(30) | NOT NULL; e.g. PUBLISHED, HIDDEN, UNDER_REVIEW |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

Add a unique constraint on `(booking_id, reviewer_user_id, reviewee_user_id)` if one review per direction per booking is the approved policy.

### `complaints`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | nullable/logical Work Management ID |
| raised_by_user_id | BIGINT | NOT NULL, Identity ID |
| against_user_id | BIGINT | nullable, Identity ID |
| category | VARCHAR(60) | NOT NULL |
| description | TEXT | NOT NULL |
| status | VARCHAR(30) | NOT NULL |
| assigned_admin_user_id | BIGINT | nullable, Identity ID |
| resolution_note | VARCHAR(2000) | nullable |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |
| resolved_at | TIMESTAMPTZ | nullable |

### `complaint_evidence_references`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| complaint_id | BIGINT | FK → complaints.id |
| storage_reference | VARCHAR(500) | NOT NULL; secure object-storage key, not public URL |
| media_type | VARCHAR(100) | nullable |
| uploaded_by_user_id | BIGINT | NOT NULL, Identity ID |
| created_at | TIMESTAMPTZ | NOT NULL |

Do not store uploaded file bytes in this table. Define file storage, access, malware scanning, retention and size policy separately.

### `disputes`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | NOT NULL, logical Work Management ID |
| opened_by_user_id | BIGINT | NOT NULL, Identity ID |
| respondent_user_id | BIGINT | NOT NULL, Identity ID |
| complaint_id | BIGINT | nullable, FK → complaints.id |
| status | VARCHAR(30) | NOT NULL |
| outcome | VARCHAR(60) | nullable |
| resolution_note | VARCHAR(2000) | nullable |
| assigned_admin_user_id | BIGINT | nullable, Identity ID |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |
| resolved_at | TIMESTAMPTZ | nullable |

### `dispute_status_history`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| dispute_id | BIGINT | FK → disputes.id |
| from_status | VARCHAR(30) | nullable |
| to_status | VARCHAR(30) | NOT NULL |
| changed_by_user_id | BIGINT | NOT NULL, Identity ID |
| note | VARCHAR(1000) | nullable |
| changed_at | TIMESTAMPTZ | NOT NULL |

## 5. Proposed Notification database schema

### `notifications`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| recipient_user_id | BIGINT | NOT NULL, Identity ID |
| event_type | VARCHAR(100) | NOT NULL |
| title | VARCHAR(200) | NOT NULL |
| message | VARCHAR(2000) | NOT NULL |
| channel | VARCHAR(30) | NOT NULL |
| status | VARCHAR(30) | NOT NULL |
| reference_type | VARCHAR(60) | nullable |
| reference_id | VARCHAR(80) | nullable |
| read_at | TIMESTAMPTZ | nullable |
| created_at | TIMESTAMPTZ | NOT NULL |

### `notification_delivery_attempts`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| notification_id | BIGINT | FK → notifications.id |
| attempt_number | INTEGER | NOT NULL |
| attempted_at | TIMESTAMPTZ | NOT NULL |
| status | VARCHAR(30) | NOT NULL |
| provider_message_id | VARCHAR(200) | nullable |
| error_code | VARCHAR(100) | nullable |
| error_summary | VARCHAR(500) | nullable |

Unique `(notification_id, attempt_number)`.

### `notification_preferences`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | NOT NULL, Identity ID |
| event_type | VARCHAR(100) | NOT NULL |
| channel | VARCHAR(30) | NOT NULL |
| enabled | BOOLEAN | NOT NULL |
| updated_at | TIMESTAMPTZ | NOT NULL |

Unique `(user_id, event_type, channel)`. Mandatory security/transactional notifications may not be suppressible; define this policy.

### `notification_templates`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| template_key | VARCHAR(100) | NOT NULL |
| channel | VARCHAR(30) | NOT NULL |
| subject_template | VARCHAR(300) | nullable |
| body_template | TEXT | NOT NULL |
| locale | VARCHAR(15) | NOT NULL |
| active | BOOLEAN | NOT NULL |

Unique `(template_key, channel, locale)`.

## 6. Relationships

```text
Trust:
complaints (1) ---- (*) complaint_evidence_references
complaints (0..1) ---- (*) disputes
disputes (1) ---- (*) dispute_status_history

reviews.booking_id -> Work Management booking (logical reference)
complaints.booking_id -> Work Management booking (logical reference)
disputes.booking_id -> Work Management booking (logical reference)

Notification:
notifications (1) ---- (*) notification_delivery_attempts
notification_preferences belong to Identity user (logical reference)
```

Cross-module IDs are scalar IDs, validated through public service contracts where needed.

## 7. API proposal

### Trust
- `POST /api/v1/bookings/{bookingId}/reviews`
- `GET /api/v1/users/{userId}/reviews`
- `POST /api/v1/complaints`
- `GET /api/v1/complaints/{complaintId}`
- `GET /api/v1/admin/complaints`
- `POST /api/v1/complaints/{complaintId}/assign`
- `POST /api/v1/complaints/{complaintId}/resolve`
- `POST /api/v1/disputes`
- `GET /api/v1/disputes/{disputeId}`
- `POST /api/v1/disputes/{disputeId}/resolve`

### Notification
- `GET /api/v1/notifications`
- `GET /api/v1/notifications/{notificationId}`
- `POST /api/v1/notifications/{notificationId}/read`
- `POST /api/v1/notifications/read-all`
- `GET /api/v1/notification-preferences`
- `PUT /api/v1/notification-preferences`

Admin routes must use admin permissions. All list routes should be paginated.

## 8. Event and integration contracts

Notification subscribes to typed events such as:
- `UserRegisteredEvent`
- `BookingCreatedEvent`
- `BookingStatusChangedEvent`
- `WorkCompletedEvent`
- `PaymentStatusChangedEvent` (when Payment integration is ready)
- `ComplaintStatusChangedEvent`

Do not couple event handlers to other modules' entity classes. Events should carry minimal identifiers and safe display data. Resolve recipient and template data through explicit contracts where needed.

Trust must call Work Management's public query service to verify booking completion and participant IDs before accepting a review or booking-related complaint.

## 9. Security, privacy and validation

- A user can create a review only if eligible under approved review policy.
- Prevent duplicate reviews according to the agreed unique rule.
- Complaint/dispute details and evidence are confidential; enforce participant/admin access.
- Evidence links must be private and access-controlled.
- Sanitize rendered user content to prevent stored XSS.
- Do not put secrets, sensitive evidence, or unnecessary personal data in notifications.
- Verify notification recipient and channel consent/preferences.
- Retry transient delivery errors with bounded backoff; do not retry permanent failures indefinitely.
- Use idempotency/event deduplication to avoid duplicate notifications.
- Do not reveal provider credentials or internal delivery errors to API clients.

## 10. Tests

- Review eligibility, rating range and duplicate review.
- Complaint ownership, evidence access and status transitions.
- Dispute participant/admin authorization and resolution.
- Notification creation from events.
- Delivery success/failure/retry and idempotency.
- Read/unread state and pagination.
- Preference enforcement and mandatory notification policy.
- Ensure no module repository is accessed directly.

## 11. AI file-generation prompt

> Implement Trust and Notification as two separate logical packages. Generate their migrations, entities, repositories, DTOs, services, controllers, event listeners and tests. Trust must verify booking eligibility through Work Management's public service contract. Notification must consume typed events and own delivery tracking, templates and preferences; it must not own the originating business workflow. Enforce privacy and role checks. Do not invent review, evidence, complaint, dispute, SLA, notification-consent or retention policies; identify them for approval.
