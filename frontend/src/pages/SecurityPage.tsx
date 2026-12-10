import { QRCodeSVG } from 'qrcode.react';
import { ShieldAlert, ShieldCheck } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { authApi, mfaApi } from '../api/endpoints';
import type { MfaSetupResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import { Badge, Button, Card, ConfirmDialog, DataBoundary, EmptyState, Field, InlineAlert, PageHeader, Table, TextInput } from '../components/ui';
import { errorMessage, useAsync } from '../hooks';
import { formatDateTime } from '../lib/format';

function MfaCard() {
  const { me, reloadProfile } = useAuth();
  const { notify } = useToast();
  const status = useAsync(() => mfaApi.status(), []);
  const [setup, setSetup] = useState<MfaSetupResponse | null>(null);
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [disabling, setDisabling] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const enabled = status.data?.enabled ?? false;
  const required = me?.organization.mfaRequired ?? false;

  const run = async (work: () => Promise<unknown>, success: string) => {
    setBusy(true);
    setError(null);
    try {
      await work();
      notify(success);
      setSetup(null);
      setCode('');
      setPassword('');
      setDisabling(false);
      status.reload();
      await reloadProfile();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  const begin = async () => {
    setBusy(true);
    setError(null);
    try {
      setSetup(await mfaApi.setup());
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card title="Two-step verification" description="Require a code from an authenticator app in addition to your password."
      action={<Badge tone={enabled ? 'ok' : 'warn'}>{enabled ? 'On' : 'Off'}</Badge>}>
      <div className="space-y-4">
        {me?.mfaSetupRequired && <InlineAlert tone="warn">Your organization requires two-step verification. Turn it on to keep using the app.</InlineAlert>}
        {error && <InlineAlert>{error}</InlineAlert>}

        {!enabled && !setup && (
          <Button variant="primary" loading={busy} onClick={begin}><ShieldCheck className="h-4 w-4" aria-hidden />Set up an authenticator app</Button>
        )}

        {!enabled && setup && (
          <form className="space-y-4" onSubmit={(e: FormEvent) => { e.preventDefault(); void run(() => mfaApi.enable(code), 'Two-step verification is on'); }}>
            <ol className="list-decimal space-y-1 pl-5 text-sm text-fg-muted">
              <li>Scan the code with an app such as Google Authenticator, 1Password or Authy.</li>
              <li>Enter the 6 digit code it shows to confirm.</li>
            </ol>
            <div className="flex flex-wrap items-center gap-5">
              <div className="rounded-card bg-white p-3"><QRCodeSVG value={setup.otpauthUri} size={152} title="Authenticator setup code" /></div>
              <div className="min-w-0 text-xs text-fg-muted">
                <p>Cannot scan? Enter this key manually:</p>
                <p className="mt-1 break-all font-mono text-sm text-fg">{setup.secret}</p>
              </div>
            </div>
            <Field label="Verification code" htmlFor="mfa-code">
              <TextInput id="mfa-code" inputMode="numeric" maxLength={6} autoComplete="one-time-code" required value={code}
                className="w-40 text-center font-mono tracking-[0.4em]" onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} />
            </Field>
            <div className="flex gap-2">
              <Button type="submit" variant="primary" loading={busy} disabled={code.length !== 6}>Turn on</Button>
              <Button onClick={() => setSetup(null)}>Cancel</Button>
            </div>
          </form>
        )}

        {enabled && !disabling && (
          required
            ? <p className="text-sm text-fg-muted">Your organization requires this, so it cannot be turned off.</p>
            : <Button variant="danger" onClick={() => setDisabling(true)}><ShieldAlert className="h-4 w-4" aria-hidden />Turn off</Button>
        )}
        {enabled && disabling && (
          <form className="space-y-4" onSubmit={(e: FormEvent) => { e.preventDefault(); void run(() => mfaApi.disable(password, code), 'Two-step verification is off'); }}>
            <Field label="Password" htmlFor="mfa-pw"><TextInput id="mfa-pw" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} /></Field>
            <Field label="Current code" htmlFor="mfa-off-code">
              <TextInput id="mfa-off-code" inputMode="numeric" maxLength={6} required value={code} className="w-40 text-center font-mono tracking-[0.4em]"
                onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} />
            </Field>
            <div className="flex gap-2">
              <Button type="submit" variant="danger" loading={busy} disabled={!password || code.length !== 6}>Turn off</Button>
              <Button onClick={() => { setDisabling(false); setError(null); }}>Cancel</Button>
            </div>
          </form>
        )}
      </div>
    </Card>
  );
}

function SessionsCard() {
  const { notify } = useToast();
  const { logout } = useAuth();
  const sessions = useAsync(() => authApi.sessions(), []);
  const [confirmAll, setConfirmAll] = useState(false);

  const revoke = async (id: string) => {
    try {
      await authApi.revokeSession(id);
      notify('Session ended');
      sessions.reload();
    } catch (failure) {
      notify(errorMessage(failure), 'error');
    }
  };

  return (
    <Card title="Active sessions" description="Devices currently signed in to your account." padded={false}
      action={<Button size="sm" variant="danger" onClick={() => setConfirmAll(true)}>Sign out everywhere</Button>}>
      <DataBoundary loading={sessions.loading} error={sessions.error} data={sessions.data} onRetry={sessions.reload}
        isEmpty={(list) => list.length === 0} empty={<EmptyState title="No active sessions" />}>
        {(list) => (
          <Table>
            <thead className="border-b border-ink-700"><tr><th className="th">Device</th><th className="th">Address</th><th className="th">Started</th><th className="th"><span className="sr-only">Actions</span></th></tr></thead>
            <tbody className="divide-y divide-ink-700">
              {list.map((session) => (
                <tr key={session.id}>
                  <td className="td"><p className="max-w-[260px] truncate">{session.userAgent ?? 'Unknown device'}</p>{session.current && <Badge tone="iris">This device</Badge>}</td>
                  <td className="td font-mono text-xs text-fg-muted">{session.ipAddress ?? ''}</td>
                  <td className="td text-fg-muted">{formatDateTime(session.createdAt)}</td>
                  <td className="td text-right">{!session.current && <Button size="sm" variant="ghost" onClick={() => revoke(session.id)}>End session</Button>}</td>
                </tr>
              ))}
            </tbody>
          </Table>
        )}
      </DataBoundary>
      <ConfirmDialog open={confirmAll} danger title="Sign out everywhere?" confirmLabel="Sign out everywhere"
        message="Every session, including this one, is ended and you will have to sign in again."
        onClose={() => setConfirmAll(false)}
        onConfirm={async () => {
          await authApi.logoutAll();
          await logout().catch(() => undefined);
        }} />
    </Card>
  );
}

export function SecurityPage() {
  return (
    <>
      <PageHeader title="Security" description="Protect your account with a second step and review where you are signed in." />
      <div className="space-y-6">
        <MfaCard />
        <SessionsCard />
      </div>
    </>
  );
}
