import { useState } from 'react';
import { auditApi } from '../api/endpoints';
import { AUDIT_ACTIONS, type AuditAction, type AuditLogDto, type AuditOutcome } from '../api/types';
import { Badge, Button, Card, DataBoundary, EmptyState, Field, Modal, PageHeader, Pagination, SelectInput, Table, TextInput } from '../components/ui';
import { useAsync } from '../hooks';
import { formatDateTime, humanize } from '../lib/format';

export function AuditLogsPage() {
  const [action, setAction] = useState<AuditAction | ''>('');
  const [outcome, setOutcome] = useState<AuditOutcome | ''>('');
  const [from, setFrom] = useState('');
  const [until, setUntil] = useState('');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<AuditLogDto | null>(null);

  const logs = useAsync(() => auditApi.search({
    action, outcome, page, size: 25,
    from: from ? new Date(`${from}T00:00:00`).toISOString() : undefined,
    until: until ? new Date(`${until}T23:59:59.999`).toISOString() : undefined,
  }), [action, outcome, from, until, page]);
  const reset = (apply: () => void) => { apply(); setPage(0); };

  return (
    <>
      <PageHeader title="Audit logs" description="A permanent record of sign-ins, administrative changes and denied requests. Entries cannot be edited or deleted." />
      <Card padded={false}>
        <div className="flex flex-wrap items-end gap-3 border-b border-ink-700 p-4">
          <Field label="Action" htmlFor="f-action">
            <SelectInput id="f-action" className="w-56" value={action} onChange={(e) => reset(() => setAction(e.target.value as AuditAction | ''))}>
              <option value="">All actions</option>
              {AUDIT_ACTIONS.map((a) => <option key={a} value={a}>{humanize(a)}</option>)}
            </SelectInput>
          </Field>
          <Field label="Outcome" htmlFor="f-outcome">
            <SelectInput id="f-outcome" className="w-36" value={outcome} onChange={(e) => reset(() => setOutcome(e.target.value as AuditOutcome | ''))}>
              <option value="">Any</option>
              <option value="SUCCESS">Success</option>
              <option value="FAILURE">Failure</option>
            </SelectInput>
          </Field>
          <Field label="From" htmlFor="f-from"><TextInput id="f-from" type="date" value={from} onChange={(e) => reset(() => setFrom(e.target.value))} /></Field>
          <Field label="Until" htmlFor="f-until"><TextInput id="f-until" type="date" value={until} onChange={(e) => reset(() => setUntil(e.target.value))} /></Field>
          {(action || outcome || from || until) && (
            <Button variant="ghost" onClick={() => reset(() => { setAction(''); setOutcome(''); setFrom(''); setUntil(''); })}>Clear filters</Button>
          )}
        </div>
        <DataBoundary loading={logs.loading} error={logs.error} data={logs.data} onRetry={logs.reload}
          isEmpty={(result) => result.content.length === 0}
          empty={<EmptyState title="No matching events" description="Change the filters or widen the date range." />} rows={8}>
          {(result) => (
            <>
              <Table>
                <thead className="border-b border-ink-700"><tr><th className="th">When</th><th className="th">Actor</th><th className="th">Action</th><th className="th">Outcome</th><th className="th">Address</th><th className="th"><span className="sr-only">Details</span></th></tr></thead>
                <tbody className="divide-y divide-ink-700">
                  {result.content.map((entry) => (
                    <tr key={entry.id} className="hover:bg-ink-850">
                      <td className="td whitespace-nowrap text-fg-muted">{formatDateTime(entry.createdAt)}</td>
                      <td className="td">{entry.actorEmail ?? <span className="text-fg-faint">Not signed in</span>}</td>
                      <td className="td">{humanize(entry.action)}</td>
                      <td className="td"><Badge tone={entry.outcome === 'SUCCESS' ? 'ok' : 'bad'}>{humanize(entry.outcome)}</Badge></td>
                      <td className="td font-mono text-xs text-fg-muted">{entry.ipAddress ?? ''}</td>
                      <td className="td text-right"><Button size="sm" variant="ghost" onClick={() => setSelected(entry)}>Details</Button></td>
                    </tr>
                  ))}
                </tbody>
              </Table>
              <Pagination page={result.page} totalPages={result.totalPages} totalElements={result.totalElements} onChange={setPage} />
            </>
          )}
        </DataBoundary>
      </Card>
      <Modal open={selected !== null} title={selected ? humanize(selected.action) : ''} onClose={() => setSelected(null)} wide>
        {selected && (
          <dl className="space-y-3 text-sm">
            <div><dt className="text-xs text-fg-muted">When</dt><dd>{formatDateTime(selected.createdAt)}</dd></div>
            <div><dt className="text-xs text-fg-muted">Actor</dt><dd>{selected.actorEmail ?? 'Not signed in'}</dd></div>
            <div><dt className="text-xs text-fg-muted">Target</dt><dd className="font-mono text-xs">{selected.entityType ?? 'None'} {selected.entityId ?? ''}</dd></div>
            <div><dt className="text-xs text-fg-muted">Details</dt>
              <dd><pre className="mt-1 max-h-72 overflow-auto rounded-field bg-ink-900 p-3 font-mono text-xs">{JSON.stringify(selected.metadata, null, 2)}</pre></dd></div>
          </dl>
        )}
      </Modal>
    </>
  );
}
