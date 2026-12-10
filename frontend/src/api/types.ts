export type UserStatus = 'PENDING_VERIFICATION' | 'ACTIVE' | 'DEACTIVATED' | 'DELETED';
export type OrganizationStatus = 'ACTIVE' | 'SUSPENDED';
export type MemberType = 'OWNER' | 'ADMIN' | 'MEMBER';
export type AccessLevel = 'READ' | 'WRITE' | 'MANAGE';
export type AccessRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
export type AccessRequestEventType = 'CREATED' | 'COMMENT' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
export type AuditOutcome = 'SUCCESS' | 'FAILURE';

export const AUDIT_ACTIONS = [
  'REGISTER', 'EMAIL_VERIFIED', 'LOGIN_SUCCESS', 'LOGIN_FAILURE', 'OAUTH_LOGIN_SUCCESS', 'OAUTH_LOGIN_FAILURE',
  'LOGOUT', 'LOGOUT_ALL', 'SESSION_REVOKED', 'REFRESH_TOKEN_REUSE_DETECTED', 'PASSWORD_CHANGED',
  'PASSWORD_RESET_REQUESTED', 'PASSWORD_RESET_COMPLETED', 'MFA_ENABLED', 'MFA_DISABLED', 'MFA_RESET', 'MFA_FAILURE',
  'ACCOUNT_LOCKED', 'ACCOUNT_UNLOCKED', 'ACCOUNT_DEACTIVATED', 'ACCOUNT_ACTIVATED', 'USER_CREATED', 'USER_UPDATED',
  'USER_DELETED', 'ROLE_ASSIGNED', 'ROLE_CREATED', 'ROLE_UPDATED', 'ROLE_DELETED', 'PERMISSION_CHANGED',
  'PRIVILEGE_ESCALATION_BLOCKED', 'ACCESS_DENIED', 'ORGANIZATION_CREATED', 'ORGANIZATION_UPDATED',
  'ORGANIZATION_SUSPENDED', 'ORGANIZATION_ACTIVATED', 'ACCESS_REQUEST_CREATED', 'ACCESS_REQUEST_APPROVED',
  'ACCESS_REQUEST_REJECTED', 'ACCESS_REQUEST_CANCELLED', 'ACCESS_REQUEST_COMMENTED',
] as const;
export type AuditAction = (typeof AUDIT_ACTIONS)[number];

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface RoleSummary {
  id: string;
  name: string;
  rank: number;
}

export interface UserDto {
  id: string;
  organizationId: string;
  organizationName: string;
  email: string;
  firstName: string;
  lastName: string;
  fullName: string;
  status: UserStatus;
  emailVerified: boolean;
  locked: boolean;
  lockedUntil?: string;
  department?: string;
  jobTitle?: string;
  roles: RoleSummary[];
  mfaEnabled?: boolean;
  lastLoginAt?: string;
  createdAt: string;
}

export interface OrganizationDto {
  id: string;
  name: string;
  slug: string;
  status: OrganizationStatus;
  platform: boolean;
  mfaRequired: boolean;
  allowedEmailDomain?: string;
  memberCount?: number;
  createdAt: string;
}

export interface MeResponse {
  user: UserDto;
  permissions: string[];
  mfaSetupRequired: boolean;
  organization: OrganizationDto;
}

export interface LoginResponse {
  mfaRequired?: boolean;
  mfaToken?: string;
  accessToken?: string;
  tokenType?: string;
  expiresIn?: number;
  mfaSetupRequired?: boolean;
}

export interface SessionDto {
  id: string;
  createdAt: string;
  expiresAt: string;
  ipAddress?: string;
  userAgent?: string;
  current: boolean;
}

export interface RoleDto {
  id: string;
  organizationId?: string;
  name: string;
  description?: string;
  rank: number;
  system: boolean;
  permissions: string[];
  assignable: boolean;
}

export interface PermissionDto {
  code: string;
  description: string;
  category: string;
}

export interface MemberDto {
  userId: string;
  email: string;
  fullName: string;
  memberType: MemberType;
  status: UserStatus;
  joinedAt: string;
}

export interface UserSummary {
  id: string;
  name: string;
  email: string;
}

export interface AccessEventDto {
  id: string;
  type: AccessRequestEventType;
  author: UserSummary;
  body?: string;
  createdAt: string;
}

export interface AccessRequestDto {
  id: string;
  organizationId: string;
  requester: UserSummary;
  reviewer?: UserSummary;
  resourceName: string;
  accessLevel: AccessLevel;
  justification: string;
  status: AccessRequestStatus;
  decisionComment?: string;
  reviewedAt?: string;
  createdAt: string;
  history?: AccessEventDto[];
}

export interface AuditLogDto {
  id: string;
  organizationId?: string;
  actorUserId?: string;
  actorEmail?: string;
  action: AuditAction;
  outcome: AuditOutcome;
  entityType?: string;
  entityId?: string;
  ipAddress?: string;
  metadata: Record<string, unknown>;
  createdAt: string;
}

export interface DashboardResponse {
  scope: 'PLATFORM' | 'ORGANIZATION';
  totalUsers: number;
  activeUsers: number;
  lockedAccounts: number;
  totalOrganizations: number;
  pendingAccessRequests: number;
  loginActivity: { date: string; successful: number; failed: number }[];
  recentSecurityEvents: AuditLogDto[];
  canViewSecurityEvents: boolean;
}

export interface MfaSetupResponse {
  secret: string;
  otpauthUri: string;
}
