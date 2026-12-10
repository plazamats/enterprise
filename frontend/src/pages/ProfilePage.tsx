import { useEffect, useState, type FormEvent } from 'react';
import { authApi, profileApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { PasswordChecklist } from '../components/PasswordChecklist';
import { useToast } from '../components/Toast';
import { Badge, Button, Card, Field, InlineAlert, PageHeader, TextInput } from '../components/ui';
import { errorMessage } from '../hooks';
import { formatDateTime, humanize, isPasswordAcceptable } from '../lib/format';

function NameCard() {
  const { me, reloadProfile } = useAuth();
  const { notify } = useToast();
  const [firstName, setFirstName] = useState(me?.user.firstName ?? '');
  const [lastName, setLastName] = useState(me?.user.lastName ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    setFirstName(me?.user.firstName ?? '');
    setLastName(me?.user.lastName ?? '');
  }, [me]);

  const save = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await profileApi.update(firstName.trim(), lastName.trim());
      await reloadProfile();
      notify('Profile updated');
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card title="Your details">
      <form onSubmit={save} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <div className="grid grid-cols-2 gap-3">
          <Field label="First name" htmlFor="p-first"><TextInput id="p-first" required maxLength={80} value={firstName} onChange={(e) => setFirstName(e.target.value)} /></Field>
          <Field label="Last name" htmlFor="p-last"><TextInput id="p-last" required maxLength={80} value={lastName} onChange={(e) => setLastName(e.target.value)} /></Field>
        </div>
        <Field label="Email" htmlFor="p-email" hint="Email addresses are changed by an administrator."><TextInput id="p-email" value={me?.user.email ?? ''} disabled readOnly /></Field>
        <Button type="submit" variant="primary" loading={busy}
          disabled={!firstName.trim() || !lastName.trim() || (firstName === me?.user.firstName && lastName === me?.user.lastName)}>Save</Button>
      </form>
    </Card>
  );
}

function PasswordCard() {
  const { notify } = useToast();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await authApi.changePassword(current, next);
      notify('Password changed. Your other sessions were signed out.');
      setCurrent('');
      setNext('');
      setConfirm('');
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card title="Change password" description="Changing it signs you out of every other device.">
      <form onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Current password" htmlFor="pw-current"><TextInput id="pw-current" type="password" autoComplete="current-password" required value={current} onChange={(e) => setCurrent(e.target.value)} /></Field>
        <Field label="New password" htmlFor="pw-new"><TextInput id="pw-new" type="password" autoComplete="new-password" required value={next} onChange={(e) => setNext(e.target.value)} /></Field>
        <PasswordChecklist password={next} />
        <Field label="Confirm new password" htmlFor="pw-confirm" error={confirm && confirm !== next ? 'Passwords do not match' : undefined}>
          <TextInput id="pw-confirm" type="password" autoComplete="new-password" required value={confirm} onChange={(e) => setConfirm(e.target.value)} />
        </Field>
        <Button type="submit" variant="primary" loading={busy} disabled={!current || !isPasswordAcceptable(next) || next !== confirm}>Change password</Button>
      </form>
    </Card>
  );
}

export function ProfilePage() {
  const { me } = useAuth();
  if (!me) {
    return null;
  }
  return (
    <>
      <PageHeader title="Profile" description="Your account in this organization." />
      <div className="grid gap-6 lg:grid-cols-2">
        <div className="space-y-6">
          <NameCard />
          <Card title="Access">
            <dl className="space-y-4 text-sm">
              <div><dt className="text-xs text-fg-muted">Organization</dt><dd>{me.organization.name}</dd></div>
              <div><dt className="text-xs text-fg-muted">Roles</dt>
                <dd className="mt-1 flex flex-wrap gap-1">{me.user.roles.map((role) => <Badge key={role.id} tone="iris">{humanize(role.name)}</Badge>)}</dd></div>
              <div><dt className="text-xs text-fg-muted">Last sign-in</dt><dd>{formatDateTime(me.user.lastLoginAt)}</dd></div>
              <div><dt className="text-xs text-fg-muted">Permissions ({me.permissions.length})</dt>
                <dd className="mt-1 flex flex-wrap gap-1.5">{me.permissions.map((code) => <span key={code} className="rounded bg-ink-800 px-1.5 py-0.5 font-mono text-xs text-fg-muted">{code}</span>)}</dd></div>
            </dl>
          </Card>
        </div>
        <PasswordCard />
      </div>
    </>
  );
}
