import { Plus } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { organizationApi } from '../api/endpoints';
import type { OrganizationDto } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import {
  Badge, Button, Card, ConfirmDialog, DataBoundary, EmptyState, Field, InlineAlert, Modal, PageHeader, Pagination,
  Table, TextInput, Toggle,
} from '../components/ui';
import { errorMessage, useAsync } from '../hooks';
import { formatDateTime, humanize } from '../lib/format';
import { P } from '../lib/permissions';

function SettingsCard({ org, onSaved }: { org: OrganizationDto; onSaved: () => void }) {
  const { can, me, reloadProfile } = useAuth();
  const { notify } = useToast();
  const [name, setName] = useState(org.name);
  const [mfaRequired, setMfaRequired] = useState(org.mfaRequired);
  const [domain, setDomain] = useState(org.allowedEmailDomain ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const editable = can(P.ORGANIZATION_MANAGE);

  useEffect(() => {
    setName(org.name);
    setMfaRequired(org.mfaRequired);
    setDomain(org.allowedEmailDomain ?? '');
    setError(null);
  }, [org]);

  const save = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await organizationApi.update(org.id, { name: name.trim(), mfaRequired, allowedEmailDomain: domain.trim() });
      notify('Organization settings saved');
      if (org.id === me?.organization.id) {
        await reloadProfile();
      }
      onSaved();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card title="Settings" description={`Slug ${org.slug}, created ${formatDateTime(org.createdAt)}`}
      action={<Badge tone={org.status === 'ACTIVE' ? 'ok' : 'bad'}>{humanize(org.status)}</Badge>}>
      <form onSubmit={save} className="space-y-5">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Organization name" htmlFor="org-name">
          <TextInput id="org-name" value={name} minLength={2} maxLength={150} disabled={!editable} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Field label="Allowed email domain" htmlFor="org-domain" hint="When set, new users must have an address at this domain. Leave empty for no restriction.">
          <TextInput id="org-domain" placeholder="example.com" value={domain} disabled={!editable} onChange={(e) => setDomain(e.target.value)} />
        </Field>
        <Toggle label="Require multi-factor authentication" description="Members must enroll an authenticator app before they can use anything else."
          checked={mfaRequired} disabled={!editable} onChange={setMfaRequired} />
        {editable && <Button type="submit" variant="primary" loading={busy}>Save settings</Button>}
      </form>
    </Card>
  );
}

function MembersCard({ orgId }: { orgId: string }) {
  const [page, setPage] = useState(0);
  const members = useAsync(() => organizationApi.members(orgId, page), [orgId, page]);
  useEffect(() => setPage(0), [orgId]);
  return (
    <Card title="Members" padded={false}>
      <DataBoundary loading={members.loading} error={members.error} data={members.data} onRetry={members.reload}
        isEmpty={(result) => result.content.length === 0} empty={<EmptyState title="No members" />}>
        {(result) => (
          <>
            <Table>
              <thead className="border-b border-ink-700"><tr><th className="th">Name</th><th className="th">Type</th><th className="th">Status</th><th className="th">Joined</th></tr></thead>
              <tbody className="divide-y divide-ink-700">
                {result.content.map((member) => (
                  <tr key={member.userId}>
                    <td className="td"><p className="font-medium">{member.fullName}</p><p className="text-xs text-fg-muted">{member.email}</p></td>
                    <td className="td">{humanize(member.memberType)}</td>
                    <td className="td"><Badge tone={member.status === 'ACTIVE' ? 'ok' : 'warn'}>{humanize(member.status)}</Badge></td>
                    <td className="td text-fg-muted">{formatDateTime(member.joinedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </Table>
            <Pagination page={result.page} totalPages={result.totalPages} totalElements={result.totalElements} onChange={setPage} />
          </>
        )}
      </DataBoundary>
    </Card>
  );
}

function CreateOrganizationModal({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: () => void }) {
  const { notify } = useToast();
  const blank = { name: '', adminEmail: '', adminFirstName: '', adminLastName: '' };
  const [form, setForm] = useState(blank);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const set = (key: keyof typeof blank) => (event: { target: { value: string } }) => setForm((c) => ({ ...c, [key]: event.target.value }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await organizationApi.create({ ...form, adminEmail: form.adminEmail.trim() });
      notify('Organization created and administrator invited');
      setForm(blank);
      onCreated();
      onClose();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={open} title="New organization" onClose={onClose}
      footer={<><Button onClick={onClose}>Cancel</Button><Button type="submit" form="create-org" variant="primary" loading={busy}>Create and invite</Button></>}>
      <form id="create-org" onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Organization name" htmlFor="co-name"><TextInput id="co-name" required minLength={2} value={form.name} onChange={set('name')} /></Field>
        <p className="text-xs text-fg-muted">The first administrator receives an invitation email and chooses their own password.</p>
        <Field label="Administrator email" htmlFor="co-email"><TextInput id="co-email" type="email" required value={form.adminEmail} onChange={set('adminEmail')} /></Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="First name" htmlFor="co-first"><TextInput id="co-first" required value={form.adminFirstName} onChange={set('adminFirstName')} /></Field>
          <Field label="Last name" htmlFor="co-last"><TextInput id="co-last" required value={form.adminLastName} onChange={set('adminLastName')} /></Field>
        </div>
      </form>
    </Modal>
  );
}

export function OrganizationsPage() {
  const { me, isPlatformAdmin } = useAuth();
  const { notify } = useToast();
  const [selectedId, setSelectedId] = useState(me?.organization.id ?? '');
  const [listPage, setListPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [toggling, setToggling] = useState<OrganizationDto | null>(null);
  const list = useAsync(() => (isPlatformAdmin ? organizationApi.list(listPage) : Promise.resolve(undefined)), [isPlatformAdmin, listPage]);
  const current = useAsync(() => organizationApi.get(selectedId), [selectedId]);

  return (
    <>
      <PageHeader title="Organizations"
        description={isPlatformAdmin ? 'Every tenant on the platform. Select one to see its settings and members.' : 'Settings and members of your organization.'}
        action={isPlatformAdmin ? <Button variant="primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />New organization</Button> : undefined} />
      <div className="space-y-6">
        {isPlatformAdmin && (
          <Card title="All organizations" padded={false}>
            <DataBoundary loading={list.loading} error={list.error} data={list.data} onRetry={list.reload}
              isEmpty={(result) => result.content.length === 0} empty={<EmptyState title="No organizations" />}>
              {(result) => (
                <>
                  <Table>
                    <thead className="border-b border-ink-700"><tr><th className="th">Name</th><th className="th">Members</th><th className="th">Status</th><th className="th"><span className="sr-only">Actions</span></th></tr></thead>
                    <tbody className="divide-y divide-ink-700">
                      {result.content.map((org) => (
                        <tr key={org.id} className={org.id === selectedId ? 'bg-ink-850' : 'hover:bg-ink-850'}>
                          <td className="td"><button type="button" className="text-left font-medium hover:text-iris" onClick={() => setSelectedId(org.id)}>{org.name}</button>
                            {org.platform && <span className="ml-2"><Badge tone="iris">Platform</Badge></span>}</td>
                          <td className="td tabular-nums">{org.memberCount ?? 0}</td>
                          <td className="td"><Badge tone={org.status === 'ACTIVE' ? 'ok' : 'bad'}>{humanize(org.status)}</Badge></td>
                          <td className="td text-right">{!org.platform && (
                            <Button size="sm" variant="ghost" onClick={() => setToggling(org)}>{org.status === 'ACTIVE' ? 'Suspend' : 'Reactivate'}</Button>)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </Table>
                  <Pagination page={result.page} totalPages={result.totalPages} totalElements={result.totalElements} onChange={setListPage} />
                </>
              )}
            </DataBoundary>
          </Card>
        )}
        {current.error && <InlineAlert>{current.error.message}</InlineAlert>}
        {current.data && (
          <div className="grid gap-6 xl:grid-cols-2">
            <SettingsCard org={current.data} onSaved={() => { current.reload(); list.reload(); }} />
            <MembersCard orgId={current.data.id} />
          </div>
        )}
      </div>
      <CreateOrganizationModal open={creating} onClose={() => setCreating(false)} onCreated={list.reload} />
      <ConfirmDialog open={toggling !== null} danger={toggling?.status === 'ACTIVE'}
        title={toggling?.status === 'ACTIVE' ? 'Suspend this organization?' : 'Reactivate this organization?'}
        message={toggling?.status === 'ACTIVE' ? 'Everyone in it is signed out and cannot sign in until it is reactivated.' : 'Members can sign in again.'}
        confirmLabel={toggling?.status === 'ACTIVE' ? 'Suspend' : 'Reactivate'} onClose={() => setToggling(null)}
        onConfirm={async () => {
          if (!toggling) { return; }
          try {
            await (toggling.status === 'ACTIVE' ? organizationApi.suspend(toggling.id) : organizationApi.activate(toggling.id));
            notify(toggling.status === 'ACTIVE' ? 'Organization suspended' : 'Organization reactivated');
            list.reload();
            current.reload();
          } catch (failure) {
            notify(errorMessage(failure), 'error');
          }
        }} />
    </>
  );
}
