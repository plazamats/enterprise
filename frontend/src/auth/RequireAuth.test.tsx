import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import type { MeResponse } from '../api/types';
import { AuthContext, type AuthContextValue } from './AuthContext';
import { RequireAuth } from './RequireAuth';

function me(permissions: string[], mfaSetupRequired = false): MeResponse {
  return {
    user: { id: 'u1', organizationId: 'o1', organizationName: 'Acme', email: 'a@b.test', firstName: 'A', lastName: 'B', fullName: 'A B',
      status: 'ACTIVE', emailVerified: true, locked: false, roles: [], createdAt: '2026-01-01T00:00:00Z' },
    permissions,
    mfaSetupRequired,
    organization: { id: 'o1', name: 'Acme', slug: 'acme', status: 'ACTIVE', platform: false, mfaRequired: false, createdAt: '2026-01-01T00:00:00Z' },
  };
}

function context(status: AuthContextValue['status'], profile: MeResponse | null): AuthContextValue {
  const noop = async () => undefined;
  return {
    status, me: profile, pendingMfa: null,
    can: (permission) => profile?.permissions.includes(permission) ?? false,
    isPlatformAdmin: false,
    login: async () => 'authenticated', completeMfa: noop, expectMfaFromCookie: () => undefined,
    adoptExistingSession: async () => true, reloadProfile: noop, logout: noop,
  };
}

function renderAt(path: string, value: AuthContextValue, permission?: string) {
  return render(
    <AuthContext.Provider value={value}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/login" element={<p>login page</p>} />
          <Route path="/security" element={<p>security page</p>} />
          <Route element={<RequireAuth permission={permission} />}>
            <Route path="/users" element={<p>users page</p>} />
            <Route path="/security-guarded" element={<p>guarded</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  );
}

describe('RequireAuth', () => {
  it('sends anonymous visitors to the login page', () => {
    renderAt('/users', context('anonymous', null));
    expect(screen.getByText('login page')).toBeInTheDocument();
  });

  it('shows a progress indicator while the session is being checked', () => {
    renderAt('/users', context('loading', null));
    expect(screen.getByRole('status')).toHaveTextContent('Checking your session');
  });

  it('renders the page when the permission is present', () => {
    renderAt('/users', context('authenticated', me(['USER_READ'])), 'USER_READ');
    expect(screen.getByText('users page')).toBeInTheDocument();
  });

  it('explains when the permission is missing instead of rendering the page', () => {
    renderAt('/users', context('authenticated', me([])), 'USER_READ');
    expect(screen.queryByText('users page')).not.toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('You do not have access');
  });

  it('forces users of organizations that require MFA to the security page', () => {
    renderAt('/users', context('authenticated', me(['USER_READ'], true)), 'USER_READ');
    expect(screen.getByText('security page')).toBeInTheDocument();
  });
});
