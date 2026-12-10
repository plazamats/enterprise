import { Plus, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { userApi, roleApi } from '../api/endpoints';
import type { RoleDto, UserDto, UserStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import {
  Avatar, Badge, Button, Card, Checkbox, ConfirmDialog, DataBoundary, EmptyState, Field, InlineAlert, Modal,
  PageHeader, Pagination, SelectInput, Spinner, Table, TextInput,
} from '../components/ui';
import { errorMessage, useAsync, useDebounced } from '../hooks';
import { formatDateTime, formatRelative, humanize } from '../lib/format';
import { P } from '../lib/permissions';

function StatusBadges({ user }: { user: UserDto }) {
  const tone = user.status === 'ACTIVE' ? 'ok' : user.status === 'PENDING_VERIFICATION' ? 'warn' : 'neutral';
  return (
    <span className="flex flex-wrap gap-1">
      <Badge tone={tone}>{user.status === 'PENDING_VERIFICATION' ? 'Invited' : humanize(user.status)}</Badge>
      {user.locked && <Badge tone="bad">Locked</Badge>}
    </span>
  );
}

function CreateUserModal({ open, roles, onClose, onCreated }: {
  open: boolean; roles: RoleDto[]; onClose: () => void; onCreated: () => void;
}) {
  const { can } = useAuth();
  const { notify } = useToast();
  const empty = { email: '', firstName: '', lastName: '', department: '', jobTitle: '', roleId: '' };
  const [form, setForm] = useState(empty);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const set = (key: keyof typeof empty) => (event: { target: { value: string } }) => setForm((c) => ({ ...c, [key]: event.target.value }));
  const assignable = roles.filter((role) => role.assignable);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await userApi.create({
        email: form.email.trim(), firstName: form.firstName.trim(), lastName: form.lastName.trim(),
        department: form.department.trim() || undefined, jobTitle: form.jobTitle.trim() || undefined,
        roleIds: form.roleId ? [form.roleId] : undefined,
      });
      notify('Invitation sent. The user sets a password from the emailed link.');
      setForm(empty);
      onCreated();
      onClose();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={open} title="Add a user" onClose={onClose}
      footer={<>
        <Button onClick={onClose}>Cancel</Button>
        <Button type="submit" form="create-user" variant="primary" loading={busy}>Send invitation</Button>
      </>}>
      <form id="create-user" onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Email" htmlFor="cu-email"><TextInput id="cu-email" type="email" required value={form.email} onChange={set('email')} /></Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="First name" htmlFor="cu-first"><TextInput id="cu-first" required maxLength={80} value={form.firstName} onChange={set('firstName')} /></Field>
          <Field label="Last name" htmlFor="cu-last"><TextInput id="cu-last" required maxLength={80} value={form.lastName} onChange={set('lastName')} /></Field>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <Field label="Department" htmlFor="cu-dept"><TextInput id="cu-dept" maxLength={100} value={form.department} onChange={set('department')} /></Field>
          <Field label="Job title" htmlFor="cu-title"><TextInput id="cu-title" maxLength={100} value={form.jobTitle} onChange={set('jobTitle')} /></Field>
        </div>
        {can(P.ROLE_ASSIGN) && assignable.length > 0 && (
          <Field label="Role" htmlFor="cu-role" hint="Leave empty to start as Employee.">
            <SelectInput id="cu-role" value={form.roleId} onChange={set('roleId')}>
              <option value="">Employee (default)</option>
              {assignable.filter((r) => r.name !== 'EMPLOYEE').map((role) => <option key={role.id} value={role.id}>{humanize(role.name)}</option>)}
            </SelectInput>
          </Field>
        )}
      </form>
    </Modal>
  );
}

type PendingAction = { title: string; message: string; label: string; danger?: boolean; run: () => Promise<void> } | null;

function UserDrawer({ userId, roles, onClose, onChanged }: {
  userId: string | null; roles: RoleDto[]; onClose: () => void; onChanged: () => void;
}) {
  const { me, can } = useAuth();
  const { notify } = useToast();
  const detail = useAsync(() => (userId ? userApi.get(userId) : Promise.resolve(undefined)), [userId]);
  const activity = useAsync(
    () => (userId && can(P.AUDIT_READ) ? userApi.activity(userId) : Promise.resolve(undefined)), [userId]);
  const [edit, setEdit] = useState<{ firstName: string; lastName: string; department: string; jobTitle: string } | null>(null);
  const [selectedRoles, setSelectedRoles] = useState<Set<string> | null>(null);
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState<PendingAction>(null);

  const user = detail.data;
  const isSelf = user?.id === me?.user.id;
  const form = edit ?? (user ? { firstName: user.firstName, lastName: user.lastName, department: user.department ?? '', jobTitle: user.jobTitle ?? '' } : null);
  const checked = selectedRoles ?? new Set(user?.roles.map((r) => r.id) ?? []);

  const refresh = () => {
    setEdit(null);
    setSelectedRoles(null);
    detail.reload();
    onChanged();
  };
  const attempt = async (work: () => Promise<unknown>, success: string) => {
    setBusy(true);
    try {
      await work();
      notify(success);
      refresh();
    } catch (failure) {
      notify(errorMessage(failure), 'error');
    } finally {
      setBusy(false);
    }
  };
  const confirm = (action: PendingAction) => setPending(action);

  return (
    <Modal open={userId !== null} side title={user?.fullName ?? 'User'} onClose={onClose}>
      {detail.loading && !user && <Spinner />}
      {detail.error && !user && <InlineAlert>{detail.error.message}</InlineAlert>}
      {user && form && (
        <div className="space-y-8">
          <div className="space-y-2">
            <div className="flex items-center gap-3">
              <Avatar name={user.fullName} />
              <div className="min-w-0">
                <p className="truncate font-medium">{user.email}</p>
                <p className="text-xs text-fg-muted">Last sign-in {formatRelative(user.lastLoginAt)}, joined {formatDateTime(user.createdAt)}</p>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2"><StatusBadges user={user} />
              {user.mfaEnabled && <Badge tone="iris">MFA on</Badge>}
              {!user.emailVerified && <Badge tone="warn">Email not verified</Badge>}</div>
          </div>

          <section aria-labelledby="details-h" className="space-y-3">
            <h3 id="details-h" className="text-sm">Details</h3>
            <div className="grid grid-cols-2 gap-3">
              <Field label="First name" htmlFor="ud-first"><TextInput id="ud-first" value={form.firstName} disabled={!can(P.USER_UPDATE)} onChange={(e) => setEdit({ ...form, firstName: e.target.value })} /></Field>
              <Field label="Last name" htmlFor="ud-last"><TextInput id="ud-last" value={form.lastName} disabled={!can(P.USER_UPDATE)} onChange={(e) => setEdit({ ...form, lastName: e.target.value })} /></Field>
              <Field label="Department" htmlFor="ud-dept"><TextInput id="ud-dept" value={form.department} disabled={!can(P.USER_UPDATE)} onChange={(e) => setEdit({ ...form, department: e.target.value })} /></Field>
              <Field label="Job title" htmlFor="ud-title"><TextInput id="ud-title" value={form.jobTitle} disabled={!can(P.USER_UPDATE)} onChange={(e) => setEdit({ ...form, jobTitle: e.target.value })} /></Field>
            </div>
            {can(P.USER_UPDATE) && (
              <Button variant="primary" loading={busy} disabled={!edit}
                onClick={() => attempt(() => userApi.update(user.id, form), 'User updated')}>Save changes</Button>
            )}
          </section>

          <section aria-labelledby="roles-h" className="space-y-3">
            <h3 id="roles-h" className="text-sm">Roles</h3>
            {roles.length === 0 ? (
              <div className="flex flex-wrap gap-1">{user.roles.map((r) => <Badge key={r.id} tone="iris">{humanize(r.name)}</Badge>)}</div>
            ) : (
              <div className="space-y-2.5">
                {roles.map((role) => {
                  const locked = !can(P.ROLE_ASSIGN) || isSelf || !role.assignable;
                  return (
                    <Checkbox key={role.id} label={humanize(role.name)} checked={checked.has(role.id)}
                      disabled={locked} description={!role.assignable && !isSelf ? 'You cannot assign this role' : undefined}
                      onChange={(on) => {
                        const next = new Set(checked);
                        if (on) { next.add(role.id); } else { next.delete(role.id); }
                        setSelectedRoles(next);
                      }} />
                  );
                })}
              </div>
            )}
            {isSelf && <p className="text-xs text-fg-muted">You cannot change your own roles.</p>}
            {can(P.ROLE_ASSIGN) && !isSelf && roles.length > 0 && (
              <Button variant="primary" loading={busy} disabled={!selectedRoles || selectedRoles.size === 0}
                onClick={() => attempt(() => userApi.setRoles(user.id, [...checked]), 'Roles updated')}>Save roles</Button>
            )}
          </section>

          {!isSelf && (can(P.USER_LOCK) || can(P.USER_UPDATE) || can(P.USER_DELETE)) && (
            <section aria-labelledby="actions-h" className="space-y-3">
              <h3 id="actions-h" className="text-sm">Account actions</h3>
              <div className="flex flex-wrap gap-2">
                {can(P.USER_LOCK) && (user.locked
                  ? <Button onClick={() => attempt(() => userApi.unlock(user.id), 'Account unlocked')}>Unlock account</Button>
                  : <Button onClick={() => confirm({ title: 'Lock this account?', message: 'The user is signed out everywhere and cannot sign in until you unlock the account.', label: 'Lock account',
                    run: async () => { await userApi.lock(user.id); notify('Account locked'); refresh(); } })}>Lock account</Button>)}
                {can(P.USER_UPDATE) && (user.status === 'DEACTIVATED'
                  ? <Button onClick={() => attempt(() => userApi.activate(user.id), 'Account reactivated')}>Reactivate</Button>
                  : <Button onClick={() => confirm({ title: 'Deactivate this account?', message: 'The user is signed out everywhere and cannot sign in until the account is reactivated.', label: 'Deactivate',
                    run: async () => { await userApi.deactivate(user.id); notify('Account deactivated'); refresh(); } })}>Deactivate</Button>)}
                {can(P.USER_UPDATE) && user.mfaEnabled && (
                  <Button onClick={() => confirm({ title: 'Reset multi-factor authentication?', message: 'The user can sign in with a password alone until they enroll again.', label: 'Reset MFA',
                    run: async () => { await userApi.resetMfa(user.id); notify('MFA reset'); refresh(); } })}>Reset MFA</Button>)}
                {can(P.USER_DELETE) && (
                  <Button variant="danger" onClick={() => confirm({ title: 'Delete this user?', message: 'Personal data is removed and access ends immediately. Audit history is kept. This cannot be undone.', label: 'Delete user', danger: true,
                    run: async () => { await userApi.remove(user.id); notify('User deleted'); onChanged(); onClose(); } })}>Delete</Button>)}
              </div>
            </section>
          )}

          {can(P.AUDIT_READ) && (
            <section aria-labelledby="activity-h" className="space-y-3">
              <h3 id="activity-h" className="text-sm">Recent activity</h3>
              {activity.loading && !activity.data && <Spinner />}
              {activity.data && activity.data.content.length === 0 && <p className="text-xs text-fg-muted">No activity recorded.</p>}
              <ul className="divide-y divide-ink-700">
                {activity.data?.content.map((entry) => (
                  <li key={entry.id} className="flex items-center justify-between gap-3 py-2">
                    <span>{humanize(entry.action)}</span>
                    <span className="text-xs text-fg-muted">{formatRelative(entry.createdAt)}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>
      )}
      <ConfirmDialog open={pending !== null} title={pending?.title ?? ''} message={pending?.message} confirmLabel={pending?.label ?? ''}
        danger={pending?.danger} onClose={() => setPending(null)}
        onConfirm={async () => {
          try {
            await pending?.run();
          } catch (failure) {
            notify(errorMessage(failure), 'error');
          }
        }} />
    </Modal>
  );
}

export function UsersPage() {
  const { can } = useAuth();
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState<UserStatus | ''>('');
  const [roleId, setRoleId] = useState('');
  const [locked, setLocked] = useState('');
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [selected, setSelected] = useState<string | null>(null);
  const q = useDebounced(search);

  const roles = useAsync(() => (can(P.ROLE_READ) ? roleApi.list() : Promise.resolve([] as RoleDto[])), []);
  const users = useAsync(
    () => userApi.search({ q, status, roleId: roleId || undefined, locked: locked === '' ? undefined : locked === 'yes', page, size: 15 }),
    [q, status, roleId, locked, page]);
  const roleList = roles.data ?? [];
  const reset = (apply: () => void) => { apply(); setPage(0); };

  return (
    <>
      <PageHeader title="Users" description="People in your organization, their roles and the state of their accounts."
        action={can(P.USER_CREATE) ? <Button variant="primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />Add user</Button> : undefined} />
      <Card padded={false}>
        <div className="flex flex-wrap gap-3 border-b border-ink-700 p-4">
          <div className="relative min-w-[220px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-fg-faint" aria-hidden />
            <TextInput aria-label="Search users" placeholder="Search by name or email" className="pl-9" value={search}
              onChange={(e) => reset(() => setSearch(e.target.value))} />
          </div>
          <SelectInput aria-label="Filter by status" className="w-40" value={status} onChange={(e) => reset(() => setStatus(e.target.value as UserStatus | ''))}>
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="PENDING_VERIFICATION">Invited</option>
            <option value="DEACTIVATED">Deactivated</option>
          </SelectInput>
          {roleList.length > 0 && (
            <SelectInput aria-label="Filter by role" className="w-44" value={roleId} onChange={(e) => reset(() => setRoleId(e.target.value))}>
              <option value="">All roles</option>
              {roleList.map((role) => <option key={role.id} value={role.id}>{humanize(role.name)}</option>)}
            </SelectInput>
          )}
          <SelectInput aria-label="Filter by lock state" className="w-44" value={locked} onChange={(e) => reset(() => setLocked(e.target.value))}>
            <option value="">Any lock state</option>
            <option value="yes">Locked</option>
            <option value="no">Not locked</option>
          </SelectInput>
        </div>
        <DataBoundary loading={users.loading} error={users.error} data={users.data} onRetry={users.reload}
          isEmpty={(result) => result.content.length === 0}
          empty={<EmptyState title="No users found" description="Try a different search or clear the filters." />}>
          {(result) => (
            <>
              <Table>
                <thead className="border-b border-ink-700">
                  <tr><th className="th">User</th><th className="th">Roles</th><th className="th">Status</th><th className="th">Last sign-in</th></tr>
                </thead>
                <tbody className="divide-y divide-ink-700">
                  {result.content.map((user) => (
                    <tr key={user.id} className="hover:bg-ink-850">
                      <td className="td">
                        <button type="button" onClick={() => setSelected(user.id)} className="flex items-center gap-3 text-left">
                          <Avatar name={user.fullName} />
                          <span><span className="block font-medium">{user.fullName}</span><span className="block text-xs text-fg-muted">{user.email}</span></span>
                        </button>
                      </td>
                      <td className="td"><span className="flex flex-wrap gap-1">{user.roles.map((r) => <Badge key={r.id} tone="iris">{humanize(r.name)}</Badge>)}</span></td>
                      <td className="td"><StatusBadges user={user} /></td>
                      <td className="td text-fg-muted">{formatRelative(user.lastLoginAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </Table>
              <Pagination page={result.page} totalPages={result.totalPages} totalElements={result.totalElements} onChange={setPage} />
            </>
          )}
        </DataBoundary>
      </Card>
      <CreateUserModal open={creating} roles={roleList} onClose={() => setCreating(false)} onCreated={users.reload} />
      <UserDrawer userId={selected} roles={roleList} onClose={() => setSelected(null)} onChanged={users.reload} />
    </>
  );
}
