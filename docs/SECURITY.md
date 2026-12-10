# Security

This document lists what the system defends against, where each defence lives, and which automated test exercises it.
It also lists what is **not** covered. The application has **not had an independent security review** and should not be
described as production ready or fully secure until it has.

## Threats and controls

| Threat | Control | Code | Test |
|---|---|---|---|
| Broken access control | Permission on every endpoint (`@PreAuthorize`), rules re-checked in services | `controller/*`, `AccessPolicy` | `RbacIT.anEmployeeCannotReachAnyAdministrativeEndpoint`, `RbacIT.anonymousCallersGetUnauthorizedEverywhere` |
| IDOR (changing an id in the URL) | Records are loaded scoped to organization and owner; foreign ids answer 404 | `UserService.loadVisible`, `AccessRequestService.loadVisible`, `RefreshTokenService.revokeOwnSession` | `AccessRequestIT.changingTheIdInTheUrlDoesNotRevealSomeoneElsesRequest`, `RefreshTokenIT.aSessionIdOfAnotherUserCannotBeRevoked`, `TenantIsolationIT.foreignUsersLookExactlyLikeUsersThatDoNotExist` |
| Cross tenant data access | Every query is scoped to the caller's organization; composite FK on memberships | `AccessPolicy.requireTenantAccess`, repositories | `TenantIsolationIT` (9 tests) |
| Privilege escalation | Rank rule, subset of permissions rule, no self service, SUPER_ADMIN guard | `AccessPolicy`, `RoleService`, `UserService` | `RbacIT` (manager and admin cannot assign SUPER_ADMIN, HR cannot promote to ADMIN, no self role change, custom role limits), `AccessPolicyTest` |
| Brute force | Per account lockout after 5 failures (15 minutes), per address and per email rate limits, bcrypt cost 12 | `AuthService`, `RateLimitFilter`, `RateLimiter` | `AuthenticationIT.repeatedFailedLoginsLockTheAccountEvenForTheCorrectPassword`, `RateLimitIpIT`, `RateLimitEmailIT`, `MfaIT.guessingCodesLocksTheAccount` |
| JWT misuse | Pinned algorithm, issuer check, expiry, purpose claim, `alg=none` rejected, key strength check at startup | `JwtService` | `JwtServiceTest` (8 tests), `AuthenticationIT.missingMalformedAndTamperedBearerTokensAreRejected`, `MfaIT.anMfaChallengeTokenIsNotAnAccessToken` |
| Stale authority after a change | Principal reloaded from the database each request | `PrincipalLoader`, `JwtAuthenticationFilter` | `AuthenticationIT.accountChangesTakeEffectOnTheNextRequestWithoutWaitingForTokenExpiry`, `RbacIT.customRolesTakeEffectImmediatelyAndAreProtectedWhileInUse` |
| Refresh token replay or theft | Rotation, hashed storage, reuse detection revokes the session family, row lock | `RefreshTokenService` | `RefreshTokenIT.replayingARotatedTokenRevokesTheWholeSession`, `RefreshTokenIT.aRefreshTokenCannotBeReusedAfterLogout` |
| CSRF on cookie endpoints | SameSite=Strict, custom header required, CORS allows only the configured origin | `AuthCookies`, `SecurityConfig` | `RefreshTokenIT.refreshNeedsTheCookieTheHeaderAndAGenuineToken`, `AuthenticationIT.logoutRequiresTheAntiCsrfHeader` |
| XSS stealing tokens | Access token only in memory, refresh token HttpOnly, strict CSP in nginx and API | `client.ts`, `nginx.conf`, `SecurityConfig` | `AuthenticationIT.securityHeadersArePresent`, `RefreshTokenIT.theRefreshCookieIsHttpOnlyAndScopedToTheAuthPath` |
| Mass assignment | Dedicated request records, unknown JSON fields rejected | `dto/*`, `spring.jackson.deserialization.fail-on-unknown-properties` | `UserManagementIT.massAssignmentIsRejected`, `AuthenticationIT.weakPasswordsAndUnexpectedFieldsAreRejected` |
| SQL injection | Spring Data and Criteria queries only, bound parameters, LIKE wildcards escaped, sort fields whitelisted | `repository/*`, `PageRequests` | `UserManagementIT.searchTreatsWildcardsAsPlainTextAndIgnoresUnknownSortFields` |
| Sensitive data exposure | Entities never serialized, password hashes and tokens never returned, secrets stripped from audit metadata, internal errors hidden | `dto/*`, `AuditSanitizer`, `GlobalExceptionHandler` | `AuditLoggingIT.loginsAreRecordedAndNoSecretEverReachesTheLog`, `AuditSanitizerTest` |
| Account enumeration | Same answer for unknown and wrong credentials, same answer for existing and new emails on register, forgot password and resend, dummy hash to equalize timing | `AuthService`, `AccountService` | `AuthenticationIT.wrongPasswordAndUnknownEmailLookTheSame`, `registeringAnExistingEmailCreatesNothingAndRevealsNothing`, `forgotPasswordGivesTheSameAnswerForUnknownAddresses` |
| MFA bypass or replay | TOTP with encrypted secret, one use per time step, failures count toward lockout, org can require MFA and the backend enforces it | `MfaService`, `JwtAuthenticationFilter` | `MfaIT` (7 tests), `TotpTest` |
| Password reset abuse | Single use hashed tokens that expire in 30 minutes, all sessions revoked on use | `AccountService` | `AuthenticationIT.passwordResetEndsEverySessionAndTokensWorkOnce` |
| Account pre-hijacking via Google | Linking to an unverified local account removes its password | `OAuthLoginService.link` | Not covered by an automated test (needs a real OIDC login) |
| Tampering with the audit trail | Database trigger rejects UPDATE and DELETE | `V1__create_schema.sql` | `AuditLoggingIT.auditRowsCannotBeAlteredOrDeletedEvenWithDirectDatabaseAccess` |
| Insecure defaults | No default secrets, placeholders rejected at startup, `.env` ignored by git | `JwtService`, `SecurityConfig`, `.gitignore` | `JwtServiceTest.refusesWeakOrPlaceholderSecrets` |

## Other hardening in place

* Security headers on the API: `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`,
  `Permissions-Policy`, `Content-Security-Policy: default-src 'none'`, HSTS (sent over HTTPS). nginx adds a CSP for the app.
* Password policy: 12 to 72 bytes (BCrypt ignores anything longer), upper, lower, digit, symbol, a small common password list,
  not containing the email name. The same rules run in the browser for feedback, and on the server for enforcement.
* The container runs as a non-root user. PostgreSQL, Redis and the API are published on `127.0.0.1` only.
* Redis requires a password and persists nothing.
* Error responses never contain stack traces or exception messages.
* Dependabot is configured for Maven, npm, Docker and GitHub Actions.

## Known limitations and trade-offs

1. **No independent review or penetration test.** Treat the controls above as a good baseline, not a guarantee.
2. **`423 Locked` reveals that an account exists and was targeted.** Chosen for usability; switch it to the generic 401 in `AuthService` if enumeration matters more to you.
3. **Client address.** Rate limiting uses the TCP peer address. Behind a proxy set `FORWARD_HEADERS_STRATEGY=framework` and make sure the API is reachable only through that proxy, otherwise clients can spoof `X-Forwarded-For`. The Compose file does this and binds the API to localhost.
4. **Redis outage.** The denylist and rate limiter fail closed, so authentication is unavailable while Redis is down.
5. **HS256.** Fine for one service. If other services must verify tokens, move to asymmetric keys.
6. **No MFA recovery codes.** An administrator resets MFA for a user who loses their device.
7. **No email change flow.** Email addresses are changed by recreating the account.
8. **Google sign-in** links only to existing accounts. The OAuth state is stored in a short lived HTTP session while the redirect round trip happens; this path has not been exercised end to end.
9. **Super admins cross tenants by design.** Protect those accounts accordingly: MFA on, few people, monitored audit log.
10. **No CAPTCHA, no breached password lookup, no IP allow lists, no data retention policy for audit logs.**

## Before you expose it to the internet

* Serve everything over HTTPS and set `REFRESH_COOKIE_SECURE=true`.
* Use a real secret manager instead of a `.env` file. Rotate `JWT_SECRET` and `MFA_ENCRYPTION_KEY` deliberately (rotating the MFA key invalidates enrolled authenticators).
* Set `SWAGGER_ENABLED=false`.
* Replace Mailpit with a real SMTP provider (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_STARTTLS=true`, `MAIL_SMTP_AUTH=true`).
* Do not publish PostgreSQL or Redis ports.
* Enforce MFA for administrators (organization setting) and keep the number of super admins small.
* Back up the database, and decide how long audit logs must be kept.
