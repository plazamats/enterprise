import { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { Spinner } from '../components/ui';


export function OAuthCallbackPage() {
  const { adoptExistingSession } = useAuth();
  const navigate = useNavigate();
  const started = useRef(false);

  useEffect(() => {
    if (started.current) {
      return;
    }
    started.current = true;
    void adoptExistingSession().then((ok) => navigate(ok ? '/' : '/login?error=oauth_failed', { replace: true }));
  }, [adoptExistingSession, navigate]);

  return <Spinner label="Finishing sign-in" />;
}
