# Database design

The schema is created by two Flyway migrations in `backend/src/main/resources/db/migration`
(copies live in `database/`). It has 15 tables and 16 foreign key relationships. The diagram below is generated from
the migrated database, not drawn by hand.

![Entity relationship diagram](erd.png)

Vector version: [erd.svg](erd.svg). Mermaid source (renders on GitHub):

```mermaid
erDiagram
    access_requests ||--o{ access_request_events : "access request events"
    users ||--o{ access_request_events : "access request events"
    organizations ||--o{ access_requests : "access requests"
    users ||--o{ access_requests : "access requests"
    users ||--o{ email_verification_tokens : "email verification tokens"
    users ||--o{ mfa_settings : "mfa settings"
    organizations ||--o{ organization_members : "organization members"
    users ||--o{ organization_members : "organization members"
    users ||--o{ password_reset_tokens : "password reset tokens"
    users ||--o{ refresh_tokens : "refresh tokens"
    permissions ||--o{ role_permissions : "role permissions"
    roles ||--o{ role_permissions : "role permissions"
    organizations ||--o{ roles : "roles"
    roles ||--o{ user_roles : "user roles"
    users ||--o{ user_roles : "user roles"
    organizations ||--o{ users : "users"
    access_request_events {
        uuid id PK
        uuid access_request_id FK
        uuid author_id FK
        varchar event_type
        text body
        timestamptz created_at
    }
    access_requests {
        uuid id PK
        uuid organization_id FK
        uuid requester_id FK
        uuid reviewer_id FK
        varchar resource_name
        varchar access_level
        text justification
        varchar status
        text decision_comment
        timestamptz reviewed_at
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
    audit_logs {
        uuid id PK
        uuid organization_id
        uuid actor_user_id
        varchar action
        varchar outcome
        varchar entity_type
        varchar entity_id
        varchar ip_address
        varchar user_agent
        jsonb metadata
        timestamptz created_at
    }
    email_verification_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz created_at
    }
    login_attempts {
        bigint id PK
        varchar email
        uuid user_id
        uuid organization_id
        varchar ip_address
        bool success
        varchar failure_reason
        timestamptz created_at
    }
    mfa_settings {
        uuid id PK
        uuid user_id FK,UK
        text secret_encrypted
        bool enabled
        bigint last_used_step
        timestamptz enabled_at
        timestamptz created_at
    }
    organization_members {
        uuid id PK
        uuid organization_id FK
        uuid user_id FK,UK
        varchar member_type
        timestamptz joined_at
    }
    organizations {
        uuid id PK
        varchar name
        varchar slug UK
        varchar status
        bool platform
        bool mfa_required
        varchar allowed_email_domain
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
    password_reset_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz created_at
    }
    permissions {
        uuid id PK
        varchar code UK
        varchar description
        varchar category
        timestamptz created_at
    }
    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid family_id
        varchar token_hash UK
        timestamptz issued_at
        timestamptz expires_at
        timestamptz revoked_at
        varchar revoked_reason
        uuid replaced_by
        varchar ip_address
        varchar user_agent
    }
    role_permissions {
        uuid role_id FK,PK
        uuid permission_id FK,PK
    }
    roles {
        uuid id PK
        uuid organization_id FK
        varchar name
        varchar description
        int rank_level
        bool system_role
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
    user_roles {
        uuid user_id FK,PK
        uuid role_id FK,PK
        timestamptz assigned_at
    }
    users {
        uuid id PK,UK
        uuid organization_id FK,UK
        varchar email
        varchar password_hash
        varchar first_name
        varchar last_name
        varchar department
        varchar job_title
        varchar status
        bool email_verified
        int failed_login_attempts
        timestamptz locked_until
        bool admin_locked
        varchar google_subject UK
        timestamptz last_login_at
        timestamptz password_changed_at
        uuid created_by
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
```

## Design notes

| Concern | How the schema handles it |
|---|---|
| Tenant integrity | `users.organization_id` is mandatory. `organization_members` has a composite foreign key `(user_id, organization_id)` to `users (id, organization_id)`, so a membership can never point at a different organization than the user belongs to. |
| Case insensitive email | Unique index on `lower(email)`. |
| One platform organization | Partial unique index on `organizations (platform) where platform`. |
| Role names | Global role names are unique among system roles, custom role names are unique per organization (two partial unique indexes). A check constraint enforces the `UPPER_SNAKE_CASE` format. |
| Role ranking | `roles.rank_level` (1 to 100) drives the "you can only manage lower ranks" rule. |
| Tokens | Refresh, email verification and password reset tokens are stored only as SHA-256 hashes, with expiry and used or revoked markers. Refresh tokens share a `family_id` per session so reuse can revoke the whole session. |
| MFA secrets | `mfa_settings.secret_encrypted` holds AES-256-GCM ciphertext. `last_used_step` blocks code replay. |
| Audit trail | `audit_logs` has no foreign keys, so history survives deletions. A trigger raises an exception on any `UPDATE` or `DELETE`. |
| Performance | Indexes on the access paths the application uses: users by organization and status, audit logs by organization, actor and time, login attempts by email, address and organization, tokens by user, family and expiry. |

Permission catalog and the five system roles are seeded by `V2__seed_roles_and_permissions.sql`.

To refresh the diagram after changing a migration, apply the migrations to a scratch PostgreSQL database and regenerate it from `information_schema`, or edit `erd.mmd` and render it with any Mermaid tool.
