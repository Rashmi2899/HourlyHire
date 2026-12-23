# Group 1 — Foundation & Identity

**Package ownership:** `com.hourlyhire.shared` and `com.hourlyhire.identity`  
**Purpose:** Provide common application infrastructure and account authentication/authorization.

## 1. Scope and boundaries

### Shared (technical foundation)
- Application-wide configuration and properties.
- Standard success/error response models and pagination metadata.
- Global exception handling.
- Security configuration and JWT request authentication infrastructure.
- Correlation/request ID and structured logging support.
- Common validation/error utilities where genuinely reusable.

### Identity (business capability)
- User account registration and lifecycle.
- Login and logout/revocation policy.
- Password hashing and reset.
- Email verification.
- JWT access and refresh token lifecycle.
- Roles and permissions.
- Account activation, suspension and status checks.

Shared must not become a dumping ground for business services. Identity owns user, role and token persistence.

## 2. Proposed package/file structure

```text
shared/
  config/
    ApplicationProperties.java
    OpenApiConfig.java
    TimeConfig.java
  security/
    SecurityConfig.java
    JwtAuthenticationFilter.java
    JwtTokenProvider.java
    CurrentUser.java
    CurrentUserProvider.java
    RestAuthenticationEntryPoint.java
    RestAccessDeniedHandler.java
  response/
    ApiResponse.java
    ApiErrorResponse.java
    FieldErrorDetail.java
    PaginationMetadata.java
  exception/
    GlobalExceptionHandler.java
    BusinessException.java
    ResourceNotFoundException.java
    ConflictException.java
  observability/
    CorrelationIdFilter.java
    CorrelationIdProvider.java

identity/
  controller/
    AuthController.java
    UserController.java
  service/
    AuthService.java
    UserAccountService.java
    RefreshTokenService.java
    PasswordResetService.java
    EmailVerificationService.java
    RoleService.java
  service/impl/
    AuthServiceImpl.java
    UserAccountServiceImpl.java
    RefreshTokenServiceImpl.java
    PasswordResetServiceImpl.java
    EmailVerificationServiceImpl.java
    RoleServiceImpl.java
  repository/
    UserAccountRepository.java
    RoleRepository.java
    UserRoleRepository.java
    RefreshTokenRepository.java
    PasswordResetTokenRepository.java
    EmailVerificationTokenRepository.java
  entity/
    UserAccount.java
    Role.java
    UserRole.java
    RefreshToken.java
    PasswordResetToken.java
    EmailVerificationToken.java
  dto/request/
    RegisterRequest.java
    LoginRequest.java
    RefreshTokenRequest.java
    ForgotPasswordRequest.java
    ResetPasswordRequest.java
    VerifyEmailRequest.java
  dto/response/
    AuthTokenResponse.java
    UserSummaryResponse.java
  enums/
    AccountStatus.java
    TokenStatus.java
```

Adapt interfaces/implementation naming to the repository's existing conventions; do not duplicate existing classes.

## 3. Proposed database schema

All tables are owned by Identity except no database table is required for Shared.

### `user_accounts`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| public_id | VARCHAR(40) | UNIQUE, optional public identifier |
| full_name | VARCHAR(150) | NOT NULL |
| email | VARCHAR(254) | NOT NULL, UNIQUE (normalized lowercase) |
| phone_number | VARCHAR(25) | nullable; unique if supplied |
| password_hash | VARCHAR(255) | NOT NULL |
| status | VARCHAR(30) | NOT NULL; e.g. PENDING_VERIFICATION, ACTIVE, SUSPENDED, CLOSED |
| email_verified_at | TIMESTAMPTZ | nullable |
| last_login_at | TIMESTAMPTZ | nullable |
| created_at | TIMESTAMPTZ | NOT NULL |
| updated_at | TIMESTAMPTZ | NOT NULL |

### `roles`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| code | VARCHAR(50) | NOT NULL, UNIQUE; e.g. WORKER, EMPLOYER, ADMIN |
| name | VARCHAR(100) | NOT NULL |
| description | VARCHAR(255) | nullable |

### `user_roles`
| Column | Type | Rules |
|---|---|---|
| user_id | BIGINT | FK → user_accounts.id |
| role_id | BIGINT | FK → roles.id |
| assigned_at | TIMESTAMPTZ | NOT NULL |
| assigned_by | BIGINT | nullable; actor user id |

Composite PK: `(user_id, role_id)`. Confirm whether roles are global account roles or organization-scoped before expanding this table.

### `refresh_tokens`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → user_accounts.id |
| token_hash | VARCHAR(255) | NOT NULL, UNIQUE; store hash, not raw token |
| expires_at | TIMESTAMPTZ | NOT NULL |
| revoked_at | TIMESTAMPTZ | nullable |
| created_at | TIMESTAMPTZ | NOT NULL |
| device_label | VARCHAR(150) | nullable |

### `password_reset_tokens`
| Column | Type | Rules |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → user_accounts.id |
| token_hash | VARCHAR(255) | NOT NULL, UNIQUE |
| expires_at | TIMESTAMPTZ | NOT NULL |
| used_at | TIMESTAMPTZ | nullable |
| created_at | TIMESTAMPTZ | NOT NULL |

### `email_verification_tokens`
Use the same token fields as password reset, with `user_id`, `token_hash`, `expires_at`, `used_at`, `created_at`.

### Relationships

```text
user_accounts 1 --- * refresh_tokens
user_accounts 1 --- * password_reset_tokens
user_accounts 1 --- * email_verification_tokens
user_accounts * --- * roles (through user_roles)
```

No JPA relationship to Workforce profile entities is required. Workforce stores `user_id` as an external module identifier and validates it through an Identity application service.

## 4. API proposal

| Method | Endpoint | Purpose | Access |
|---|---|---|---|
| POST | `/api/v1/auth/register` | Create account | Public |
| POST | `/api/v1/auth/login` | Authenticate | Public |
| POST | `/api/v1/auth/refresh` | Issue new access token | Refresh token |
| POST | `/api/v1/auth/logout` | Revoke current refresh token/session | Authenticated |
| POST | `/api/v1/auth/forgot-password` | Start reset flow | Public, rate limited |
| POST | `/api/v1/auth/reset-password` | Set new password using token | Public, token |
| POST | `/api/v1/auth/verify-email` | Verify email token | Public, token |
| GET | `/api/v1/users/me` | Current account summary | Authenticated |
| PATCH | `/api/v1/users/me` | Update allowed account fields | Authenticated |
| GET | `/api/v1/admin/users/{userId}` | Admin account lookup | Admin |

Do not return password hashes, raw token hashes, or sensitive token values in normal user DTOs.

## 5. Core workflows

### Registration
1. Validate request fields.
2. Normalize email.
3. Check duplicate email/phone.
4. Hash password using a strong password encoder.
5. Create user with pending/active status according to approved verification policy.
6. Assign permitted initial role(s); never accept arbitrary ADMIN role from public input.
7. Create verification token and trigger email delivery through Notification's published contract/event.
8. Return safe user response.

### Login
1. Find normalized email.
2. Verify password.
3. Check account status and required verification policy.
4. Issue short-lived access token and refresh token.
5. Persist only refresh-token hash.
6. Record last login.
7. Return token response with expiry metadata.

### Authorization
- JWT identifies account and approved authorities; authorization must also check resource ownership and business state.
- Use 401 for missing/invalid authentication and 403 for authenticated but unauthorized access.
- Ensure security-filter failures use the same error envelope as controller exceptions.

## 6. DTO validation

- `fullName`: nonblank, bounded length.
- `email`: nonblank, valid email format, max 254.
- `password`: nonblank and policy-compliant; never log it.
- `phoneNumber`: optional; validate normalized format if supplied.
- Refresh/reset/verification token: nonblank and bounded.
- Never bind entity objects directly from request JSON.

## 7. Service contracts for other modules

Expose narrow interfaces, for example:

```java
public interface IdentityQueryService {
    boolean userExistsAndActive(Long userId);
    UserIdentityView getIdentity(Long userId);
}
```

`UserIdentityView` must be a safe read-only DTO. Other modules must not inject `UserAccountRepository`.

## 8. Security and operational requirements

- BCrypt or another approved adaptive password hash.
- JWT signing key from environment/secret manager, never source control.
- Validate issuer, audience if configured, signature, expiry and token type.
- Keep access token short-lived; define refresh rotation/revocation policy.
- Rate-limit login, password reset and verification endpoints.
- Avoid account-enumeration leaks in forgot-password responses.
- Never log passwords, bearer tokens or reset tokens.
- Use TLS outside local development.
- Seed minimum roles through a controlled migration/initializer; do not seed a production admin password.

## 9. Tests

- Registration success, duplicate email, invalid request.
- Password is hashed and never returned.
- Login success, bad password, inactive account.
- Expired/revoked/invalid refresh token.
- Password reset token expiry and single use.
- Role/permission checks and 401/403 envelope.
- Current-user endpoint cannot access another user's data.
- Repository integration tests against PostgreSQL/Testcontainers if available.

## 10. AI file-generation prompt

Use the project-wide prompt in `00_PROJECT_GUIDE.md`, then add:

> Implement only Shared and Identity as specified. Inspect the current project first and preserve its existing Spring Boot version and dependencies. Generate the shared response, exception, security and observability infrastructure before Identity. Implement Identity entities, repositories, DTOs, services and controllers in dependency order. Use BCrypt, hashed refresh/reset/verification tokens, normalized unique email, safe DTOs and role-safe registration. Add Flyway migrations and tests. Do not implement unapproved verification, role, token-lifetime or account-closure policies without identifying them as decisions requiring approval.
