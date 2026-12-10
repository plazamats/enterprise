# Enterprise Identity and Access Management (IAM)

A multi-tenant identity and access management platform built with Java 21, Spring Boot 3, Spring Security 6,
PostgreSQL, Redis and a React + TypeScript admin console. It handles sign-in, multi-factor authentication, roles and
fine-grained permissions, tenant isolation, access requests and a tamper-resistant audit trail.

> **Status.** The frontend, database migrations and cryptographic core were built and run. The Spring backend, the
> automated backend tests and the Docker setup are complete source code that **could not be compiled or run in the build
> environment** (no access to Maven Central or Docker). See [docs/VERIFICATION.md](docs/VERIFICATION.md) for the exact list
> and the commands to verify everything on your machine. The application has not had a security review, so this README
> does not claim it is production ready.

## Contents

1. [What problem it solves](#what-problem-it-solves)
2. [Features](#features)
3. [Technology stack](#technology-stack)
4. [Architecture](#architecture)
5. [Database design](#database-design)
6. [Security implementation](#security-implementation)
7. [API documentation](#api-documentation)
8. [Quick start on Windows](#quick-start-on-windows)
9. [Environment setup](#environment-setup)
10. [Running the application](#running-the-application)
11. [Running the tests](#running-the-tests)
12. [Docker deployment](#docker-deployment)
13. [Google sign-in](#google-sign-in)
14. [Screenshots](#screenshots)
15. [Project layout](#project-layout)
16. [Future improvements](#future-improvements)

## What problem it solves

Growing companies lose track of who can do what. People change teams and keep access, administrators hand out powerful
roles to anyone who asks, former staff still have working accounts, and nobody can answer "who changed this, and when?"
after an incident. Software vendors who serve several companies have the additional risk that one customer might see
another's data.

This system gives each organization its own space with:

* a controlled way to onboard people (invitations, verified email, strong passwords, optional MFA);
* roles with explicit permissions, plus a **rank** rule so nobody can grant power they do not have;
* a request and approval workflow for restricted resources, so access is granted on purpose and recorded;
* an audit trail of security events that cannot be edited, even by someone with database access;
* hard isolation between organizations, enforced on the server for every request.

## Features

**Authentication**
* Organization sign-up with email verification, login, logout, sign out everywhere
* JWT access tokens (15 minutes) with rotating refresh tokens in an HttpOnly cookie, reuse detection and revocation
* Password reset, password change, invitation emails for users created by an administrator
* TOTP multi-factor authentication (authenticator apps), encrypted at rest, with replay protection
* Google sign-in (optional) for existing accounts
* Lockout after 5 failed attempts, rate limiting on login, MFA, registration and reset endpoints
* Session list with per-device revocation

**Administration**
* Users: create, search and filter, edit, assign roles, lock and unlock, deactivate, delete, reset MFA, view activity
* Five system roles (`SUPER_ADMIN`, `ADMIN`, `HR_MANAGER`, `MANAGER`, `EMPLOYEE`) and custom roles per organization
* 17 granular permissions such as `USER_CREATE`, `ROLE_ASSIGN`, `AUDIT_READ`, `ACCESS_REQUEST_APPROVE`
* Organizations: settings (name, required MFA, allowed email domain), members; platform admins create and suspend tenants
* Access requests: submit, comment, approve or reject with a reason, cancel, full history
* Audit logs: filter by action, outcome and date; dashboard with totals, sign-in chart and recent security events

**Admin console (React)**: 13 screens plus email verification, password reset and Google callback; dark, responsive,
with loading, error and empty states everywhere, and route protection that mirrors (but never replaces) the backend checks.

## Technology stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3, Spring Web, Spring Security 6, Spring Data JPA (Hibernate), Spring Validation, Spring Mail, Spring OAuth2 Client, Maven |
| Security libraries | JJWT (HS256 JWT), BCrypt, own RFC 6238 TOTP and AES-256-GCM |
| Data | PostgreSQL 16, Flyway migrations, Redis 7 (rate limits and revoked token list) |
| API docs | springdoc OpenAPI and Swagger UI |
| Frontend | React 18, TypeScript (strict), Vite, Tailwind CSS, React Router, Recharts, lucide icons, IBM Plex Sans |
| Tests | JUnit 5, Mockito, Spring Security Test, Testcontainers (PostgreSQL), Vitest and Testing Library |
| Delivery | Docker, Docker Compose, nginx, Mailpit (local email), GitHub Actions, Dependabot |

## Architecture

A modular monolith: controllers (HTTP only) call services (business rules and transactions), which use repositories.
Entities never leave the service layer; DTO records and mappers define the API. Authorization has four layers:
a rate limit filter, a JWT filter that **reloads the user and permissions from the database on every request**,
`@PreAuthorize` permission checks on every endpoint, and tenant and rank rules inside the services.
Details, diagrams and trade-offs: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Database design

15 tables, 16 foreign keys, created by Flyway migrations `V1` (schema) and `V2` (permissions and system roles).

![Entity relationship diagram](docs/erd.png)

Highlights: composite foreign key that makes cross-tenant memberships impossible, case-insensitive unique email,
hashed tokens only, jsonb audit metadata, and a trigger that makes `audit_logs` append-only.
Full notes and Mermaid source: [docs/erd.md](docs/erd.md).

## Security implementation

Every defence is mapped to the code that implements it and the automated test that exercises it in
[docs/SECURITY.md](docs/SECURITY.md). In short: broken access control, IDOR, cross-tenant access, privilege escalation,
brute force, JWT misuse, refresh token replay, mass assignment, SQL injection, CSRF on cookie endpoints,
account enumeration and sensitive data exposure each have a control and at least one test. The same document lists
the known limitations and a checklist for exposing the system to the internet.

Rules worth knowing:
* A user can only assign a role whose rank is **lower** than their own highest role **and** whose permissions they already hold.
* `SUPER_ADMIN` can only be granted by a super admin and only to platform staff.
* Records of another organization answer `404`, exactly like records that do not exist.
* Nobody can change their own roles, or lock, deactivate or delete themselves.

## API documentation

* Interactive: Swagger UI at `http://localhost:8080/swagger-ui.html` once the backend runs.
* Written reference with all 54 endpoints, the permission each needs, error format and example requests and responses:
  [docs/API.md](docs/API.md).

## Quick start on Windows

You need: **Java 21**, **Maven 3.9+**, **Node.js 22**, **Docker Desktop** (with WSL 2), and **Git for Windows** (provides Git Bash).
PostgreSQL does not need to be installed, Docker provides it.

```powershell
# 1. Create .env with random secrets (PowerShell, from the project root)
powershell -ExecutionPolicy Bypass -File infrastructure/scripts/generate-env.ps1 -AdminEmail you@example.com

# 2. Start everything in containers
docker compose build
docker compose up -d
```

Then open **http://localhost:8081** and sign in with the administrator email you passed and the password the script printed
(it is also in `.env` as `BOOTSTRAP_SUPERADMIN_PASSWORD`). Emails (verification, invitations, resets) arrive in
**http://localhost:8025**. Stop with `docker compose down`; add `-v` to also delete the database.

Prefer Git Bash? `bash infrastructure/scripts/generate-env.sh you@example.com` does the same as step 1.

## Environment setup

All configuration comes from environment variables, listed with comments in [.env.example](.env.example).
`.env` is git-ignored. There are no default secrets, and the backend refuses to start when `JWT_SECRET` or
`MFA_ENCRYPTION_KEY` is missing, too short or still a placeholder.

| Variable | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Database name and credentials |
| `REDIS_PASSWORD` | Redis password |
| `JWT_SECRET` | Signs access tokens, at least 32 characters |
| `MFA_ENCRYPTION_KEY` | Base64 of 32 random bytes, encrypts TOTP secrets |
| `BOOTSTRAP_SUPERADMIN_EMAIL`, `BOOTSTRAP_SUPERADMIN_PASSWORD` | First platform administrator, created once on first start |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | Public address of the web app (used in emails and CORS) |
| `REFRESH_COOKIE_SECURE` | `true` when served over HTTPS |
| `MAIL_*` | SMTP settings (Mailpit by default) |
| `GOOGLE_OAUTH_ENABLED`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Optional Google sign-in |
| `SWAGGER_ENABLED` | Serve Swagger UI |

## Running the application

### Option A: everything in Docker

See [Quick start](#quick-start-on-windows). Web app on 8081, API and Swagger on 8080, Mailpit on 8025.

### Option B: develop with hot reload

Run only the infrastructure in Docker, and the backend and frontend on your machine.

```powershell
docker compose up -d postgres redis mailpit        # database, cache, local email

cd backend
mvn spring-boot:run                                # API on http://localhost:8080 (reads ../.env)

cd ..\frontend                                     # in a second terminal
npm install
npm run dev                                        # app on http://localhost:5173
```

For this option keep `FRONTEND_URL=http://localhost:5173` and `CORS_ALLOWED_ORIGINS=http://localhost:5173` in `.env`.
Vite forwards `/api`, `/oauth2` and `/login/oauth2` to the API, so the browser sees a single origin.

### Using a locally installed PostgreSQL instead of Docker

Create a database and a user, then set `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` in `.env`
(for example `DB_URL=jdbc:postgresql://localhost:5432/iam`). Flyway creates the tables on first start.
Redis is still required; the Compose file provides it.

### First steps in the app

1. Sign in as the platform administrator, or choose **Create an account** to register a new organization
   (open Mailpit at http://localhost:8025 and follow the verification link).
2. Open **Users**, add a person: they receive an invitation email and choose their own password.
3. Open **Roles** to create a custom role, **Access requests** to try the approval flow, **Audit logs** to see it recorded.
4. Open **Security** to enable two-step verification with an authenticator app.

## Running the tests

```powershell
cd backend
mvn test           # 37 unit tests, no Docker needed
mvn verify         # also runs 77 integration tests against PostgreSQL in Testcontainers; Docker must be running

cd ..\frontend
npm run typecheck
npm test           # 17 tests
npm run build
```

The integration tests explicitly cover the scenarios in the brief: an employee cannot reach admin endpoints; a manager
(and an organization admin) cannot assign `SUPER_ADMIN`; a user cannot read another organization's data; changing an id
in a URL does not expose another user's records; a revoked or replayed refresh token cannot be reused; repeated failed
logins lock the account. Test names are listed against each threat in [docs/SECURITY.md](docs/SECURITY.md).

**Please note:** the backend tests were written but not executed in the build environment. Run them first and
read [docs/VERIFICATION.md](docs/VERIFICATION.md) if anything fails.

## Docker deployment

[docker-compose.yml](docker-compose.yml) defines five services:

| Service | Image | Published on |
|---|---|---|
| `postgres` | `postgres:16-alpine` with `infrastructure/postgres/postgresql.conf` | 127.0.0.1:5432 |
| `redis` | `redis:7-alpine`, password set at start from the environment | 127.0.0.1:6379 |
| `mailpit` | `axllent/mailpit` (catches outgoing email) | 127.0.0.1:8025 (UI), 1025 (SMTP) |
| `backend` | multi-stage build (Maven, then a slim Java 21 JRE, non-root user) | 127.0.0.1:8080 |
| `frontend` | multi-stage build (Node, then nginx) with security headers and reverse proxy | 127.0.0.1:8081 |

Useful commands: `docker compose logs -f backend`, `docker compose ps`, `docker compose down -v`.
Database migrations run automatically when the backend starts (Flyway). SQL copies are in `database/` for review.
For a real deployment read "Before you expose it to the internet" in [docs/SECURITY.md](docs/SECURITY.md).

The GitHub Actions workflow [.github/workflows/ci.yml](.github/workflows/ci.yml) runs backend `mvn verify`,
frontend typecheck, tests and build, and validates and builds the Docker images on every push and pull request.

## Google sign-in

Optional. Without it the rest of the application works.

1. In Google Cloud Console create an OAuth client of type "Web application".
2. Add the authorized redirect URI `<public address of the web app>/login/oauth2/code/google`
   (for example `http://localhost:5173/login/oauth2/code/google` for development, or `http://localhost:8081/...` for Docker).
3. Set `GOOGLE_OAUTH_ENABLED=true`, `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in `.env` and restart the backend.

Google sign-in works for people who already have an account (matched by the verified Google email).
It never creates accounts, because a new account needs an organization.

## Screenshots

These were captured from the production build of the frontend running against a **stub API with sample data**
(the backend could not be started in the build environment), so names and numbers are illustrative.
Retake them after running the full stack with your own data.

| | |
|---|---|
| ![Sign in](docs/screenshots/01-login.png) | ![Dashboard](docs/screenshots/02-dashboard.png) |
| ![Users](docs/screenshots/03-users.png) | ![User detail](docs/screenshots/04-user-detail.png) |
| ![Permission matrix](docs/screenshots/05-permissions.png) | ![Role editor](docs/screenshots/06-role-editor.png) |
| ![Access request](docs/screenshots/07-access-request.png) | ![Access requests](docs/screenshots/08-access-requests.png) |
| ![Audit logs](docs/screenshots/09-audit-logs.png) | ![Security and MFA](docs/screenshots/10-security-mfa.png) |

Mobile: ![Mobile dashboard](docs/screenshots/11-mobile-dashboard.png)

## Project layout

```
enterprise-iam-system/
  backend/            Spring Boot application, Flyway migrations, unit and integration tests, Dockerfile
  frontend/           React + TypeScript app, tests, nginx config, Dockerfile
  infrastructure/     PostgreSQL and Redis configuration, env generator scripts
  database/           Copies of the SQL migrations for review
  docs/               Architecture, security, API reference, ERD, verification report, screenshots
  .github/            CI workflow and Dependabot
  docker-compose.yml  The whole stack
  .env.example        Every setting, with placeholders
  LICENSE             MIT
```

## Future improvements

* Run the full test suite in CI on every pull request and add coverage reporting.
* Recovery codes for MFA, WebAuthn and passkeys.
* Email change flow with verification, and a self-service data export.
* Asymmetric JWT signing with key rotation and a JWKS endpoint.
* SAML and generic OIDC providers, SCIM provisioning.
* Automatic enforcement of approved access requests (grant and expire access) instead of recording the decision.
* Audit log export and retention policies, plus alerting on events such as repeated lockouts.
* Per-tenant rate limits and a CAPTCHA on public endpoints; breached password checking.
* Caching of permission lookups, and Kubernetes manifests with health probes and secrets management.
* End-to-end browser tests (Playwright) against the real stack.

## License

MIT, see [LICENSE](LICENSE).
