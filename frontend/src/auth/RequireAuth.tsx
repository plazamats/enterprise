import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { Spinner } from '../components/ui';
import { useAuth } from './AuthContext';





export function RequireAuth({ permission }: { permission?: string }) {
  const { status, me, can } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return <Spinner label="Checking your session" />;
  }
  if (status === 'anonymous' || !me) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  if (me.mfaSetupRequired && location.pathname !== '/security') {
    return <Navigate to="/security" replace />;
  }
  if (permission && !can(permission)) {
    return (
      <div role="alert" className="mx-auto max-w-md py-24 text-center">
        <h1 className="text-lg">You do not have access to this page</h1>
        <p className="mt-2 text-sm text-fg-muted">Ask an administrator of your organization if you need it.</p>
      </div>
    );
  }
  return <Outlet />;
}
