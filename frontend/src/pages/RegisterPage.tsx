import { MailCheck } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../api/endpoints';
import { AuthShell } from '../components/AuthShell';
import { PasswordChecklist } from '../components/PasswordChecklist';
import { Button, Field, InlineAlert, TextInput } from '../components/ui';
import { errorMessage } from '../hooks';
import { isPasswordAcceptable } from '../lib/format';

export function RegisterPage() {
  const [form, setForm] = useState({ organizationName: '', firstName: '', lastName: '', email: '', password: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const set = (key: keyof typeof form) => (event: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [key]: event.target.value }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await authApi.register({ ...form, email: form.email.trim() });
      setDone(true);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  if (done) {
    return (
      <AuthShell title="Check your email" footer={<Link to="/login" className="text-iris hover:underline">Back to sign in</Link>}>
        <div className="flex items-start gap-3 rounded-card border border-ink-700 bg-ink-900 p-4">
          <MailCheck className="mt-0.5 h-5 w-5 shrink-0 text-ok" aria-hidden />
          <p className="text-sm text-fg-muted">
            If <span className="text-fg">{form.email}</span> can be used, a verification link is on its way. Follow it to activate
            your organization, then sign in.
          </p>
        </div>
      </AuthShell>
    );
  }

  return (
    <AuthShell
      title="Create your organization"
      subtitle="You become its first administrator."
      footer={<>Already have an account? <Link to="/login" className="text-iris hover:underline">Sign in</Link></>}
    >
      <form onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Organization name" htmlFor="org">
          <TextInput id="org" required minLength={2} maxLength={150} value={form.organizationName} onChange={set('organizationName')} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="First name" htmlFor="first">
            <TextInput id="first" required maxLength={80} autoComplete="given-name" value={form.firstName} onChange={set('firstName')} />
          </Field>
          <Field label="Last name" htmlFor="last">
            <TextInput id="last" required maxLength={80} autoComplete="family-name" value={form.lastName} onChange={set('lastName')} />
          </Field>
        </div>
        <Field label="Work email" htmlFor="email">
          <TextInput id="email" type="email" required autoComplete="email" value={form.email} onChange={set('email')} />
        </Field>
        <Field label="Password" htmlFor="password">
          <TextInput id="password" type="password" required autoComplete="new-password" value={form.password} onChange={set('password')} />
        </Field>
        <PasswordChecklist password={form.password} />
        <Button type="submit" variant="primary" className="w-full" loading={busy}
          disabled={!isPasswordAcceptable(form.password) || !form.email || !form.organizationName || !form.firstName || !form.lastName}>
          Create organization
        </Button>
      </form>
    </AuthShell>
  );
}
