import { ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';


function Lattice() {
  const lit = new Set(['1-1', '2-2', '3-1', '4-3', '5-2', '6-4', '2-5', '4-6', '7-5', '1-7', '5-7', '3-4']);
  const cells = [];
  for (let x = 0; x < 9; x++) {
    for (let y = 0; y < 9; y++) {
      const on = lit.has(`${x}-${y}`);
      cells.push(
        <rect key={`${x}-${y}`} x={x * 34 + 4} y={y * 34 + 4} width={26} height={26} rx={6}
          fill={on ? '#7c7fff' : '#191c24'} opacity={on ? 0.9 : 1} />,
      );
    }
  }
  return (
    <svg viewBox="0 0 310 310" className="w-full max-w-sm" role="img" aria-label="Grid of permissions with a few granted">
      {cells}
    </svg>
  );
}

export function AuthShell({ title, subtitle, children, footer }: {
  title: string; subtitle?: string; children: ReactNode; footer?: ReactNode;
}) {
  return (
    <div className="grid min-h-screen lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
      <aside className="relative hidden flex-col justify-between overflow-hidden border-r border-ink-700 bg-ink-900 p-12 lg:flex">
        <div className="flex items-center gap-2.5 text-base font-semibold">
          <ShieldCheck className="h-6 w-6 text-iris" aria-hidden />
          Enterprise IAM
        </div>
        <div>
          <Lattice />
          <p className="mt-10 max-w-sm text-2xl font-semibold leading-snug tracking-tight">
            Every permission granted on purpose, and every grant on the record.
          </p>
          <p className="mt-3 max-w-sm text-sm text-fg-muted">
            Roles, tenants, sessions and audit trail for your whole organization in one place.
          </p>
        </div>
        <p className="text-xs text-fg-faint">Access is checked on the server for every request.</p>
      </aside>
      <main className="flex items-center justify-center px-6 py-12">
        <div className="w-full max-w-sm">
          <div className="mb-8 flex items-center gap-2.5 text-base font-semibold lg:hidden">
            <ShieldCheck className="h-6 w-6 text-iris" aria-hidden />
            Enterprise IAM
          </div>
          <h1 className="text-2xl">{title}</h1>
          {subtitle && <p className="mt-2 text-sm text-fg-muted">{subtitle}</p>}
          <div className="mt-8">{children}</div>
          {footer && <div className="mt-6 text-sm text-fg-muted">{footer}</div>}
        </div>
      </main>
    </div>
  );
}
