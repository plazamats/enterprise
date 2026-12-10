import { Building2, ClipboardCheck, Lock, UserCheck, Users } from 'lucide-react';
import type { ComponentType } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { accessRequestApi, dashboardApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { Badge, Button, Card, DataBoundary, EmptyState, PageHeader } from '../components/ui';
import { useAsync } from '../hooks';
import { formatRelative, humanize } from '../lib/format';
import { P } from '../lib/permissions';

function Stat({ label, value, icon: Icon, tone = 'text-iris', to }: {
  label: string; value: number; icon: ComponentType<{ className?: string }>; tone?: string; to?: string;
}) {
  const body = (
    <div className="flex items-center gap-4 rounded-card border border-ink-700 bg-ink-900 p-4 transition-colors hover:border-ink-600">
      <span className={`flex h-10 w-10 items-center justify-center rounded-lg bg-ink-800 ${tone}`}><Icon className="h-5 w-5" aria-hidden /></span>
      <div>
        <p className="text-2xl font-semibold tabular-nums">{value.toLocaleString()}</p>
        <p className="text-xs text-fg-muted">{label}</p>
      </div>
    </div>
  );
  return to ? <Link to={to}>{body}</Link> : body;
}

function AdminDashboard() {
  const { can } = useAuth();
  const overview = useAsync(() => dashboardApi.overview(), []);
  return (
    <>
      <PageHeader title="Dashboard"
        description={overview.data?.scope === 'PLATFORM' ? 'Activity across every organization on the platform.' : 'Activity in your organization.'} />
      <DataBoundary loading={overview.loading} error={overview.error} data={overview.data} onRetry={overview.reload}
        isEmpty={() => false} empty={null} rows={6}>
        {(data) => (
          <div className="space-y-6">
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
              <Stat label="Total users" value={data.totalUsers} icon={Users} to={can(P.USER_READ) ? '/users' : undefined} />
              <Stat label="Active users" value={data.activeUsers} icon={UserCheck} tone="text-ok" />
              <Stat label="Locked accounts" value={data.lockedAccounts} icon={Lock} tone="text-warn" />
              <Stat label="Organizations" value={data.totalOrganizations} icon={Building2}
                to={can(P.ORGANIZATION_READ) ? '/organizations' : undefined} />
              <Stat label="Pending requests" value={data.pendingAccessRequests} icon={ClipboardCheck} tone="text-warn" to="/access-requests" />
            </div>

            <div className="grid gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
              <Card title="Sign-in activity" description="Successful and failed sign-ins over the last 14 days">
                <div className="h-72" role="img" aria-label="Bar chart of successful and failed sign-ins per day">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={data.loginActivity} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                      <CartesianGrid stroke="#252936" vertical={false} />
                      <XAxis dataKey="date" tick={{ fill: '#8d93a6', fontSize: 11 }} tickFormatter={(d: string) => d.slice(5)}
                        axisLine={{ stroke: '#252936' }} tickLine={false} />
                      <YAxis allowDecimals={false} tick={{ fill: '#8d93a6', fontSize: 11 }} axisLine={false} tickLine={false} />
                      <Tooltip cursor={{ fill: '#191c24' }} contentStyle={{ background: '#191c24', border: '1px solid #333847', borderRadius: 8, color: '#e5e7ee' }} />
                      <Legend wrapperStyle={{ fontSize: 12, color: '#8d93a6' }} />
                      <Bar dataKey="successful" name="Successful" fill="#7c7fff" radius={[3, 3, 0, 0]} />
                      <Bar dataKey="failed" name="Failed" fill="#f0616d" radius={[3, 3, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              </Card>

              <Card title="Recent security events" padded={false}
                action={data.canViewSecurityEvents ? <Link to="/audit-logs" className="text-xs text-iris hover:underline">View all</Link> : undefined}>
                {!data.canViewSecurityEvents ? (
                  <EmptyState title="Not available" description="Security events are visible to people with audit access." />
                ) : data.recentSecurityEvents.length === 0 ? (
                  <EmptyState title="Nothing to report" description="Failed sign-ins, lockouts and role changes will show up here." />
                ) : (
                  <ul className="divide-y divide-ink-700">
                    {data.recentSecurityEvents.map((event) => (
                      <li key={event.id} className="flex items-start justify-between gap-3 px-5 py-3">
                        <div className="min-w-0">
                          <p className="truncate text-sm font-medium">{humanize(event.action)}</p>
                          <p className="truncate text-xs text-fg-muted">{event.actorEmail ?? 'Unknown actor'}</p>
                        </div>
                        <div className="shrink-0 text-right">
                          <Badge tone={event.outcome === 'FAILURE' ? 'bad' : 'ok'}>{event.outcome === 'FAILURE' ? 'Failed' : 'Done'}</Badge>
                          <p className="mt-1 text-xs text-fg-faint">{formatRelative(event.createdAt)}</p>
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </Card>
            </div>
          </div>
        )}
      </DataBoundary>
    </>
  );
}

function EmployeeHome() {
  const { me, can } = useAuth();
  const mine = useAsync(() => accessRequestApi.mine('', 0, 5), []);
  return (
    <>
      <PageHeader title={`Welcome, ${me?.user.firstName ?? ''}`} description={`You are signed in to ${me?.organization.name ?? 'your organization'}.`}
        action={can(P.ACCESS_REQUEST_CREATE) ? <Link to="/access-requests"><Button variant="primary">Request access</Button></Link> : undefined} />
      <Card title="Your latest access requests" padded={false}>
        <DataBoundary loading={mine.loading} error={mine.error} data={mine.data} onRetry={mine.reload}
          isEmpty={(page) => page.content.length === 0}
          empty={<EmptyState title="No requests yet" description="Ask for access to a restricted resource and track the decision here." />}>
          {(page) => (
            <ul className="divide-y divide-ink-700">
              {page.content.map((request) => (
                <li key={request.id} className="flex items-center justify-between px-5 py-3">
                  <div>
                    <p className="font-medium">{request.resourceName}</p>
                    <p className="text-xs text-fg-muted">{humanize(request.accessLevel)} access, {formatRelative(request.createdAt)}</p>
                  </div>
                  <Badge tone={request.status === 'APPROVED' ? 'ok' : request.status === 'REJECTED' ? 'bad' : request.status === 'PENDING' ? 'warn' : 'neutral'}>
                    {humanize(request.status)}
                  </Badge>
                </li>
              ))}
            </ul>
          )}
        </DataBoundary>
      </Card>
    </>
  );
}

export function DashboardPage() {
  const { can } = useAuth();
  return can(P.DASHBOARD_READ) ? <AdminDashboard /> : <EmployeeHome />;
}
