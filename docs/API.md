# API reference

Base path: `/api/v1`. All bodies are JSON. When the application is running, the full interactive OpenAPI
description is served by Swagger UI at `http://localhost:8080/swagger-ui.html` (raw document at `/v3/api-docs`).
Swagger can be switched off with `SWAGGER_ENABLED=false`.

## Conventions

**Authentication.** `POST /auth/login` returns a short lived access token (15 minutes). Send it as
`Authorization: Bearer <token>`. A long lived refresh token is delivered only as an HttpOnly cookie named
`iam_refresh`, scoped to `/api/v1/auth`. `POST /auth/refresh` trades it for a new access token and a new cookie.
Cookie based endpoints (`/auth/refresh`, `/auth/logout`) also require the header `X-Requested-With: XMLHttpRequest`.

**Errors.** Every failure has the same shape (RFC 7807 style). `code` is stable and meant for programs, `detail` is for people.

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "Only a super administrator can assign SUPER_ADMIN",
  "code": "SUPER_ADMIN_NOT_ASSIGNABLE",
  "timestamp": "2026-12-06T12:00:00Z"
}
```

Validation failures use `code: VALIDATION_FAILED` and add `errors`, a map of field name to message.
Unknown JSON fields are rejected with `400 MALFORMED_REQUEST` (this is the mass assignment defence).

| Status | Meaning |
|---|---|
| 400 | Invalid input, unknown field, or a rule such as a weak password |
| 401 | Missing, expired, revoked or invalid token; wrong credentials |
| 403 | Authenticated but not allowed (missing permission, rank or privilege escalation attempt) |
| 404 | Does not exist, **or belongs to another organization** (the two are deliberately indistinguishable) |
| 409 | Conflict with current state, for example a duplicate email or a request that was already decided |
| 423 | Account locked |
| 429 | Rate limited; see the `Retry-After` header |

**Pagination.** List endpoints accept `page` (from 0), `size` (1 to 100) and, where it makes sense, `sortBy` and
`direction`. Only whitelisted sort fields are honoured. Responses look like
`{ "content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }`.

## Endpoints

"Needs" shows the permission enforced with `@PreAuthorize`. "Signed in" means any authenticated user; those
endpoints enforce ownership or tenant rules inside the service instead. "Public" means no token.

### Access requests

| Method | Path | Needs | What it does |
|---|---|---|---|
| POST | `/api/v1/access-requests` | ACCESS_REQUEST_CREATE | Request access to a restricted resource |
| GET | `/api/v1/access-requests/mine` | Signed in | The caller's own requests |
| GET | `/api/v1/access-requests` | ACCESS_REQUEST_READ | Every request in the organization (reviewers) |
| GET | `/api/v1/access-requests/{id}` | Signed in | One request with its full history |
| POST | `/api/v1/access-requests/{id}/approve` | ACCESS_REQUEST_APPROVE | Approve a request |
| POST | `/api/v1/access-requests/{id}/reject` | ACCESS_REQUEST_APPROVE | Reject a request; a comment is required |
| POST | `/api/v1/access-requests/{id}/comments` | Signed in | Add a comment to a request |
| POST | `/api/v1/access-requests/{id}/cancel` | Signed in | Cancel your own pending request |

### Audit logs

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/audit-logs` | AUDIT_READ | Search the audit trail of the organization |

### Authentication

| Method | Path | Needs | What it does |
|---|---|---|---|
| POST | `/api/v1/auth/register` | Public | Create an organization and its first administrator; sends a verification email |
| POST | `/api/v1/auth/verify-email` | Public | Confirm an email address with the token from the verification email |
| POST | `/api/v1/auth/resend-verification` | Public | Send the verification email again |
| POST | `/api/v1/auth/login` | Public | Sign in with email and password. Returns tokens, or an MFA challenge when MFA is enabled |
| POST | `/api/v1/auth/login/mfa` | Public | Finish sign-in with a TOTP code |
| POST | `/api/v1/auth/refresh` | Public | Exchange the refresh cookie for a new access token and a rotated refresh cookie |
| POST | `/api/v1/auth/logout` | Public | End the current session |
| POST | `/api/v1/auth/logout-all` | Signed in | End every session of the current user |
| POST | `/api/v1/auth/forgot-password` | Public | Request a password reset email |
| POST | `/api/v1/auth/reset-password` | Public | Choose a new password with the token from the reset or invitation email |
| POST | `/api/v1/auth/change-password` | Signed in | Change the password of the signed-in user and end their other sessions |
| GET | `/api/v1/auth/sessions` | Signed in | List the active sessions of the signed-in user |
| DELETE | `/api/v1/auth/sessions/{sessionId}` | Signed in | Revoke one of the signed-in user's own sessions |
| GET | `/api/v1/auth/providers` | Public | Which external sign-in providers are enabled |

### Dashboard

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/dashboard` | DASHBOARD_READ | Headline numbers, login activity and recent security events |

### Multi-factor authentication

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/mfa/status` | Signed in | Whether MFA is enabled for the signed-in user |
| POST | `/api/v1/mfa/setup` | Signed in | Start enrollment: returns the shared secret and an otpauth URI for a QR code |
| POST | `/api/v1/mfa/enable` | Signed in | Finish enrollment by proving the authenticator app works |
| POST | `/api/v1/mfa/disable` | Signed in | Turn MFA off; requires the password and a current code |

### Organizations

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/organizations` | ORGANIZATION_READ | Organizations visible to the caller: all of them for platform admins, otherwise their own |
| POST | `/api/v1/organizations` | ORGANIZATION_CREATE | Create an organization with its first administrator (platform admins only) |
| GET | `/api/v1/organizations/{id}` | ORGANIZATION_READ | Get one organization |
| PATCH | `/api/v1/organizations/{id}` | ORGANIZATION_MANAGE | Change organization settings |
| POST | `/api/v1/organizations/{id}/suspend` | ORGANIZATION_CREATE | Suspend an organization and end all its sessions (platform admins only) |
| POST | `/api/v1/organizations/{id}/activate` | ORGANIZATION_CREATE | Reactivate an organization (platform admins only) |
| GET | `/api/v1/organizations/{id}/members` | ORGANIZATION_READ | Members of an organization |

### Profile

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/me` | Signed in | The signed-in user with roles, permissions and organization settings |
| PATCH | `/api/v1/me` | Signed in | Update your own name |

### Roles and permissions

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/roles` | ROLE_READ | Roles available in the organization, with the permissions each one carries |
| POST | `/api/v1/roles` | ROLE_MANAGE | Create a custom role |
| PUT | `/api/v1/roles/{id}` | ROLE_MANAGE | Change a custom role's description, rank or permissions |
| DELETE | `/api/v1/roles/{id}` | ROLE_MANAGE | Delete a custom role that nobody holds |
| GET | `/api/v1/permissions` | PERMISSION_READ | The permission catalog |

### Users

| Method | Path | Needs | What it does |
|---|---|---|---|
| GET | `/api/v1/users` | USER_READ | Search and filter users of the organization |
| POST | `/api/v1/users` | USER_CREATE | Create a user and send an invitation email |
| GET | `/api/v1/users/{id}` | USER_READ | Get one user |
| PATCH | `/api/v1/users/{id}` | USER_UPDATE | Update name, department or job title |
| PUT | `/api/v1/users/{id}/roles` | ROLE_ASSIGN | Replace the roles of a user |
| POST | `/api/v1/users/{id}/lock` | USER_LOCK | Lock an account |
| POST | `/api/v1/users/{id}/unlock` | USER_LOCK | Unlock an account and clear failed attempts |
| POST | `/api/v1/users/{id}/deactivate` | USER_UPDATE | Deactivate an account |
| POST | `/api/v1/users/{id}/activate` | USER_UPDATE | Reactivate an account |
| POST | `/api/v1/users/{id}/mfa/reset` | USER_UPDATE | Remove a user's MFA enrollment so they can enroll again |
| DELETE | `/api/v1/users/{id}` | USER_DELETE | Delete a user (personal data is removed, audit history is kept) |
| GET | `/api/v1/users/{id}/activity` | AUDIT_READ | Activity of a user from the audit trail |

## Examples

The bodies below show the shapes defined by the request and response records in `backend/src/main/java/com/enterprise/iam/dto`.
Values are illustrative.

### Register an organization

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"ada@example.com","password":"Str0ng!Passw0rd#1","firstName":"Ada","lastName":"Lovelace","organizationName":"Analytical Engines"}'
```

`202 Accepted`. The answer is identical whether or not the address already exists.

```json
{ "message": "If the address can be used, a verification email is on its way." }
```

### Sign in

```bash
curl -i -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"ada@example.com","password":"Str0ng!Passw0rd#1"}'
```

```json
{ "accessToken": "eyJhbGciOi...", "tokenType": "Bearer", "expiresIn": 900, "mfaSetupRequired": false }
```

The response also carries `Set-Cookie: iam_refresh=...; Path=/api/v1/auth; HttpOnly; SameSite=Strict`.
When the user has MFA enabled the body is a challenge instead:

```json
{ "mfaRequired": true, "mfaToken": "eyJhbGciOi..." }
```

Finish with `POST /auth/login/mfa` and `{ "mfaToken": "...", "code": "123456" }`.

### Refresh

```bash
curl -X POST http://localhost:8080/api/v1/auth/refresh \
  -H "X-Requested-With: XMLHttpRequest" \
  --cookie "iam_refresh=<token>"
```

Presenting a refresh token that was already rotated revokes the whole session and answers `401`.

### Who am I

```bash
curl http://localhost:8080/api/v1/me -H "Authorization: Bearer $TOKEN"
```

```json
{
  "user": { "id": "5f0c...", "email": "ada@example.com", "fullName": "Ada Lovelace", "status": "ACTIVE",
            "roles": [ { "id": "1a2b...", "name": "ADMIN", "rank": 80 } ], "mfaEnabled": false },
  "permissions": [ "ACCESS_REQUEST_APPROVE", "AUDIT_READ", "USER_CREATE", "USER_READ" ],
  "mfaSetupRequired": false,
  "organization": { "id": "9c1d...", "name": "Analytical Engines", "mfaRequired": false, "status": "ACTIVE" }
}
```

### Assign roles (privilege escalation is blocked)

```bash
curl -X PUT http://localhost:8080/api/v1/users/$USER_ID/roles \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"roleIds":["<id of SUPER_ADMIN>"]}'
```

As an organization admin this answers `403`:

```json
{ "status": 403, "code": "SUPER_ADMIN_NOT_ASSIGNABLE", "detail": "Only a super administrator can assign SUPER_ADMIN" }
```

and writes a `PRIVILEGE_ESCALATION_BLOCKED` entry to the audit log.

### Create a custom role

```bash
curl -X POST http://localhost:8080/api/v1/roles \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"AUDITOR","description":"Reads audit logs","rank":30,"permissionCodes":["AUDIT_READ"]}'
```

```json
{ "id": "7e41...", "name": "AUDITOR", "description": "Reads audit logs", "rank": 30, "system": false,
  "permissions": ["AUDIT_READ"], "assignable": true }
```

### Request and approve access

```bash
curl -X POST http://localhost:8080/api/v1/access-requests -H "Authorization: Bearer $EMPLOYEE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"resourceName":"Finance share","accessLevel":"WRITE","justification":"Needed to close the quarter"}'

curl -X POST http://localhost:8080/api/v1/access-requests/$ID/approve -H "Authorization: Bearer $MANAGER_TOKEN" \
  -H "Content-Type: application/json" -d '{"comment":"Approved for 30 days"}'
```

```json
{ "id": "c3d4...", "status": "APPROVED", "resourceName": "Finance share", "accessLevel": "WRITE",
  "requester": { "name": "Tom Becker" }, "reviewer": { "name": "Priya Nair" },
  "history": [ { "type": "CREATED" }, { "type": "APPROVED", "body": "Approved for 30 days" } ] }
```

### Search the audit log

```bash
curl "http://localhost:8080/api/v1/audit-logs?action=LOGIN_FAILURE&outcome=FAILURE&from=2026-12-01T00:00:00Z&size=25" \
  -H "Authorization: Bearer $TOKEN"
```

```json
{ "content": [ { "action": "LOGIN_FAILURE", "outcome": "FAILURE", "actorEmail": "tom@example.com",
                 "ipAddress": "203.0.113.9", "metadata": { "reason": "BAD_PASSWORD", "failedAttempts": 3 },
                 "createdAt": "2026-12-06T09:14:02Z" } ],
  "page": 0, "size": 25, "totalElements": 1, "totalPages": 1 }
```
