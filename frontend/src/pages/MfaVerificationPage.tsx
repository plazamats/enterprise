import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { AuthShell } from '../components/AuthShell';
import { Button, Field, InlineAlert, TextInput } from '../components/ui';
import { errorMessage } from '../hooks';

export function MfaVerificationPage() {
  const { pendingMfa, completeMfa, expectMfaFromCookie, status } = useAuth();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const viaOauth = params.get('via') === 'oauth';
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const announced = useRef(false);

  useEffect(() => {
    if (viaOauth && !announced.current) {
      announced.current = true;
      expectMfaFromCookie();
    }
  }, [viaOauth, expectMfaFromCookie]);

  useEffect(() => {
    if (status === 'authenticated') {
      navigate('/', { replace: true });
    }
  }, [status, navigate]);

  if (!pendingMfa && !viaOauth) {
    return <Navigate to="/login" replace />;
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await completeMfa(code);
      navigate('/', { replace: true });
    } catch (failure) {
      setError(errorMessage(failure));
      setCode('');
    } finally {
      setBusy(false);
    }
  };

  return (
    <AuthShell
      title="Two-step verification"
      subtitle="Enter the 6 digit code from your authenticator app."
      footer={<Link to="/login" className="text-iris hover:underline">Back to sign in</Link>}
    >
      <form onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Verification code" htmlFor="code">
          <TextInput id="code" inputMode="numeric" autoComplete="one-time-code" maxLength={6} autoFocus required
            pattern="[0-9]{6}" value={code} className="text-center font-mono text-lg tracking-[0.5em]"
            onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} />
        </Field>
        <Button type="submit" variant="primary" className="w-full" loading={busy} disabled={code.length !== 6}>Verify</Button>
      </form>
    </AuthShell>
  );
}
