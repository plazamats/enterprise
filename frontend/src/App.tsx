import { Navigate, Route, Routes } from 'react-router-dom';
import { RequireAuth } from './auth/RequireAuth';
import { Layout } from './components/Layout';
import { P } from './lib/permissions';
import { AccessRequestsPage } from './pages/AccessRequestsPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { DashboardPage } from './pages/DashboardPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';
import { LoginPage } from './pages/LoginPage';
import { MfaVerificationPage } from './pages/MfaVerificationPage';
import { OAuthCallbackPage } from './pages/OAuthCallbackPage';
import { OrganizationsPage } from './pages/OrganizationsPage';
import { PermissionsPage } from './pages/PermissionsPage';
import { ProfilePage } from './pages/ProfilePage';
import { RegisterPage } from './pages/RegisterPage';
import { ResetPasswordPage } from './pages/ResetPasswordPage';
import { RolesPage } from './pages/RolesPage';
import { SecurityPage } from './pages/SecurityPage';
import { UsersPage } from './pages/UsersPage';
import { VerifyEmailPage } from './pages/VerifyEmailPage';

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/login/mfa" element={<MfaVerificationPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/oauth2/callback" element={<OAuthCallbackPage />} />

      <Route element={<RequireAuth />}>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
          <Route path="access-requests" element={<AccessRequestsPage />} />
          <Route path="profile" element={<ProfilePage />} />
          <Route path="security" element={<SecurityPage />} />
          <Route element={<RequireAuth permission={P.USER_READ} />}>
            <Route path="users" element={<UsersPage />} />
          </Route>
          <Route element={<RequireAuth permission={P.ROLE_READ} />}>
            <Route path="roles" element={<RolesPage />} />
          </Route>
          <Route element={<RequireAuth permission={P.PERMISSION_READ} />}>
            <Route path="permissions" element={<PermissionsPage />} />
          </Route>
          <Route element={<RequireAuth permission={P.ORGANIZATION_READ} />}>
            <Route path="organizations" element={<OrganizationsPage />} />
          </Route>
          <Route element={<RequireAuth permission={P.AUDIT_READ} />}>
            <Route path="audit-logs" element={<AuditLogsPage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
