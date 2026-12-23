# Group 3 — Work Management

**Package ownership:** `com.hourlyhire.workmanagement`  
**Purpose:** Manage the lifecycle of a work engagement: booking, attendance, approved hours and completion.

## 1. Scope

- Create and view bookings.
- Validate worker/employer eligibility, service area and availability.
- Prevent overlapping confirmed bookings.
- Support approval/rejection/cancellation/rescheduling according to approved policy.
- Record attendance/check-in/check-out.
- Calculate recorded working time and breaks.
- Submit and approve/reject worked hours.
- Mark work complete.
- Publish domain events for Notification, Trust and Payment.
- Maintain a clear state-transition history where required.

Booking lifecycle and attendance method are not fully defined in the source architecture. The statuses below are proposed starting values and require product approval.

## 2. Proposed package/file structure

```text
workmanagement/
  booking/
    controller/BookingController.java
    service/BookingService.java
    service/impl/BookingServiceImpl.java
    repository/BookingRepository.java
    entity/Booking.java
    entity/BookingStatusHistory.java
    dto/request/CreateBookingRequest.java
    dto/request/BookingDecisionRequest.java
    dto/response/BookingResponse.java
    enums/BookingStatus.java
    mapper/BookingMapper.java
  attendance/
    controller/AttendanceController.java
    service/AttendanceService.java
    service/impl/AttendanceServiceImpl.java
    repository/AttendanceRepository.java
    entity/AttendanceRecord.java
    dto/request/CheckInRequest.java
    dto/request/CheckOutRequest.java
    dto/response/AttendanceResponse.java
  hours/
    controller/WorkingHoursController.java
    service/WorkingHoursService.java
    repository/WorkingHoursRepository.java
    entity/WorkingHoursRecord.java
    dto/request/SubmitHoursRequest.java
    dto/request/ReviewHoursRequest.java
    dto/response/WorkingHoursResponse.java
  completion/
    service/WorkCompletionService.java
    entity/WorkCompletion.java
  event/
    BookingCreatedEvent.java
    BookingStatusChangedEvent.java
    WorkCompletedEvent.java
  api/
    BookingQueryService.java
    PayableWorkSummary.java
```

## 3. Proposed database schema

### `bookings`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| public_id | VARCHAR(40) | UNIQUE |
| employer_user_id | BIGINT | NOT NULL, external Identity ID |
| worker_profile_id | BIGINT | NOT NULL, external Workforce ID |
| service_area_id | BIGINT | nullable/external Workforce ID |
| start_time | TIMESTAMPTZ | NOT NULL |
| end_time | TIMESTAMPTZ | NOT NULL, CHECK > start_time |
| agreed_rate | NUMERIC(12,2) | nullable until pricing model approved |
| currency | CHAR(3) | nullable/required with rate |
| notes | VARCHAR(2000) | nullable |
| status | VARCHAR(40) | NOT NULL |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `booking_status_history`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | FK → bookings.id |
| from_status | VARCHAR(40) | nullable for initial state |
| to_status | VARCHAR(40) | NOT NULL |
| changed_by_user_id | BIGINT | NOT NULL, external Identity ID |
| reason | VARCHAR(1000) | nullable |
| changed_at | TIMESTAMPTZ | NOT NULL |

### `attendance_records`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | FK → bookings.id, UNIQUE if one attendance session per booking |
| check_in_at | TIMESTAMPTZ | nullable |
| check_out_at | TIMESTAMPTZ | nullable |
| check_in_method | VARCHAR(30) | nullable; method requires product decision |
| check_out_method | VARCHAR(30) | nullable |
| check_in_latitude | NUMERIC(10,7) | nullable, only if location capture approved |
| check_in_longitude | NUMERIC(10,7) | nullable |
| check_out_latitude | NUMERIC(10,7) | nullable |
| check_out_longitude | NUMERIC(10,7) | nullable |
| status | VARCHAR(30) | NOT NULL |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `working_hours_records`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | FK → bookings.id |
| attendance_record_id | BIGINT | nullable, FK → attendance_records.id |
| submitted_by_user_id | BIGINT | NOT NULL, external Identity ID |
| work_date | DATE | NOT NULL |
| start_time | TIMESTAMPTZ | NOT NULL |
| end_time | TIMESTAMPTZ | NOT NULL, CHECK > start_time |
| break_minutes | INTEGER | NOT NULL DEFAULT 0, CHECK >= 0 |
| total_minutes | INTEGER | NOT NULL, CHECK >= 0 |
| status | VARCHAR(30) | NOT NULL |
| reviewed_by_user_id | BIGINT | nullable, external Identity ID |
| reviewed_at | TIMESTAMPTZ | nullable |
| review_note | VARCHAR(1000) | nullable |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `work_completions`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| booking_id | BIGINT | FK → bookings.id, UNIQUE |
| completed_at | TIMESTAMPTZ | NOT NULL |
| completed_by_user_id | BIGINT | NOT NULL, external Identity ID |
| confirmation_status | VARCHAR(30) | NOT NULL |
| notes | VARCHAR(1000) | nullable |

## 4. Relationships

```text
bookings (1) ---- (*) booking_status_history
bookings (1) ---- (0..1) attendance_records
bookings (1) ---- (*) working_hours_records
attendance_records (1) ---- (*) working_hours_records (optional link)
bookings (1) ---- (0..1) work_completions

bookings.employer_user_id -> Identity user ID (logical reference)
bookings.worker_profile_id -> Workforce worker profile ID (logical reference)
bookings.service_area_id -> Workforce service area ID (logical reference)
```

Use real FK constraints for tables owned by this module. Cross-module IDs are logical references validated by application services, not cross-module JPA associations.

## 5. Proposed status model (must be approved)

Possible booking states:

```text
PENDING
  -> ACCEPTED
  -> REJECTED
  -> CANCELLED

ACCEPTED
  -> IN_PROGRESS
  -> CANCELLED

IN_PROGRESS
  -> COMPLETED
  -> DISPUTED (if dispute flow is adopted)
```

Do not permit arbitrary status changes from clients. Provide explicit action endpoints and enforce allowed transitions in the service layer. Add states only after product approval.

Possible hours states: `SUBMITTED`, `APPROVED`, `REJECTED`, `CORRECTION_REQUESTED`.  
Possible attendance states: `NOT_STARTED`, `CHECKED_IN`, `CHECKED_OUT`, `FLAGGED`.

## 6. API proposal

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/bookings` | Create booking |
| GET | `/api/v1/bookings` | List bookings for current actor |
| GET | `/api/v1/bookings/{bookingId}` | Booking detail |
| POST | `/api/v1/bookings/{bookingId}/accept` | Worker accepts |
| POST | `/api/v1/bookings/{bookingId}/reject` | Worker rejects |
| POST | `/api/v1/bookings/{bookingId}/cancel` | Cancel under policy |
| POST | `/api/v1/bookings/{bookingId}/check-in` | Record check-in |
| POST | `/api/v1/bookings/{bookingId}/check-out` | Record check-out |
| POST | `/api/v1/bookings/{bookingId}/hours` | Submit hours |
| POST | `/api/v1/bookings/{bookingId}/hours/{hoursId}/approve` | Approve hours |
| POST | `/api/v1/bookings/{bookingId}/hours/{hoursId}/reject` | Reject hours |
| POST | `/api/v1/bookings/{bookingId}/complete` | Confirm completion |

All endpoints require authorization except any explicitly approved public endpoint. List APIs are paginated.

## 7. Create-booking validation

The architecture PDF's example requires:
- `workerId` required and eligible.
- `startTime` and `endTime` required valid timestamps.
- `endTime` after `startTime`.
- `locationId` valid and accessible.
- Notes within configured maximum length.
- Availability and booking overlap checked again at creation; do not rely on an earlier search result.

Use a transaction and concurrency-safe overlap prevention. A basic application-level check alone can race under concurrent requests; consider PostgreSQL exclusion constraints for time ranges if the final data model and scheduling rules support them. Otherwise use suitable locking/transaction isolation and tests.

## 8. Cross-module contracts and events

- Call Workforce application service to validate worker, employer and service area.
- Use current actor from Shared/Identity security context.
- Publish `BookingCreatedEvent`, `BookingStatusChangedEvent`, and `WorkCompletedEvent` after successful transaction commit.
- Trust consumes completed booking information to determine review eligibility.
- Payment consumes an approved payable-work summary; Payment must not calculate amounts from untrusted client input.
- Notification consumes typed events.
- Expose `BookingQueryService` and `PayableWorkSummary` as a narrow public contract.

For reliable event delivery, consider an outbox table if losing an event between DB commit and event publication would be unacceptable. This is a design decision, not mandated by the initial architecture.

## 9. Validation, security and tests

- Only employer owner can create bookings for their account.
- Only assigned worker/employer/admin can view a booking, subject to policy.
- Only allowed actor can accept/reject/cancel/approve.
- Check current booking state for every action.
- Prevent overlapping worker bookings according to approved status/time policy.
- Prevent duplicate check-in/out and invalid time sequences.
- Calculate `total_minutes` server-side; do not trust client-calculated totals.
- Test time zones, daylight-saving edge cases if relevant, concurrency, state transitions, ownership, duplicate requests and event publication.

## 10. AI file-generation prompt

> Implement Work Management from this specification, file by file. Generate Flyway schema, entities, enums, repositories, request/response DTOs, mappers, application services, controllers and tests in that order. Keep booking, attendance, hours and completion in separate feature packages. Enforce state transitions, ownership, overlap checks, transaction boundaries and server-side time calculations. Use Workforce/Identity service contracts rather than their repositories. Publish typed events for Notification, Trust and Payment. Clearly flag all unresolved booking, cancellation, attendance, break, overtime and payable-hour policies; do not silently choose them.
