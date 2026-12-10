# Architecture

Enterprise IAM is a **modular monolith**: one Spring Boot application, one PostgreSQL database, Redis for short lived
state, and a separate React single page app. There are no microservices on purpose. Everything in this system shares
one transaction boundary and one security model, and splitting it would add network failure modes without adding value.

```mermaid
flowchart LR
    Browser["Browser (React + TypeScript)"] -->|"HTTPS: /, /assets"| Nginx
    Browser -->|"/api, /oauth2"| Nginx["nginx (Docker) or Vite proxy (dev)"]
    Nginx --> API["Spring Boot API :8080"]
    API --> PG[("PostgreSQL 16")]
    API --> Redis[("Redis 7")]
    API -->|SMTP| Mail["Mailpit (dev) or your SMTP server"]
    API -->|OIDC| Google["Google (optional)"]
```

The browser only ever talks to one origin. nginx (in Docker) or the Vite dev server serves the app and forwards `/api`,
`/oauth2` and `/login/oauth2` to the backend. That keeps the refresh cookie `SameSite=Strict` without any cross origin tricks.

## Backend layout

Package root: `com.enterprise.iam`. Dependencies point downwards: controller, service, repository.

| Package | Responsibility |
|---|---|
| `controller` | HTTP only: routing, `@Valid`, `@PreAuthorize` permission checks, status codes. No business logic. |
| `service` | Business rules and transactions: `AuthService`, `AccountService`, `RefreshTokenService`, `MfaService`, `UserService`, `RoleService`, `OrganizationService`, `AccessRequestService`, `AuditService`, `AuditQueryService`, `DashboardService`, `BootstrapService`. |
| `security` | JWT service, authentication filter, `IamUserPrincipal`, `AccessPolicy` (tenant and escalation rules), rate limiter, cookies, OAuth2 handlers. `security.crypto` holds dependency free TOTP, Base32, AES-GCM and token hashing. |
| `domain` | JPA entities and enums. Plain getters and setters, no Lombok. |
| `repository` | Spring Data interfaces and `Specification` builders for filtering. |
| `dto` | Request and response records. Entities never leave the service layer. |
| `mapper` | Entity to DTO conversion. |
| `validation` | `@StrongPassword` and the shared `PasswordPolicy`. |
| `exception` | `ApiException` and the global handler that produces one error shape. |
| `config` | Typed configuration (`AppProperties`), `SecurityConfig`, OAuth2 client, OpenAPI. |

## How a request is authorized

Authorization is layered. Each layer is enforced on the server, and the frontend checks are only a convenience.

1. **Rate limit filter.** Per client address, with tight limits on login, MFA, registration, password reset and refresh.
2. **JWT filter.** Verifies signature, issuer, expiry and token purpose, rejects revoked tokens, then **reloads the user,
   roles and permissions from the database on every request**. Role changes, locks, deactivation and organization
   suspension therefore apply to the very next request, whatever the token claims.
3. **URL rules.** Only the public authentication endpoints are open; everything else under `/api` needs authentication.
4. **Method security.** `@PreAuthorize("hasAuthority('USER_READ')")` on every controller method that needs a permission.
5. **Service rules.** Rules that depend on the data live in `AccessPolicy` and the services:
   tenant isolation, rank comparison, "cannot grant permissions you do not hold", ownership of access requests and sessions.

### Multi-tenancy

Every user belongs to exactly one organization (`users.organization_id`). Services never load a user, role,
access request or organization by id alone; they load it **scoped to the caller's organization**
(`findByIdAndOrganizationId`). Anything that belongs to another tenant answers `404`, identical to a missing record,
so ids cannot be probed. The only cross tenant actor is a `SUPER_ADMIN` who belongs to the platform organization;
a role named `SUPER_ADMIN` inside an ordinary tenant grants nothing (see `AccessPolicyTest`).

### Privilege escalation rules

| Rule | Enforced in |
|---|---|
| Assigning roles needs `ROLE_ASSIGN` | `@PreAuthorize` and `AccessPolicy` |
| You can only assign roles of a lower rank than your own highest role | `AccessPolicy.requireCanAssign` |
| You can only hand out a role whose permissions are a subset of your own | `AccessPolicy.requireCanAssign` |
| `SUPER_ADMIN` can only be assigned by a super admin, and only to platform staff | `AccessPolicy.requireCanAssign` |
| You can only manage users whose rank is lower than yours | `AccessPolicy.requireCanManage` |
| Nobody changes their own roles, or locks, deactivates or deletes themselves | `UserService` |
| Custom roles cannot contain permissions the creator lacks, or rank at or above the creator | `RoleService`, `AccessPolicy` |
| System roles cannot be edited or deleted | `RoleService` |

Blocked attempts are written to the audit log as `PRIVILEGE_ESCALATION_BLOCKED`.

## Sessions and tokens

* **Access token**: JWT, HS256, 15 minutes, kept in memory by the frontend. Carries user id, session id and a purpose
  claim, so the short lived MFA challenge token can never be used as an access token.
* **Refresh token**: 256 bit random value in an HttpOnly, SameSite=Strict cookie scoped to `/api/v1/auth`. Only its
  SHA-256 hash is stored. Every refresh **rotates** it. Presenting an already rotated token is treated as theft and
  revokes the entire session family.
* **Revocation**: logging out, ending a session, changing or resetting a password, locking or deactivating a user
  revoke refresh tokens and put the session on a Redis denylist so access tokens stop working immediately.
  Even without the denylist, the per request database check stops locked, deactivated and suspended accounts.
* **Concurrency**: the refresh endpoint locks the token row, so two simultaneous refreshes cannot both succeed.
  The frontend shares a single refresh between parallel calls.

## Transactions and audit logging

`AuditService` and `LoginAttemptService` write in their own transactions (`REQUIRES_NEW`). A failed login, a denied
request or a blocked escalation is therefore still recorded when the surrounding operation throws and rolls back.
Login and refresh methods use `noRollbackFor = ApiException.class` so failure counters and lockouts are committed
even though the call ends with an error response. Audit metadata passes through `AuditSanitizer`, which drops keys
that look like secrets (password, token, code, hash and similar).

## Frontend

React 18, TypeScript (strict), Vite, Tailwind CSS 3, React Router 6, Recharts, lucide icons, IBM Plex Sans.

* `api/client.ts`: fetch wrapper that attaches the in-memory access token, retries once after a shared refresh on `401`,
  and turns error bodies into `ApiError` (with the backend's `code`).
* `auth/AuthContext.tsx`: session state. On load it tries the refresh cookie, so a page reload keeps you signed in
  without storing any token in `localStorage`.
* `auth/RequireAuth.tsx`: route guard by permission. UI only; the backend decides.
* `pages/*`: the 13 requested screens plus email verification, password reset and the Google callback.
* Every list uses one pattern for loading, error and empty states (`DataBoundary`).

## Configuration

All settings are in `application.yml` and come from environment variables (see `.env.example`). Secrets have no
defaults. The application refuses to start when `JWT_SECRET` or `MFA_ENCRYPTION_KEY` is missing, too short, or still a
placeholder. For local runs, `application.yml` also imports `../.env` automatically.

## Key trade-offs

| Decision | Reason | Cost |
|---|---|---|
| Reload principal from the database on each request | Instant effect of role changes, locks and suspensions | One extra query per request |
| HS256 signing with a shared secret | Single service, simplest safe option | Rotating the key signs everyone out; use RS256 and a JWKS endpoint if other services must verify tokens |
| Redis denylist fails closed | A revocation list that silently fails would be worse than an outage | A Redis outage makes authentication unavailable |
| `423 Locked` on a locked account | Clear message for real users | Reveals that the account exists and was targeted; documented in `SECURITY.md` |
| Google sign-in only links existing accounts | A new account needs an organization | Users must be invited first |
| Admins invite users, who set their own password from an emailed link | No admin ever knows a password | Needs working outbound email |
