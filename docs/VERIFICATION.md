# Verification status

This file says exactly what was checked while the project was built, how, and what you still need to run yourself.
The build environment had Node.js, a Java 21 JDK and PostgreSQL 16, but **could not reach Maven Central and had no Docker**.
That decides what could and could not be proven.

## Checked by actually running it

| Area | What was run | Result |
|---|---|---|
| Frontend types | `tsc` with `strict`, `noUnusedLocals`, `noUnusedParameters` | Clean |
| Frontend tests | `vitest run`: API client (token attach, 401 then shared refresh then retry, error mapping), route guard, formatting and password rules | 17 of 17 passed |
| Frontend build | `npm run build` (Vite production build) | Succeeded |
| Frontend rendering | Built app served to headless Chromium against a throw-away stub API: login, register, dashboard, users (list and detail), roles editor, permissions matrix, access requests, audit logs, security and MFA setup, plus a phone sized viewport | Every page rendered, no JavaScript errors. The screenshots in `docs/screenshots` come from this run, so the names and numbers in them are sample data |
| Database migrations | Both Flyway SQL files executed on PostgreSQL 16 | 15 tables, 17 permissions, 5 roles with the intended permission counts |
| Database rules | Inserted rows to provoke each constraint | Cross-organization membership rejected by the composite foreign key, duplicate email differing only in case rejected, `UPDATE` and `DELETE` on `audit_logs` rejected by the trigger, invalid role name rejected |
| Cryptography and password policy | The dependency free classes (`Totp`, `Base32`, `AesGcmCipher`, `TokenHasher`, `PasswordPolicy`) compiled with `javac` and executed | All six RFC 6238 test vectors match, AES-GCM round trip and tamper detection, SHA-256 known answer, policy rules (31 checks passed) |
| Java syntax | `javac` parse of all 113 main and 19 test source files | No syntax errors |
| Java cross references | Full `javac` run with the missing library errors filtered out | No unresolved method on any of the project's own classes. Every remaining error is a missing Spring, Jakarta or JJWT dependency |
| Config files | YAML parsed (`application.yml`, test profile, Compose, CI, Dependabot); shell scripts syntax checked | Valid |
| Secret generator | `generate-env.sh` run, output inspected | Produces a 32 byte MFA key, a 62 character JWT secret, no placeholders left, and refuses to overwrite an existing `.env` |
| ERD | Generated from the migrated database and rendered | `docs/erd.png`, `docs/erd.svg`, `docs/erd.md` |

## Written but NOT executed here

These are the parts you must verify on your machine. Nothing below should be assumed to work until you have seen it pass.

| Area | Why it was not run | How to verify |
|---|---|---|
| Backend compilation | Maven could not download Spring Boot and other dependencies | `cd backend` then `mvn clean verify` |
| 37 unit tests (`*Test`) | Same | `mvn test` (no Docker needed) |
| 77 integration tests (`*IT`) | Same, and they also need Docker for Testcontainers | `mvn verify` with Docker Desktop running |
| Spring startup, Hibernate `validate` against the schema, Flyway on boot, the security filter chain | Same | Start the stack, or run any `*IT` |
| Docker images and `docker compose` | No Docker here | `docker compose config -q`, `docker compose build`, `docker compose up -d` |
| `generate-env.ps1` (PowerShell) | No PowerShell here. The bash version was run and works | Run it once; or use `bash infrastructure/scripts/generate-env.sh` in Git Bash |
| Google sign-in end to end | Needs real Google credentials | Follow "Google sign-in" in the README |
| Sending real email | Needs an SMTP server. Local runs use Mailpit | Check `http://localhost:8025` after registering |
| Frontend against the real backend | Backend could not be started | Run the full stack and click through the flows |
| GitHub Actions workflow | Not pushed to GitHub | Push the repository and watch the `CI` workflow |

## Most likely places for a first-run problem

Because the backend was never compiled against its real dependencies, expect that a first `mvn verify` may report a small
number of errors. The likeliest spots, in order:

1. A compile error from a mistyped import or a Spring API detail in `SecurityConfig` or one of the services.
2. Hibernate `ddl-auto: validate` complaining about a column type difference between an entity and the migration.
3. A test whose assertion is slightly off (for example a status code or a JSON path) rather than a real defect.
4. Docker Desktop not being reachable by Testcontainers (check that Docker is running and, on Windows, that WSL 2 integration is on).

If something fails, copy the first error from the Maven output (not the whole log) and it can be fixed directly.
Expected outcome of a clean run: `Tests run: 37` for `mvn test`, then `Tests run: 77` for the integration phase of `mvn verify`.
