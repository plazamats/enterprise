

create table organizations (
    id                   uuid primary key,
    name                 varchar(150) not null,
    slug                 varchar(100) not null,
    status               varchar(20)  not null default 'ACTIVE',
    platform             boolean      not null default false,
    mfa_required         boolean      not null default false,
    allowed_email_domain varchar(255),
    created_at           timestamptz  not null default now(),
    updated_at           timestamptz  not null default now(),
    version              bigint       not null default 0,
    constraint uq_organizations_slug unique (slug),
    constraint ck_organizations_status check (status in ('ACTIVE', 'SUSPENDED'))
);
create unique index uq_organizations_single_platform on organizations (platform) where platform;

create table users (
    id                    uuid primary key,
    organization_id       uuid         not null references organizations (id),
    email                 varchar(254) not null,
    password_hash         varchar(100),
    first_name            varchar(80)  not null,
    last_name             varchar(80)  not null,
    department            varchar(100),
    job_title             varchar(100),
    status                varchar(30)  not null,
    email_verified        boolean      not null default false,
    failed_login_attempts integer      not null default 0,
    locked_until          timestamptz,
    admin_locked          boolean      not null default false,
    google_subject        varchar(100),
    last_login_at         timestamptz,
    password_changed_at   timestamptz,
    created_by            uuid,
    created_at            timestamptz  not null default now(),
    updated_at            timestamptz  not null default now(),
    version               bigint       not null default 0,
    constraint uq_users_id_org unique (id, organization_id),
    constraint uq_users_google_subject unique (google_subject),
    constraint ck_users_status check (status in ('PENDING_VERIFICATION', 'ACTIVE', 'DEACTIVATED', 'DELETED'))
);
create unique index uq_users_email_lower on users (lower(email));
create index idx_users_org on users (organization_id);
create index idx_users_org_status on users (organization_id, status);



create table organization_members (
    id              uuid primary key,
    organization_id uuid        not null references organizations (id),
    user_id         uuid        not null,
    member_type     varchar(20) not null,
    joined_at       timestamptz not null default now(),
    constraint uq_org_members_user unique (user_id),
    constraint ck_org_members_type check (member_type in ('OWNER', 'ADMIN', 'MEMBER')),
    constraint fk_org_members_user_org foreign key (user_id, organization_id)
        references users (id, organization_id) on delete cascade
);
create index idx_org_members_org on organization_members (organization_id);

create table roles (
    id              uuid primary key,
    organization_id uuid references organizations (id),
    name            varchar(50)  not null,
    description     varchar(255),
    rank_level      integer      not null,
    system_role     boolean      not null default false,
    created_at      timestamptz  not null default now(),
    updated_at      timestamptz  not null default now(),
    version         bigint       not null default 0,
    constraint ck_roles_rank check (rank_level between 1 and 100),
    constraint ck_roles_name check (name ~ '^[A-Z][A-Z0-9_]{2,49}$')
);
create unique index uq_roles_global_name on roles (name) where organization_id is null;
create unique index uq_roles_org_name on roles (organization_id, name) where organization_id is not null;

create table permissions (
    id          uuid primary key,
    code        varchar(60)  not null,
    description varchar(255) not null,
    category    varchar(40)  not null,
    created_at  timestamptz  not null default now(),
    constraint uq_permissions_code unique (code)
);

create table role_permissions (
    role_id       uuid not null references roles (id) on delete cascade,
    permission_id uuid not null references permissions (id) on delete cascade,
    primary key (role_id, permission_id)
);
create index idx_role_permissions_permission on role_permissions (permission_id);

create table user_roles (
    user_id     uuid        not null references users (id) on delete cascade,
    role_id     uuid        not null references roles (id),
    assigned_at timestamptz not null default now(),
    primary key (user_id, role_id)
);
create index idx_user_roles_role on user_roles (role_id);

create table access_requests (
    id               uuid primary key,
    organization_id  uuid         not null references organizations (id),
    requester_id     uuid         not null references users (id),
    reviewer_id      uuid references users (id),
    resource_name    varchar(150) not null,
    access_level     varchar(20)  not null,
    justification    text         not null,
    status           varchar(20)  not null default 'PENDING',
    decision_comment text,
    reviewed_at      timestamptz,
    created_at       timestamptz  not null default now(),
    updated_at       timestamptz  not null default now(),
    version          bigint       not null default 0,
    constraint ck_access_requests_status check (status in ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    constraint ck_access_requests_level check (access_level in ('READ', 'WRITE', 'MANAGE'))
);
create index idx_access_requests_org_status on access_requests (organization_id, status, created_at desc);
create index idx_access_requests_requester on access_requests (requester_id, created_at desc);

create table access_request_events (
    id                uuid primary key,
    access_request_id uuid        not null references access_requests (id) on delete cascade,
    author_id         uuid        not null references users (id),
    event_type        varchar(20) not null,
    body              text,
    created_at        timestamptz not null default now(),
    constraint ck_access_request_events_type check (event_type in ('CREATED', 'COMMENT', 'APPROVED', 'REJECTED', 'CANCELLED'))
);
create index idx_access_request_events_request on access_request_events (access_request_id, created_at);

create table refresh_tokens (
    id             uuid primary key,
    user_id        uuid        not null references users (id) on delete cascade,
    family_id      uuid        not null,
    token_hash     varchar(64) not null,
    issued_at      timestamptz not null default now(),
    expires_at     timestamptz not null,
    revoked_at     timestamptz,
    revoked_reason varchar(40),
    replaced_by    uuid,
    ip_address     varchar(64),
    user_agent     varchar(255),
    constraint uq_refresh_tokens_hash unique (token_hash)
);
create index idx_refresh_tokens_user on refresh_tokens (user_id);
create index idx_refresh_tokens_family on refresh_tokens (family_id);
create index idx_refresh_tokens_expiry on refresh_tokens (expires_at);


create table audit_logs (
    id              uuid primary key,
    organization_id uuid,
    actor_user_id   uuid,
    action          varchar(60) not null,
    outcome         varchar(10) not null,
    entity_type     varchar(40),
    entity_id       varchar(64),
    ip_address      varchar(64),
    user_agent      varchar(255),
    metadata        jsonb       not null default '{}'::jsonb,
    created_at      timestamptz not null default now(),
    constraint ck_audit_logs_outcome check (outcome in ('SUCCESS', 'FAILURE'))
);
create index idx_audit_logs_org_time on audit_logs (organization_id, created_at desc);
create index idx_audit_logs_actor on audit_logs (actor_user_id, created_at desc);
create index idx_audit_logs_entity on audit_logs (entity_id);
create index idx_audit_logs_action on audit_logs (action);

create function prevent_audit_log_mutation() returns trigger as $$
begin
    raise exception 'audit_logs is append only';
end;
$$ language plpgsql;

create trigger trg_audit_logs_immutable
    before update or delete on audit_logs
    for each row execute function prevent_audit_log_mutation();

create table mfa_settings (
    id               uuid primary key,
    user_id          uuid        not null references users (id) on delete cascade,
    secret_encrypted text        not null,
    enabled          boolean     not null default false,
    last_used_step   bigint,
    enabled_at       timestamptz,
    created_at       timestamptz not null default now(),
    constraint uq_mfa_settings_user unique (user_id)
);

create table login_attempts (
    id              bigserial primary key,
    email           varchar(254) not null,
    user_id         uuid,
    organization_id uuid,
    ip_address      varchar(64),
    success         boolean      not null,
    failure_reason  varchar(40),
    created_at      timestamptz  not null default now()
);
create index idx_login_attempts_email_time on login_attempts (email, created_at desc);
create index idx_login_attempts_ip_time on login_attempts (ip_address, created_at desc);
create index idx_login_attempts_org_time on login_attempts (organization_id, created_at desc);

create table email_verification_tokens (
    id         uuid primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    created_at timestamptz not null default now(),
    constraint uq_email_verification_hash unique (token_hash)
);
create index idx_email_verification_user on email_verification_tokens (user_id);

create table password_reset_tokens (
    id         uuid primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    created_at timestamptz not null default now(),
    constraint uq_password_reset_hash unique (token_hash)
);
create index idx_password_reset_user on password_reset_tokens (user_id);
