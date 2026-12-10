import { CheckCircle2, CircleDot, MessageSquare, Plus, XCircle } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { accessRequestApi } from '../api/endpoints';
import type { AccessLevel, AccessRequestDto, AccessRequestStatus } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import {
  Badge, Button, Card, DataBoundary, EmptyState, Field, InlineAlert, Modal, PageHeader, Pagination, SelectInput,
  Spinner, Table, TextArea, TextInput,
} from '../components/ui';
import { errorMessage, useAsync, useDebounced } from '../hooks';
import { formatDateTime, formatRelative, humanize } from '../lib/format';
import { P } from '../lib/permissions';

const STATUS_TONE = { PENDING: 'warn', APPROVED: 'ok', REJECTED: 'bad', CANCELLED: 'neutral' } as const;

export function RequestStatus({ status }: { status: AccessRequestStatus }) {
  return <Badge tone={STATUS_TONE[status]}>{humanize(status)}</Badge>;
}

function NewRequestModal({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: () => void }) {
  const { notify } = useToast();
  const [resourceName, setResourceName] = useState('');
  const [accessLevel, setAccessLevel] = useState<AccessLevel>('READ');
  const [justification, setJustification] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await accessRequestApi.create({ resourceName: resourceName.trim(), accessLevel, justification: justification.trim() });
      notify('Request submitted');
      setResourceName('');
      setJustification('');
      onCreated();
      onClose();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={open} title="Request access" onClose={onClose}
      footer={<><Button onClick={onClose}>Cancel</Button><Button type="submit" form="new-request" variant="primary" loading={busy}>Submit request</Button></>}>
      <form id="new-request" onSubmit={submit} className="space-y-4">
        {error && <InlineAlert>{error}</InlineAlert>}
        <Field label="Resource" htmlFor="ar-resource" hint="The system, folder or application you need.">
          <TextInput id="ar-resource" required maxLength={150} value={resourceName} onChange={(e) => setResourceName(e.target.value)} />
        </Field>
        <Field label="Access level" htmlFor="ar-level">
          <SelectInput id="ar-level" value={accessLevel} onChange={(e) => setAccessLevel(e.target.value as AccessLevel)}>
            <option value="READ">Read</option>
            <option value="WRITE">Write</option>
            <option value="MANAGE">Manage</option>
          </SelectInput>
        </Field>
        <Field label="Why do you need it?" htmlFor="ar-why" hint="At least 10 characters. Reviewers read this before deciding.">
          <TextArea id="ar-why" required minLength={10} maxLength={2000} value={justification} onChange={(e) => setJustification(e.target.value)} />
        </Field>
      </form>
    </Modal>
  );
}

const EVENT_ICON = { CREATED: CircleDot, COMMENT: MessageSquare, APPROVED: CheckCircle2, REJECTED: XCircle, CANCELLED: XCircle } as const;
const EVENT_LABEL = { CREATED: 'submitted the request', COMMENT: 'commented', APPROVED: 'approved the request', REJECTED: 'rejected the request', CANCELLED: 'cancelled the request' } as const;

function RequestDrawer({ id, onClose, onChanged }: { id: string | null; onClose: () => void; onChanged: () => void }) {
  const { me, can } = useAuth();
  const { notify } = useToast();
  const detail = useAsync(() => (id ? accessRequestApi.get(id) : Promise.resolve(undefined)), [id]);
  const [comment, setComment] = useState('');
  const [busy, setBusy] = useState(false);
  const request = detail.data;
  const own = request?.requester.id === me?.user.id;
  const pending = request?.status === 'PENDING';

  const run = async (work: () => Promise<AccessRequestDto>, success: string) => {
    setBusy(true);
    try {
      await work();
      notify(success);
      setComment('');
      detail.reload();
      onChanged();
    } catch (failure) {
      notify(errorMessage(failure), 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal open={id !== null} side title={request?.resourceName ?? 'Access request'} onClose={onClose}>
      {detail.loading && !request && <Spinner />}
      {detail.error && !request && <InlineAlert>{detail.error.message}</InlineAlert>}
      {request && (
        <div className="space-y-6">
          <div className="flex flex-wrap items-center gap-2">
            <RequestStatus status={request.status} />
            <Badge tone="iris">{humanize(request.accessLevel)} access</Badge>
          </div>
          <dl className="grid grid-cols-2 gap-4 text-sm">
            <div><dt className="text-xs text-fg-muted">Requested by</dt><dd>{request.requester.name}</dd></div>
            <div><dt className="text-xs text-fg-muted">Submitted</dt><dd>{formatDateTime(request.createdAt)}</dd></div>
            {request.reviewer && <div><dt className="text-xs text-fg-muted">Decided by</dt><dd>{request.reviewer.name}</dd></div>}
            {request.reviewedAt && <div><dt className="text-xs text-fg-muted">Decided</dt><dd>{formatDateTime(request.reviewedAt)}</dd></div>}
          </dl>
          <div>
            <p className="text-xs text-fg-muted">Justification</p>
            <p className="mt-1 whitespace-pre-wrap text-sm">{request.justification}</p>
          </div>

          <section aria-labelledby="history-h">
            <h3 id="history-h" className="mb-3 text-sm">History</h3>
            <ol className="space-y-4 border-l border-ink-700 pl-5">
              {request.history?.map((event) => {
                const Icon = EVENT_ICON[event.type];
                return (
                  <li key={event.id} className="relative">
                    <Icon className="absolute -left-[30px] top-0.5 h-4 w-4 bg-ink-850 text-iris" aria-hidden />
                    <p className="text-sm"><span className="font-medium">{event.author.name}</span> {EVENT_LABEL[event.type]}</p>
                    {event.body && <p className="mt-1 whitespace-pre-wrap rounded-field bg-ink-800 px-3 py-2 text-sm text-fg-muted">{event.body}</p>}
                    <p className="mt-1 text-xs text-fg-faint">{formatRelative(event.createdAt)}</p>
                  </li>
                );
              })}
            </ol>
          </section>

          <section className="space-y-3">
            <Field label={pending && can(P.ACCESS_REQUEST_APPROVE) && !own ? 'Comment (required to reject)' : 'Add a comment'} htmlFor="ar-comment">
              <TextArea id="ar-comment" maxLength={1000} value={comment} onChange={(e) => setComment(e.target.value)} />
            </Field>
            <div className="flex flex-wrap gap-2">
              <Button disabled={!comment.trim()} loading={busy}
                onClick={() => run(() => accessRequestApi.comment(request.id, comment), 'Comment added')}>Comment</Button>
              {pending && can(P.ACCESS_REQUEST_APPROVE) && !own && (
                <>
                  <Button variant="primary" loading={busy} onClick={() => run(() => accessRequestApi.approve(request.id, comment || undefined), 'Request approved')}>Approve</Button>
                  <Button variant="danger" loading={busy} disabled={!comment.trim()}
                    onClick={() => run(() => accessRequestApi.reject(request.id, comment), 'Request rejected')}>Reject</Button>
                </>
              )}
              {pending && own && <Button variant="ghost" loading={busy} onClick={() => run(() => accessRequestApi.cancel(request.id), 'Request cancelled')}>Cancel request</Button>}
            </div>
            {pending && own && can(P.ACCESS_REQUEST_APPROVE) && <p className="text-xs text-fg-muted">You cannot decide your own request.</p>}
          </section>
        </div>
      )}
    </Modal>
  );
}

export function AccessRequestsPage() {
  const { can } = useAuth();
  const canReview = can(P.ACCESS_REQUEST_READ);
  const [tab, setTab] = useState<'mine' | 'queue'>(canReview ? 'queue' : 'mine');
  const [status, setStatus] = useState<AccessRequestStatus | ''>(canReview ? 'PENDING' : '');
  const [text, setText] = useState('');
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [selected, setSelected] = useState<string | null>(null);
  const q = useDebounced(text);
  const list = useAsync(
    () => (tab === 'queue' ? accessRequestApi.queue(status, q, page) : accessRequestApi.mine(status, page)),
    [tab, status, q, page]);

  return (
    <>
      <PageHeader title="Access requests" description="Ask for access to restricted resources and follow the decision."
        action={can(P.ACCESS_REQUEST_CREATE) ? <Button variant="primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" aria-hidden />New request</Button> : undefined} />
      <Card padded={false}>
        <div className="flex flex-wrap items-center gap-3 border-b border-ink-700 p-4">
          {canReview && (
            <div role="tablist" aria-label="Request lists" className="flex rounded-field bg-ink-800 p-0.5">
              {(['queue', 'mine'] as const).map((value) => (
                <button key={value} role="tab" type="button" aria-selected={tab === value}
                  onClick={() => { setTab(value); setPage(0); }}
                  className={`rounded px-3 py-1.5 text-sm ${tab === value ? 'bg-ink-600 text-fg' : 'text-fg-muted hover:text-fg'}`}>
                  {value === 'queue' ? 'Review queue' : 'My requests'}
                </button>
              ))}
            </div>
          )}
          <SelectInput aria-label="Filter by status" className="w-40" value={status}
            onChange={(e) => { setStatus(e.target.value as AccessRequestStatus | ''); setPage(0); }}>
            <option value="">All statuses</option>
            {(['PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'] as const).map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
          </SelectInput>
          {tab === 'queue' && (
            <TextInput aria-label="Search by resource" placeholder="Search by resource" className="w-56" value={text}
              onChange={(e) => { setText(e.target.value); setPage(0); }} />
          )}
        </div>
        <DataBoundary loading={list.loading} error={list.error} data={list.data} onRetry={list.reload}
          isEmpty={(result) => result.content.length === 0}
          empty={<EmptyState title={tab === 'queue' ? 'Nothing to review' : 'No requests yet'}
            description={tab === 'queue' ? 'Requests from your organization show up here.' : 'Submit a request to get started.'} />}>
          {(result) => (
            <>
              <Table>
                <thead className="border-b border-ink-700"><tr><th className="th">Resource</th>{tab === 'queue' && <th className="th">Requester</th>}<th className="th">Level</th><th className="th">Status</th><th className="th">Submitted</th></tr></thead>
                <tbody className="divide-y divide-ink-700">
                  {result.content.map((request) => (
                    <tr key={request.id} className="hover:bg-ink-850">
                      <td className="td"><button type="button" className="text-left font-medium hover:text-iris" onClick={() => setSelected(request.id)}>{request.resourceName}</button></td>
                      {tab === 'queue' && <td className="td">{request.requester.name}</td>}
                      <td className="td">{humanize(request.accessLevel)}</td>
                      <td className="td"><RequestStatus status={request.status} /></td>
                      <td className="td text-fg-muted">{formatRelative(request.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </Table>
              <Pagination page={result.page} totalPages={result.totalPages} totalElements={result.totalElements} onChange={setPage} />
            </>
          )}
        </DataBoundary>
      </Card>
      <NewRequestModal open={creating} onClose={() => setCreating(false)} onCreated={() => { setTab('mine'); setStatus(''); list.reload(); }} />
      <RequestDrawer id={selected} onClose={() => setSelected(null)} onChanged={list.reload} />
    </>
  );
}
