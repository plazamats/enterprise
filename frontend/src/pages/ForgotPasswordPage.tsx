import { MailCheck } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { AuthShell } from '../components/AuthShell';
import { Button, Field, InlineAlert, TextInput } from '../components/ui';
import { errorMessage } from '../hooks';

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await authApi.forgotPassword(email.trim());
      setSent(true);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <AuthShell
      title="Reset your password"
      subtitle="We will email you a link that works for 30 minutes."
      footer={<Link to="/login" className="text-iris hover:underline">Back to sign in</Link>}
    >
      {sent ? (
        <div className="flex items-start gap-3 rounded-card border border-ink-700 bg-ink-900 p-4">
          <MailCheck className="mt-0.5 h-5 w-5 shrink-0 text-ok" aria-hidden />
          <p className="text-sm text-fg-muted">If an account exists for that address, a reset link is on its way.</p>
        </div>
      ) : (
        <form onSubmit={submit} className="space-y-4">
          {error && <InlineAlert>{error}</InlineAlert>}
          <Field label="Email" htmlFor="email">
            <TextInput id="email" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
          </Field>
          <Button type="submit" variant="primary" className="w-full" loading={busy} disabled={!email}>Send reset link</Button>
        </form>
      )}
    </AuthShell>
  );
}
