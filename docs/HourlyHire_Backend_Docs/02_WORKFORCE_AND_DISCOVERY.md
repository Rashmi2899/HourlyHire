# Group 2 — Workforce & Discovery

**Package ownership:** `com.hourlyhire.workforce`  
**Purpose:** Manage worker/employer profiles and provide searchable worker discovery.

## 1. Scope

### Workforce
- Employer profile create/read/update.
- Worker profile create/read/update.
- Worker skills and categories.
- Worker availability schedules and unavailable periods.
- Service areas/locations.
- Profile visibility and active state.
- Profile ownership and verification status (only as approved).

### Discovery
- Search eligible workers.
- Filter by category, skills, location/service area, availability and rate where those fields are approved.
- Sort and paginate results.
- Return compact search DTOs, not entities.

Discovery is a feature boundary within this development group, but keep it in its own `discovery` package. Discovery reads Workforce through Workforce-owned query services/repositories within the same group; other groups must use public application services.

## 2. Proposed package/file structure

```text
workforce/
  employer/
    controller/EmployerController.java
    service/EmployerProfileService.java
    service/impl/EmployerProfileServiceImpl.java
    repository/EmployerProfileRepository.java
    entity/EmployerProfile.java
    dto/request/CreateEmployerProfileRequest.java
    dto/request/UpdateEmployerProfileRequest.java
    dto/response/EmployerProfileResponse.java
  worker/
    controller/WorkerController.java
    service/WorkerProfileService.java
    service/impl/WorkerProfileServiceImpl.java
    repository/WorkerProfileRepository.java
    entity/WorkerProfile.java
    dto/request/CreateWorkerProfileRequest.java
    dto/request/UpdateWorkerProfileRequest.java
    dto/response/WorkerProfileResponse.java
  category/
    controller/CategoryController.java
    service/CategoryService.java
    repository/WorkerCategoryRepository.java
    entity/WorkerCategory.java
  availability/
    controller/AvailabilityController.java
    service/AvailabilityService.java
    repository/WorkerAvailabilityRepository.java
    entity/WorkerAvailability.java
    entity/AvailabilityException.java
  servicearea/
    service/ServiceAreaService.java
    repository/WorkerServiceAreaRepository.java
    entity/WorkerServiceArea.java
  discovery/
    controller/WorkerSearchController.java
    service/WorkerSearchService.java
    repository/WorkerSearchRepository.java
    dto/WorkerSearchCriteria.java
    dto/WorkerSearchResult.java
  api/
    WorkforceQueryService.java
    WorkforceCommandService.java
```

Use a shared mapper package only if mapping logic warrants it. Avoid an oversized generic service.

## 3. Proposed database schema

`user_id` references the Identity module's `user_accounts.id` logically. Do **not** create cross-module JPA entity relationships; use a scalar ID and validate with Identity's public service.

### `employer_profiles`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | NOT NULL, UNIQUE, external Identity ID |
| organization_name | VARCHAR(180) | nullable if individual employer |
| contact_name | VARCHAR(150) | NOT NULL |
| description | TEXT | nullable |
| status | VARCHAR(30) | NOT NULL |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `worker_profiles`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | NOT NULL, UNIQUE, external Identity ID |
| display_name | VARCHAR(150) | NOT NULL |
| bio | TEXT | nullable |
| experience_years | NUMERIC(4,1) | nullable, CHECK >= 0 |
| hourly_rate | NUMERIC(12,2) | nullable until pricing policy approved |
| currency | CHAR(3) | nullable/required when rate is set |
| profile_status | VARCHAR(30) | NOT NULL |
| verification_status | VARCHAR(30) | NOT NULL only if verification is in scope |
| created_at, updated_at | TIMESTAMPTZ | NOT NULL |

### `worker_categories`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| name | VARCHAR(100) | NOT NULL, UNIQUE |
| description | VARCHAR(500) | nullable |
| active | BOOLEAN | NOT NULL DEFAULT true |

### `worker_profile_categories`
| Column | Type | Rules |
|---|---|---|
| worker_profile_id | BIGINT | FK → worker_profiles.id |
| category_id | BIGINT | FK → worker_categories.id |
| created_at | TIMESTAMPTZ | NOT NULL |

Composite PK `(worker_profile_id, category_id)`.

### `worker_skills`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| worker_profile_id | BIGINT | FK → worker_profiles.id |
| skill_name | VARCHAR(100) | NOT NULL |
| skill_level | VARCHAR(30) | nullable; controlled values if approved |
| years_experience | NUMERIC(4,1) | nullable, CHECK >= 0 |

Consider a normalized skill catalogue later if skill search requires standardization. For initial delivery, normalized `skill_name` is acceptable only if product approves free-text skills.

### `worker_availability`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| worker_profile_id | BIGINT | FK → worker_profiles.id |
| day_of_week | SMALLINT | NOT NULL, CHECK 1–7 |
| start_time | TIME | NOT NULL |
| end_time | TIME | NOT NULL, CHECK end_time > start_time |
| active | BOOLEAN | NOT NULL DEFAULT true |

### `availability_exceptions`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| worker_profile_id | BIGINT | FK → worker_profiles.id |
| unavailable_from | TIMESTAMPTZ | NOT NULL |
| unavailable_to | TIMESTAMPTZ | NOT NULL, CHECK > from |
| reason | VARCHAR(250) | nullable |

### `service_areas`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| name | VARCHAR(120) | NOT NULL |
| city | VARCHAR(100) | NOT NULL |
| state | VARCHAR(100) | nullable |
| country_code | CHAR(2) | NOT NULL |
| postal_code | VARCHAR(20) | nullable |
| latitude | NUMERIC(10,7) | nullable |
| longitude | NUMERIC(10,7) | nullable |
| active | BOOLEAN | NOT NULL DEFAULT true |

### `worker_service_areas`
| Column | Type | Rules |
|---|---|---|
| worker_profile_id | BIGINT | FK → worker_profiles.id |
| service_area_id | BIGINT | FK → service_areas.id |
| created_at | TIMESTAMPTZ | NOT NULL |

Composite PK `(worker_profile_id, service_area_id)`.

## 4. Relationships

```text
Identity.user_accounts (1) ---- (0..1) employer_profiles
Identity.user_accounts (1) ---- (0..1) worker_profiles

worker_profiles (1) ---- (*) worker_skills
worker_profiles (*) ---- (*) worker_categories via worker_profile_categories
worker_profiles (1) ---- (*) worker_availability
worker_profiles (1) ---- (*) availability_exceptions
worker_profiles (*) ---- (*) service_areas via worker_service_areas
```

An account may have both an employer and worker profile only if the product owner confirms this. If not, enforce role/profile rules in the service layer.

## 5. API proposal

### Employer
- `POST /api/v1/employers/me`
- `GET /api/v1/employers/me`
- `PATCH /api/v1/employers/me`
- `GET /api/v1/employers/{employerId}` (visibility/permission rules apply)

### Worker
- `POST /api/v1/workers/me`
- `GET /api/v1/workers/me`
- `PATCH /api/v1/workers/me`
- `GET /api/v1/workers/{workerId}`

### Skills/categories
- `GET /api/v1/categories`
- `PUT /api/v1/workers/me/skills`
- `PUT /api/v1/workers/me/categories`

### Availability/service area
- `GET /api/v1/workers/me/availability`
- `PUT /api/v1/workers/me/availability`
- `POST /api/v1/workers/me/availability-exceptions`
- `DELETE /api/v1/workers/me/availability-exceptions/{exceptionId}`
- `PUT /api/v1/workers/me/service-areas`

### Discovery
- `GET /api/v1/workers/search?categoryId=&skill=&city=&availableFrom=&availableTo=&page=0&size=20`
- `GET /api/v1/workers/{workerId}/availability` (only safe/visible information)

Treat these as proposed endpoints; align final route names with frontend/API agreement.

## 6. Search rules

- Return only active, visible, eligible profiles.
- Apply visibility and authorization constraints before pagination.
- Use an allowlist for sort fields.
- Do not assume a worker is available merely because their recurring schedule matches; check exceptions and confirmed bookings through the Work Management query contract when that integration is available.
- Search results should contain only fields required by the consumer: worker ID, display name, short bio, categories, skills summary, service area labels, approved rate/currency, and availability summary.
- Avoid returning phone/email/address unless the user is authorized and business policy permits it.

## 7. Cross-module contracts

Expose interfaces such as:

```java
public interface WorkforceQueryService {
    WorkerSummary getEligibleWorker(Long workerId);
    boolean workerServesArea(Long workerId, Long serviceAreaId);
    boolean employerExistsAndActive(Long employerUserId);
}
```

Work Management calls these interfaces; it does not inject Workforce repositories. Discovery should expose a search application service if another module needs search functionality.

## 8. Validation and security

- Profile create/update requires authenticated owner or authorized admin.
- Never accept `userId` from public request body as the profile owner; derive actor from security context.
- Validate category and service-area IDs exist and are active.
- Validate time ranges, numeric bounds and currency format.
- Prevent duplicate skills/categories/areas.
- Enforce worker/employer role eligibility through Identity.
- Define profile visibility and verification rules with product owner.

## 9. Tests

- Profile create/read/update and ownership enforcement.
- Duplicate profile per account.
- Category/skill association and validation.
- Availability time-range validation and exceptions.
- Service-area association.
- Search filters, sort allowlist and pagination.
- Hidden/suspended profiles excluded.
- Work Management availability integration contract tests.

## 10. AI file-generation prompt

> Implement Workforce and Discovery from this specification. Keep `workforce` as the owning package and keep Discovery in its own subpackage. Generate entities and Flyway migrations first, then repositories, DTOs, mappers, application services and controllers. Use scalar Identity IDs, not cross-module JPA relationships. Derive profile ownership from the authenticated principal. Add filtering, safe projections, pagination and tests. Do not invent geospatial radius, verification/KYC, rate, or profile-visibility policies; flag missing decisions and implement only approved behaviour.
