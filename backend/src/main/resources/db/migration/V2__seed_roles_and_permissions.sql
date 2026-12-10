

insert into permissions (id, code, description, category) values
    (gen_random_uuid(), 'USER_CREATE', 'Create users in the organization', 'Users'),
    (gen_random_uuid(), 'USER_READ', 'View users and their details', 'Users'),
    (gen_random_uuid(), 'USER_UPDATE', 'Edit users, activate or deactivate them, reset MFA', 'Users'),
    (gen_random_uuid(), 'USER_DELETE', 'Delete users', 'Users'),
    (gen_random_uuid(), 'USER_LOCK', 'Lock and unlock user accounts', 'Users'),
    (gen_random_uuid(), 'ROLE_READ', 'View roles', 'Roles'),
    (gen_random_uuid(), 'ROLE_ASSIGN', 'Assign roles to users', 'Roles'),
    (gen_random_uuid(), 'ROLE_MANAGE', 'Create, edit and delete custom roles', 'Roles'),
    (gen_random_uuid(), 'PERMISSION_READ', 'View the permission catalog', 'Roles'),
    (gen_random_uuid(), 'ORGANIZATION_READ', 'View organization details and members', 'Organizations'),
    (gen_random_uuid(), 'ORGANIZATION_MANAGE', 'Change organization settings', 'Organizations'),
    (gen_random_uuid(), 'ORGANIZATION_CREATE', 'Create and suspend organizations', 'Organizations'),
    (gen_random_uuid(), 'AUDIT_READ', 'View audit logs and user activity', 'Security'),
    (gen_random_uuid(), 'DASHBOARD_READ', 'View the analytics dashboard', 'Security'),
    (gen_random_uuid(), 'ACCESS_REQUEST_CREATE', 'Submit access requests', 'Access requests'),
    (gen_random_uuid(), 'ACCESS_REQUEST_READ', 'View all access requests in the organization', 'Access requests'),
    (gen_random_uuid(), 'ACCESS_REQUEST_APPROVE', 'Approve or reject access requests', 'Access requests');

insert into roles (id, organization_id, name, description, rank_level, system_role) values
    (gen_random_uuid(), null, 'SUPER_ADMIN', 'Platform operator with access to every organization', 100, true),
    (gen_random_uuid(), null, 'ADMIN', 'Organization administrator', 80, true),
    (gen_random_uuid(), null, 'HR_MANAGER', 'Manages employees and their roles', 60, true),
    (gen_random_uuid(), null, 'MANAGER', 'Reviews access requests for the organization', 40, true),
    (gen_random_uuid(), null, 'EMPLOYEE', 'Standard employee', 10, true);

insert into role_permissions (role_id, permission_id)
select r.id, p.id from roles r cross join permissions p
where r.organization_id is null and r.name = 'SUPER_ADMIN';

insert into role_permissions (role_id, permission_id)
select r.id, p.id from roles r cross join permissions p
where r.organization_id is null and r.name = 'ADMIN' and p.code <> 'ORGANIZATION_CREATE';

insert into role_permissions (role_id, permission_id)
select r.id, p.id from roles r cross join permissions p
where r.organization_id is null and r.name = 'HR_MANAGER'
  and p.code in ('USER_CREATE', 'USER_READ', 'USER_UPDATE', 'USER_LOCK', 'ROLE_READ', 'ROLE_ASSIGN',
                 'PERMISSION_READ', 'ORGANIZATION_READ', 'DASHBOARD_READ',
                 'ACCESS_REQUEST_CREATE', 'ACCESS_REQUEST_READ', 'ACCESS_REQUEST_APPROVE');

insert into role_permissions (role_id, permission_id)
select r.id, p.id from roles r cross join permissions p
where r.organization_id is null and r.name = 'MANAGER'
  and p.code in ('USER_READ', 'ROLE_READ', 'ORGANIZATION_READ', 'DASHBOARD_READ',
                 'ACCESS_REQUEST_CREATE', 'ACCESS_REQUEST_READ', 'ACCESS_REQUEST_APPROVE');

insert into role_permissions (role_id, permission_id)
select r.id, p.id from roles r cross join permissions p
where r.organization_id is null and r.name = 'EMPLOYEE'
  and p.code in ('ACCESS_REQUEST_CREATE');
