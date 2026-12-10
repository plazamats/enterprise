import { Check, Minus } from 'lucide-react';
import { Fragment, useState } from 'react';
import { roleApi } from '../api/endpoints';
import type { RoleDto } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import { Badge, Card, DataBoundary, EmptyState, InlineAlert, PageHeader } from '../components/ui';
import { errorMessage, useAsync } from '../hooks';
import { humanize } from '../lib/format';
import { P } from '../lib/permissions';

export function PermissionsPage() {
  const { me, can } = useAuth();
  const { notify } = useToast();
  const permissions = useAsync(() => roleApi.permissions(), []);
  const roles = useAsync(() => (can(P.ROLE_READ) ? roleApi.list() : Promise.resolve([] as RoleDto[])), []);
  const [busyCell, setBusyCell] = useState<string | null>(null);
  const held = new Set(me?.permissions ?? []);
  const roleList = [...(roles.data ?? [])].sort((a, b) => b.rank - a.rank);

  const toggle = async (role: RoleDto, code: string) => {
    const next = role.permissions.includes(code) ? role.permissions.filter((c) => c !== code) : [...role.permissions, code];
    setBusyCell(`${role.id}:${code}`);
    try {
      await roleApi.update(role.id, { permissionCodes: next });
      roles.reload();
    } catch (failure) {
      notify(errorMessage(failure), 'error');
    } finally {
      setBusyCell(null);
    }
  };

  return (
    <>
      <PageHeader title="Permissions" description="Every permission in the system and which roles carry it. Custom roles can be adjusted here when you hold the permission yourself." />
      {roles.error && <div className="mb-4"><InlineAlert>{roles.error.message}</InlineAlert></div>}
      <Card padded={false}>
        <DataBoundary loading={permissions.loading} error={permissions.error} data={permissions.data} onRetry={permissions.reload}
          isEmpty={(list) => list.length === 0} empty={<EmptyState title="No permissions" />}>
          {(list) => {
            const categories = [...new Set(list.map((p) => p.category))];
            return (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[720px] border-collapse text-sm">
                  <thead className="border-b border-ink-700">
                    <tr>
                      <th className="th">Permission</th>
                      {roleList.map((role) => (
                        <th key={role.id} className="th text-center">
                          <span className="block">{humanize(role.name)}</span>
                          {!role.system && <Badge tone="iris">Custom</Badge>}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {categories.map((category) => (
                      <Fragment key={category}>
                        <tr className="bg-ink-850"><td colSpan={roleList.length + 1} className="px-4 py-2 text-xs font-medium text-fg-muted">{category}</td></tr>
                        {list.filter((p) => p.category === category).map((permission) => (
                          <tr key={permission.code} className="border-t border-ink-700">
                            <td className="td"><p className="font-mono text-xs">{permission.code}</p><p className="text-xs text-fg-muted">{permission.description}</p></td>
                            {roleList.map((role) => {
                              const on = role.permissions.includes(permission.code);
                              const editable = !role.system && can(P.ROLE_MANAGE) && (held.has(permission.code) || on);
                              const cellKey = `${role.id}:${permission.code}`;
                              return (
                                <td key={role.id} className="td text-center">
                                  {editable ? (
                                    <button type="button" disabled={busyCell === cellKey} onClick={() => toggle(role, permission.code)}
                                      aria-label={`${on ? 'Remove' : 'Grant'} ${permission.code} ${on ? 'from' : 'to'} ${role.name}`} aria-pressed={on}
                                      className={`inline-flex h-7 w-7 items-center justify-center rounded border ${on ? 'border-iris bg-iris-soft text-iris' : 'border-ink-600 text-fg-faint hover:border-fg-faint'}`}>
                                      {on ? <Check className="h-4 w-4" /> : <Minus className="h-4 w-4" />}
                                    </button>
                                  ) : on ? (
                                    <Check className="mx-auto h-4 w-4 text-ok" aria-label="Granted" />
                                  ) : (
                                    <Minus className="mx-auto h-4 w-4 text-ink-600" aria-label="Not granted" />
                                  )}
                                </td>
                              );
                            })}
                          </tr>
                        ))}
                      </Fragment>
                    ))}
                  </tbody>
                </table>
              </div>
            );
          }}
        </DataBoundary>
      </Card>
      {!can(P.ROLE_READ) && <p className="mt-3 text-xs text-fg-muted">You can see the catalog, but listing roles needs the ROLE_READ permission.</p>}
    </>
  );
}
