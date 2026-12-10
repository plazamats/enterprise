import { http } from './client';
import type {
  AccessLevel, AccessRequestDto, AccessRequestStatus, AuditAction, AuditLogDto, AuditOutcome,
  DashboardResponse, LoginResponse, MeResponse, MemberDto, MfaSetupResponse, OrganizationDto, PageResponse,
  PermissionDto, RoleDto, SessionDto, UserDto, UserStatus,
} from './types';

const noRefresh = { skipRefresh: true };

export const authApi = {
  providers: () => http.get<{ google: boolean }>('/auth/providers'),
  register: (body: { email: string; password: string; firstName: string; lastName: string; organizationName: string }) =>
    http.post<{ message: string }>('/auth/register', body, noRefresh),
  verifyEmail: (token: string) => http.post<{ message: string }>('/auth/verify-email', { token }, noRefresh),
  resendVerification: (email: string) =>
    http.post<{ message: string }>('/auth/resend-verification', { email }, noRefresh),
  login: (email: string, password: string) =>
    http.post<LoginResponse>('/auth/login', { email, password }, noRefresh),
  loginWithMfa: (code: string, mfaToken?: string) =>
    http.post<LoginResponse>('/auth/login/mfa', { code, mfaToken }, {
      skipRefresh: true,
      headers: { 'X-Requested-With': 'XMLHttpRequest' },
    }),
  logout: () => http.post<void>('/auth/logout', undefined, {
    skipRefresh: true,
    headers: { 'X-Requested-With': 'XMLHttpRequest' },
  }),
  logoutAll: () => http.post<void>('/auth/logout-all'),
  forgotPassword: (email: string) => http.post<{ message: string }>('/auth/forgot-password', { email }, noRefresh),
  resetPassword: (token: string, newPassword: string) =>
    http.post<{ message: string }>('/auth/reset-password', { token, newPassword }, noRefresh),
  changePassword: (currentPassword: string, newPassword: string) =>
    http.post<void>('/auth/change-password', { currentPassword, newPassword }),
  sessions: () => http.get<SessionDto[]>('/auth/sessions'),
  revokeSession: (id: string) => http.delete<void>(`/auth/sessions/${id}`),
};

export const mfaApi = {
  status: () => http.get<{ enabled: boolean }>('/mfa/status'),
  setup: () => http.post<MfaSetupResponse>('/mfa/setup'),
  enable: (code: string) => http.post<void>('/mfa/enable', { code }),
  disable: (password: string, code: string) => http.post<void>('/mfa/disable', { password, code }),
};

export const profileApi = {
  me: () => http.get<MeResponse>('/me'),
  update: (firstName: string, lastName: string) => http.patch<MeResponse>('/me', { firstName, lastName }),
};

export interface UserQuery {
  q?: string;
  status?: UserStatus | '';
  roleId?: string;
  locked?: boolean;
  page?: number;
  size?: number;
  sortBy?: string;
  direction?: 'asc' | 'desc';
}

export const userApi = {
  search: (query: UserQuery) =>
    http.get<PageResponse<UserDto>>('/users', { ...query, locked: query.locked }),
  get: (id: string) => http.get<UserDto>(`/users/${id}`),
  create: (body: { email: string; firstName: string; lastName: string; department?: string; jobTitle?: string; roleIds?: string[] }) =>
    http.post<UserDto>('/users', body),
  update: (id: string, body: { firstName?: string; lastName?: string; department?: string; jobTitle?: string }) =>
    http.patch<UserDto>(`/users/${id}`, body),
  setRoles: (id: string, roleIds: string[]) => http.put<UserDto>(`/users/${id}/roles`, { roleIds }),
  lock: (id: string) => http.post<UserDto>(`/users/${id}/lock`),
  unlock: (id: string) => http.post<UserDto>(`/users/${id}/unlock`),
  deactivate: (id: string) => http.post<UserDto>(`/users/${id}/deactivate`),
  activate: (id: string) => http.post<UserDto>(`/users/${id}/activate`),
  resetMfa: (id: string) => http.post<void>(`/users/${id}/mfa/reset`),
  remove: (id: string) => http.delete<void>(`/users/${id}`),
  activity: (id: string, page = 0) => http.get<PageResponse<AuditLogDto>>(`/users/${id}/activity`, { page, size: 10 }),
};

export const roleApi = {
  list: () => http.get<RoleDto[]>('/roles'),
  permissions: () => http.get<PermissionDto[]>('/permissions'),
  create: (body: { name: string; description?: string; rank: number; permissionCodes: string[] }) =>
    http.post<RoleDto>('/roles', body),
  update: (id: string, body: { description?: string; rank?: number; permissionCodes?: string[] }) =>
    http.put<RoleDto>(`/roles/${id}`, body),
  remove: (id: string) => http.delete<void>(`/roles/${id}`),
};

export const organizationApi = {
  list: (page = 0) => http.get<PageResponse<OrganizationDto>>('/organizations', { page, size: 50 }),
  get: (id: string) => http.get<OrganizationDto>(`/organizations/${id}`),
  create: (body: { name: string; adminEmail: string; adminFirstName: string; adminLastName: string }) =>
    http.post<OrganizationDto>('/organizations', body),
  update: (id: string, body: { name?: string; mfaRequired?: boolean; allowedEmailDomain?: string }) =>
    http.patch<OrganizationDto>(`/organizations/${id}`, body),
  suspend: (id: string) => http.post<OrganizationDto>(`/organizations/${id}/suspend`),
  activate: (id: string) => http.post<OrganizationDto>(`/organizations/${id}/activate`),
  members: (id: string, page = 0) => http.get<PageResponse<MemberDto>>(`/organizations/${id}/members`, { page, size: 10 }),
};

export const accessRequestApi = {
  create: (body: { resourceName: string; accessLevel: AccessLevel; justification: string }) =>
    http.post<AccessRequestDto>('/access-requests', body),
  mine: (status: AccessRequestStatus | '' | undefined, page = 0, size = 10) =>
    http.get<PageResponse<AccessRequestDto>>('/access-requests/mine', { status, page, size }),
  queue: (status: AccessRequestStatus | '' | undefined, q: string | undefined, page = 0) =>
    http.get<PageResponse<AccessRequestDto>>('/access-requests', { status, q, page, size: 10 }),
  get: (id: string) => http.get<AccessRequestDto>(`/access-requests/${id}`),
  approve: (id: string, comment?: string) => http.post<AccessRequestDto>(`/access-requests/${id}/approve`, { comment }),
  reject: (id: string, comment: string) => http.post<AccessRequestDto>(`/access-requests/${id}/reject`, { comment }),
  comment: (id: string, body: string) => http.post<AccessRequestDto>(`/access-requests/${id}/comments`, { body }),
  cancel: (id: string) => http.post<AccessRequestDto>(`/access-requests/${id}/cancel`),
};

export interface AuditQuery {
  action?: AuditAction | '';
  outcome?: AuditOutcome | '';
  from?: string;
  until?: string;
  page?: number;
  size?: number;
}

export const auditApi = {
  search: (query: AuditQuery) => http.get<PageResponse<AuditLogDto>>('/audit-logs', { ...query }),
};

export const dashboardApi = {
  overview: () => http.get<DashboardResponse>('/dashboard'),
};
