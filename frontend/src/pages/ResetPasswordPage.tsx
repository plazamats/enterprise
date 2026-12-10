import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { AuthShell } from '../components/AuthShell';
import { PasswordChecklist } from '../components/PasswordChecklist';
import { Button, Field, InlineAlert, TextInput } from '../components/ui';
import { errorMessage } from '../hooks';
import { isPasswordAcceptable } from '../lib/format';


export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await authApi.resetPassword(token, password);
      setDone(true);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  if (!token) {
    return (
      <AuthShell title="Link not valid" footer={<Link to="/forgot-password" className="text-iris hover:underline">Request a new link</Link>}>
        <InlineAlert>This link is missing its token. Open the link from your email again.</InlineAlert>
      </AuthShell>
    );
  }
  if (done) {
    return (
      <AuthShell title="Password saved">
        <InlineAlert tone="ok">Your password was updated and other sessions were signed out.</InlineAlert>
        <Link to="/login" className="mt-6 block"><Button variant="primary" className="w-full">Continue to sign in</Button></Link>
      </AuthShell>
    );
  }
  return (
    <AuthShell title="Choose a password" subtitle="Pick something you do not use anywhere else.">
      <form onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="New password" htmlFor="password">
          <TextInput id="password" type="password" required autoComplete="new-password" value={password}
            onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <PasswordChecklist password={password} />
        <Field label="Confirm password" htmlFor="confirm" error={confirm && confirm !== password ? 'Passwords do not match' : undefined}>
          <TextInput id="confirm" type="password" required autoComplete="new-password" value={confirm}
            onChange={(e) => setConfirm(e.target.value)} />
        </Field>
        <Button type="submit" variant="primary" className="w-full" loading={busy}
          disabled={!isPasswordAcceptable(password) || password !== confirm}>Save password</Button>
      </form>
    </AuthShell>
  );
}
