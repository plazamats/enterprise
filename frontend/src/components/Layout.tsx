import {
  Building2, ClipboardCheck, KeyRound, LayoutDashboard, LogOut, Menu, ScrollText, ShieldCheck, ShieldHalf, UserCircle,
  Users,
} from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { P } from '../lib/permissions';
import { Avatar } from './ui';

interface NavItem {
  to: string;
  label: string;
  icon: typeof Users;
  permission?: string;
}

const NAV: { heading: string; items: NavItem[] }[] = [
  {
    heading: 'Overview',
    items: [
      { to: '/', label: 'Dashboard', icon: LayoutDashboard },
      { to: '/access-requests', label: 'Access requests', icon: ClipboardCheck },
    ],
  },
  {
    heading: 'Administration',
    items: [
      { to: '/users', label: 'Users', icon: Users, permission: P.USER_READ },
      { to: '/roles', label: 'Roles', icon: KeyRound, permission: P.ROLE_READ },
      { to: '/permissions', label: 'Permissions', icon: ShieldHalf, permission: P.PERMISSION_READ },
      { to: '/organizations', label: 'Organizations', icon: Building2, permission: P.ORGANIZATION_READ },
      { to: '/audit-logs', label: 'Audit logs', icon: ScrollText, permission: P.AUDIT_READ },
    ],
  },
  {
    heading: 'Account',
    items: [
      { to: '/profile', label: 'Profile', icon: UserCircle },
      { to: '/security', label: 'Security', icon: ShieldCheck },
    ],
  },
];

export function Layout() {
  const { me, can, logout } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);

  const signOut = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[248px_minmax(0,1fr)]">
      <header className="flex items-center justify-between border-b border-ink-700 bg-ink-900 px-4 py-3 lg:hidden">
        <span className="flex items-center gap-2 font-semibold"><ShieldCheck className="h-5 w-5 text-iris" aria-hidden />Enterprise IAM</span>
        <button type="button" aria-label="Open navigation" aria-expanded={open} onClick={() => setOpen((v) => !v)}
          className="rounded p-2 text-fg-muted hover:bg-ink-800"><Menu className="h-5 w-5" /></button>
      </header>

      <aside className={`${open ? 'flex' : 'hidden'} flex-col border-r border-ink-700 bg-ink-900 lg:sticky lg:top-0 lg:flex lg:h-screen`}>
        <div className="hidden items-center gap-2.5 px-5 py-5 text-base font-semibold lg:flex">
          <ShieldCheck className="h-6 w-6 text-iris" aria-hidden />
          Enterprise IAM
        </div>
        <nav aria-label="Main" className="flex-1 space-y-6 overflow-y-auto px-3 py-4 lg:py-2">
          {NAV.map((group) => {
            const items = group.items.filter((item) => !item.permission || can(item.permission));
            if (items.length === 0) {
              return null;
            }
            return (
              <div key={group.heading}>
                <p className="px-2 pb-1.5 text-xs font-medium text-fg-faint">{group.heading}</p>
                <ul className="space-y-0.5">
                  {items.map(({ to, label, icon: Icon }) => (
                    <li key={to}>
                      <NavLink to={to} end={to === '/'} onClick={() => setOpen(false)}
                        className={({ isActive }) => `flex items-center gap-2.5 rounded-field px-2.5 py-2 transition-colors ${
                          isActive ? 'bg-iris-soft text-iris' : 'text-fg-muted hover:bg-ink-800 hover:text-fg'}`}>
                        <Icon className="h-4 w-4" aria-hidden />
                        {label}
                      </NavLink>
                    </li>
                  ))}
                </ul>
              </div>
            );
          })}
        </nav>
        {me && (
          <div className="border-t border-ink-700 p-3">
            <div className="flex items-center gap-3 px-2 py-2">
              <Avatar name={me.user.fullName} />
              <div className="min-w-0">
                <p className="truncate text-sm font-medium">{me.user.fullName}</p>
                <p className="truncate text-xs text-fg-muted">{me.organization.name}</p>
              </div>
            </div>
            <button type="button" onClick={signOut}
              className="mt-1 flex w-full items-center gap-2.5 rounded-field px-2.5 py-2 text-fg-muted hover:bg-ink-800 hover:text-fg">
              <LogOut className="h-4 w-4" aria-hidden />
              Sign out
            </button>
          </div>
        )}
      </aside>

      <main className="min-w-0 px-4 py-6 sm:px-8 sm:py-8">
        <div className="mx-auto max-w-6xl">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
