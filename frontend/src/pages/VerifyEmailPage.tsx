import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { AuthShell } from '../components/AuthShell';
import { Button, InlineAlert, Spinner } from '../components/ui';
import { errorMessage } from '../hooks';

export function VerifyEmailPage() {
  const [params] = useSearchParams();
  const token = params.get('token');
  const [state, setState] = useState<'working' | 'ok' | 'failed'>(token ? 'working' : 'failed');
  const [message, setMessage] = useState(token ? '' : 'This link is missing its token.');
  const started = useRef(false);

  useEffect(() => {
    if (!token || started.current) {
      return;
    }
    started.current = true;
    authApi.verifyEmail(token)
      .then(() => setState('ok'))
      .catch((failure: unknown) => {
        setMessage(errorMessage(failure));
        setState('failed');
      });
  }, [token]);

  return (
    <AuthShell title="Email verification">
      {state === 'working' && <Spinner label="Verifying your email" />}
      {state === 'ok' && (
        <>
          <InlineAlert tone="ok">Your email address is verified.</InlineAlert>
          <Link to="/login" className="mt-6 block"><Button variant="primary" className="w-full">Continue to sign in</Button></Link>
        </>
      )}
      {state === 'failed' && (
        <>
          <InlineAlert>{message}</InlineAlert>
          <p className="mt-4 text-sm text-fg-muted">Sign in and choose Resend verification email to get a fresh link.</p>
          <Link to="/login" className="mt-4 block"><Button className="w-full">Go to sign in</Button></Link>
        </>
      )}
    </AuthShell>
  );
}
