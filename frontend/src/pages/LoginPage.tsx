import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { authApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { AuthShell } from '../components/AuthShell';
import { useToast } from '../components/Toast';
import { Button, Field, InlineAlert, TextInput } from '../components/ui';
import { errorMessage, useAsync } from '../hooks';

const OAUTH_ERRORS: Record<string, string> = {
  oauth_no_account: 'No account exists for that Google address. Ask an administrator to invite you first.',
  oauth_account_locked: 'This account is locked. Try again later or contact an administrator.',
  oauth_account_disabled: 'This account is disabled.',
  oauth_email_unverified: 'Google did not confirm this email address.',
  oauth_conflict: 'This account is already linked to a different Google identity.',
  oauth_failed: 'Google sign-in did not complete. Try again.',
};

export function LoginPage() {
  const { login, status } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [params] = useSearchParams();
  const { notify } = useToast();
  const destination = (location.state as { from?: string } | null)?.from ?? '/';
  const providers = useAsync(() => authApi.providers(), []);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [unverified, setUnverified] = useState(false);
  const oauthError = params.get('error');

  useEffect(() => {
    if (status === 'authenticated') {
      navigate(destination, { replace: true });
    }
  }, [status, destination, navigate]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setUnverified(false);
    try {
      const result = await login(email.trim(), password);
      navigate(result === 'mfa' ? '/login/mfa' : destination, { replace: true });
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'EMAIL_NOT_VERIFIED') {
        setUnverified(true);
      }
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    try {
      await authApi.resendVerification(email.trim());
      notify('If the account needs verification, a new email is on its way.', 'info');
    } catch (failure) {
      notify(errorMessage(failure), 'error');
    }
  };

  return (
    <AuthShell
      title="Sign in"
      subtitle="Use your work account to continue."
      footer={<>New organization? <Link to="/register" className="text-iris hover:underline">Create an account</Link></>}
    >
      <form onSubmit={submit} className="space-y-4" noValidate>
        {oauthError && <InlineAlert>{OAUTH_ERRORS[oauthError] ?? 'Sign-in failed. Try again.'}</InlineAlert>}
        {error && (
          <InlineAlert>
            {error}
            {unverified && <button type="button" onClick={resend} className="ml-2 underline">Resend verification email</button>}
          </InlineAlert>
        )}
        <Field label="Email" htmlFor="email">
          <TextInput id="email" type="email" autoComplete="username" required value={email}
            onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Password" htmlFor="password">
          <TextInput id="password" type="password" autoComplete="current-password" required value={password}
            onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <div className="flex justify-end">
          <Link to="/forgot-password" className="text-xs text-iris hover:underline">Forgot password?</Link>
        </div>
        <Button type="submit" variant="primary" className="w-full" loading={busy} disabled={!email || !password}>Sign in</Button>
        {providers.data?.google && (
          <>
            <div className="flex items-center gap-3 text-xs text-fg-faint">
              <span className="h-px flex-1 bg-ink-700" />or<span className="h-px flex-1 bg-ink-700" />
            </div>
            <a href="/oauth2/authorization/google"
              className="flex w-full items-center justify-center gap-2 rounded-field border border-ink-600 bg-ink-800 px-3.5 py-2 text-sm font-medium hover:bg-ink-700">
              Continue with Google
            </a>
          </>
        )}
      </form>
    </AuthShell>
  );
}
