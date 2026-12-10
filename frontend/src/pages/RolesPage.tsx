import { Plus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { roleApi } from '../api/endpoints';
import type { PermissionDto, RoleDto } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import {
  Badge, Button, Card, Checkbox, ConfirmDialog, DataBoundary, EmptyState, Field, InlineAlert, Modal, PageHeader,
  Spinner, Table, TextArea, TextInput,
} from '../components/ui';
import { errorMessage, useAsync } from '../hooks';
import { humanize } from '../lib/format';
import { P } from '../lib/permissions';

function groupByCategory(permissions: PermissionDto[]): [string, PermissionDto[]][] {
  const groups = new Map<string, PermissionDto[]>();
  permissions.forEach((permission) => groups.set(permission.category, [...(groups.get(permission.category) ?? []), permission]));
  return [...groups.entries()];
}


function RoleEditor({ role, creating, onClose, onSaved }: {
  role: RoleDto | null; creating: boolean; onClose: () => void; onSaved: () => void;
}) {
  const { me, can } = useAuth();
  const { notify } = useToast();
  const open = creating || role !== null;
  const readOnly = !!role?.system || !can(P.ROLE_MANAGE);
  const catalog = useAsync(() => (open ? roleApi.permissions() : Promise.resolve([] as PermissionDto[])), [open]);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [rank, setRank] = useState(20);
  const [codes, setCodes] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loadedFor, setLoadedFor] = useState<string | null>(null);

  const key = creating ? 'new' : role?.id ?? null;
  if (open && loadedFor !== key) {
    setLoadedFor(key);
    setName(role?.name ?? '');
    setDescription(role?.description ?? '');
    setRank(role?.rank ?? 20);
    setCodes(new Set(role?.permissions ?? []));
    setError(null);
  }
  if (!open && loadedFor !== null) {
    setLoadedFor(null);
  }

  const held = new Set(me?.permissions ?? []);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      if (creating) {
        await roleApi.create({ name: name.trim(), description: description.trim() || undefined, rank, permissionCodes: [...codes] });
        notify('Role created');
      } else if (role) {
        await roleApi.update(role.id, { description: description.trim(), rank, permissionCodes: [...codes] });
        notify('Role updated');
      }
      onSaved();
      onClose();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  const title = creating ? 'New custom role' : readOnly ? `${humanize(role?.name ?? '')} role` : `Edit ${humanize(role?.name ?? '')}`;
  return (
    <Modal open={open} title={title} wide onClose={onClose}
      footer={readOnly ? <Button onClick={onClose}>Close</Button> : <>
        <Button onClick={onClose}>Cancel</Button>
        <Button type="submit" form="role-form" variant="primary" loading={busy}>{creating ? 'Create role' : 'Save changes'}</Button>
      </>}>
      <form id="role-form" onSubmit={submit} className="space-y-5">
        {error && <InlineAlert>{error}</InlineAlert>}
        {role?.system && <InlineAlert tone="info">System roles are fixed. Create a custom role to adjust permissions.</InlineAlert>}
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Name" htmlFor="role-name" hint="Uppercase letters, digits and underscores.">
            <TextInput id="role-name" value={name} disabled={!creating} required pattern="^[A-Z][A-Z0-9_]{2,49}$" placeholder="TEAM_LEAD"
              onChange={(e) => setName(e.target.value.toUpperCase())} />
          </Field>
          <Field label="Rank" htmlFor="role-rank" hint="Must be lower than your own highest role.">
            <TextInput id="role-rank" type="number" min={1} max={99} value={rank} disabled={readOnly}
              onChange={(e) => setRank(Number(e.target.value))} />
          </Field>
        </div>
        <Field label="Description" htmlFor="role-desc">
          <TextArea id="role-desc" maxLength={255} value={description} disabled={readOnly} onChange={(e) => setDescription(e.target.value)} />
        </Field>
        <fieldset className="space-y-4">
          <legend className="text-xs font-medium text-fg-muted">Permissions</legend>
          {catalog.loading && !catalog.data && <Spinner />}
          {catalog.error && <InlineAlert>{catalog.error.message}</InlineAlert>}
          {groupByCategory(catalog.data ?? []).map(([category, items]) => (
            <div key={category}>
              <p className="mb-2 text-xs font-medium text-fg-faint">{category}</p>
              <div className="space-y-2.5">
                {items.map((permission) => {
                  const mine = held.has(permission.code);
                  return (
                    <Checkbox key={permission.code} label={permission.code} description={mine || readOnly ? permission.description : `${permission.description}. You do not hold this permission.`}
                      checked={codes.has(permission.code)} disabled={readOnly || (!mine && !codes.has(permission.code))}
                      onChange={(on) => setCodes((current) => {
                        const next = new Set(current);
                        if (on) { next.add(permission.code); } else { next.delete(permission.code); }
                        return next;
                      })} />
                  );
                })}
              </div>
            </div>
          ))}
        </fieldset>
      </form>
    </Modal>
  );
}

export function RolesPage() {
  const { can } = useAuth();
  const { notify } = useToast();
  const roles = useAsync(() => roleApi.list(), []);
  const [editing, setEditing] = useState<RoleDto | null>(null);
  const [creating, setCreating] = useState(false);
  const [deleting, setDeleting] = useState<RoleDto | null>(null);

  return (
    <>
      <PageHeader title="Roles" description="A role bundles permissions. A higher rank can manage lower ranks, never the other way round."
        action={can(P.ROLE_MANAGE) ? <Button variant="primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />New role</Button> : undefined} />
      <Card padded={false}>
        <DataBoundary loading={roles.loading} error={roles.error} data={roles.data} onRetry={roles.reload}
          isEmpty={(list) => list.length === 0} empty={<EmptyState title="No roles" />}>
          {(list) => (
            <Table>
              <thead className="border-b border-ink-700">
                <tr><th className="th">Role</th><th className="th">Type</th><th className="th">Rank</th><th className="th">Permissions</th><th className="th"><span className="sr-only">Actions</span></th></tr>
              </thead>
              <tbody className="divide-y divide-ink-700">
                {list.map((role) => (
                  <tr key={role.id} className="hover:bg-ink-850">
                    <td className="td"><p className="font-medium">{humanize(role.name)}</p>{role.description && <p className="text-xs text-fg-muted">{role.description}</p>}</td>
                    <td className="td"><Badge tone={role.system ? 'neutral' : 'iris'}>{role.system ? 'System' : 'Custom'}</Badge></td>
                    <td className="td tabular-nums">{role.rank}</td>
                    <td className="td tabular-nums">{role.permissions.length}</td>
                    <td className="td text-right">
                      <span className="inline-flex gap-1.5">
                        <Button size="sm" variant="ghost" onClick={() => setEditing(role)}>{role.system || !can(P.ROLE_MANAGE) ? 'View' : 'Edit'}</Button>
                        {!role.system && can(P.ROLE_MANAGE) && <Button size="sm" variant="ghost" onClick={() => setDeleting(role)}>Delete</Button>}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </Table>
          )}
        </DataBoundary>
      </Card>
      <RoleEditor role={editing} creating={creating} onClose={() => { setEditing(null); setCreating(false); }} onSaved={roles.reload} />
      <ConfirmDialog open={deleting !== null} danger title="Delete this role?" confirmLabel="Delete role"
        message={`Delete ${humanize(deleting?.name ?? '')}? A role that people still hold cannot be deleted.`}
        onClose={() => setDeleting(null)}
        onConfirm={async () => {
          try {
            await roleApi.remove(deleting?.id ?? '');
            notify('Role deleted');
            roles.reload();
          } catch (failure) {
            notify(errorMessage(failure), 'error');
          }
        }} />
    </>
  );
}
