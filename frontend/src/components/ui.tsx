import { AlertTriangle, ChevronLeft, ChevronRight, Inbox, Loader2, X } from 'lucide-react';
import {
  forwardRef, useEffect, useId, useRef, useState,
  type ButtonHTMLAttributes, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes,
  type TextareaHTMLAttributes,
} from 'react';

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger';

const variantClasses: Record<Variant, string> = {
  primary: 'bg-iris text-ink-950 hover:bg-white',
  secondary: 'border border-ink-600 bg-ink-800 text-fg hover:bg-ink-700',
  ghost: 'text-fg-muted hover:bg-ink-800 hover:text-fg',
  danger: 'border border-bad/40 bg-bad/10 text-bad hover:bg-bad/20',
};

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant;
  size?: 'sm' | 'md';
  loading?: boolean;
}

export function Button({ variant = 'secondary', size = 'md', loading, disabled, className = '', children, ...rest }: ButtonProps) {
  const sizing = size === 'sm' ? 'px-2.5 py-1.5 text-xs' : 'px-3.5 py-2 text-sm';
  return (
    <button
      type="button"
      disabled={disabled || loading}
      className={`inline-flex items-center justify-center gap-2 rounded-field font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${sizing} ${variantClasses[variant]} ${className}`}
      {...rest}
    >
      {loading && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
      {children}
    </button>
  );
}

interface FieldProps {
  label: string;
  htmlFor?: string;
  hint?: string;
  error?: string;
  children: ReactNode;
}

export function Field({ label, htmlFor, hint, error, children }: FieldProps) {
  return (
    <div className="space-y-1.5">
      <label htmlFor={htmlFor} className="block text-xs font-medium text-fg-muted">{label}</label>
      {children}
      {hint && !error && <p className="text-xs text-fg-faint">{hint}</p>}
      {error && <p role="alert" className="text-xs text-bad">{error}</p>}
    </div>
  );
}

export const TextInput = forwardRef<HTMLInputElement, InputHTMLAttributes<HTMLInputElement>>(
  function TextInput({ className = '', ...rest }, ref) {
    return <input ref={ref} className={`field-input ${className}`} {...rest} />;
  },
);

export function SelectInput({ className = '', children, ...rest }: SelectHTMLAttributes<HTMLSelectElement>) {
  return <select className={`field-input pr-8 ${className}`} {...rest}>{children}</select>;
}

export function TextArea({ className = '', ...rest }: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea className={`field-input min-h-[88px] resize-y ${className}`} {...rest} />;
}

export function Checkbox({ label, description, checked, disabled, onChange }: {
  label: string; description?: string; checked: boolean; disabled?: boolean; onChange: (checked: boolean) => void;
}) {
  const id = useId();
  return (
    <div className="flex items-start gap-3">
      <input
        id={id}
        type="checkbox"
        checked={checked}
        disabled={disabled}
        onChange={(event) => onChange(event.target.checked)}
        className="mt-0.5 h-4 w-4 rounded border-ink-600 bg-ink-900 accent-iris disabled:opacity-40"
      />
      <label htmlFor={id} className={`text-sm ${disabled ? 'text-fg-faint' : ''}`}>
        {label}
        {description && <span className="block text-xs text-fg-muted">{description}</span>}
      </label>
    </div>
  );
}

export function Toggle({ label, description, checked, disabled, onChange }: {
  label: string; description?: string; checked: boolean; disabled?: boolean; onChange: (checked: boolean) => void;
}) {
  return (
    <div className="flex items-start justify-between gap-4">
      <div>
        <p className="text-sm font-medium">{label}</p>
        {description && <p className="text-xs text-fg-muted">{description}</p>}
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={label}
        disabled={disabled}
        onClick={() => onChange(!checked)}
        className={`relative h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-50 ${checked ? 'bg-iris' : 'bg-ink-600'}`}
      >
        <span className={`absolute left-0.5 top-0.5 h-5 w-5 rounded-full bg-white transition-transform ${checked ? 'translate-x-5' : ''}`} />
      </button>
    </div>
  );
}

type Tone = 'neutral' | 'ok' | 'warn' | 'bad' | 'iris';
const toneClasses: Record<Tone, string> = {
  neutral: 'bg-ink-700 text-fg-muted',
  ok: 'bg-ok/15 text-ok',
  warn: 'bg-warn/15 text-warn',
  bad: 'bg-bad/15 text-bad',
  iris: 'bg-iris/15 text-iris',
};

export function Badge({ tone = 'neutral', children }: { tone?: Tone; children: ReactNode }) {
  return <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium ${toneClasses[tone]}`}>{children}</span>;
}

export function Card({ title, description, action, children, className = '', padded = true }: {
  title?: string; description?: string; action?: ReactNode; children: ReactNode; className?: string; padded?: boolean;
}) {
  return (
    <section className={`rounded-card border border-ink-700 bg-ink-900 ${className}`}>
      {(title || action) && (
        <header className="flex items-start justify-between gap-4 border-b border-ink-700 px-5 py-4">
          <div>
            {title && <h2 className="text-sm">{title}</h2>}
            {description && <p className="mt-0.5 text-xs text-fg-muted">{description}</p>}
          </div>
          {action}
        </header>
      )}
      <div className={padded ? 'p-5' : ''}>{children}</div>
    </section>
  );
}

export function PageHeader({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
      <div>
        <h1 className="text-xl">{title}</h1>
        {description && <p className="mt-1 max-w-2xl text-sm text-fg-muted">{description}</p>}
      </div>
      {action}
    </div>
  );
}

export function Spinner({ label = 'Loading' }: { label?: string }) {
  return (
    <div role="status" className="flex items-center justify-center gap-2 py-12 text-fg-muted">
      <Loader2 className="h-5 w-5 animate-spin" aria-hidden />
      <span>{label}</span>
    </div>
  );
}

export function SkeletonRows({ rows = 5 }: { rows?: number }) {
  return (
    <div role="status" aria-label="Loading" className="divide-y divide-ink-700">
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex items-center gap-4 px-4 py-3.5">
          <div className="h-8 w-8 animate-pulse rounded-full bg-ink-700" />
          <div className="h-3 flex-1 animate-pulse rounded bg-ink-700" />
          <div className="h-3 w-24 animate-pulse rounded bg-ink-700" />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return (
    <div className="flex flex-col items-center px-6 py-12 text-center">
      <Inbox className="mb-3 h-8 w-8 text-fg-faint" aria-hidden />
      <p className="font-medium">{title}</p>
      {description && <p className="mt-1 max-w-sm text-sm text-fg-muted">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-center px-6 py-12 text-center">
      <AlertTriangle className="mb-3 h-8 w-8 text-bad" aria-hidden />
      <p className="font-medium">Could not load this data</p>
      <p className="mt-1 max-w-sm text-sm text-fg-muted">{message}</p>
      {onRetry && <Button className="mt-4" onClick={onRetry}>Try again</Button>}
    </div>
  );
}

export function InlineAlert({ tone = 'bad', children }: { tone?: 'bad' | 'warn' | 'ok' | 'info'; children: ReactNode }) {
  const classes = {
    bad: 'border-bad/40 bg-bad/10 text-bad',
    warn: 'border-warn/40 bg-warn/10 text-warn',
    ok: 'border-ok/40 bg-ok/10 text-ok',
    info: 'border-iris/40 bg-iris/10 text-iris',
  };
  return <div role={tone === 'bad' ? 'alert' : 'status'} className={`rounded-field border px-3 py-2 text-sm ${classes[tone]}`}>{children}</div>;
}

export function Modal({ open, title, onClose, children, footer, wide, side }: {
  open: boolean; title: string; onClose: () => void; children: ReactNode; footer?: ReactNode; wide?: boolean; side?: boolean;
}) {
  const panel = useRef<HTMLDivElement>(null);
  const titleId = useId();

  useEffect(() => {
    if (!open) {
      return undefined;
    }
    const previous = document.activeElement as HTMLElement | null;
    panel.current?.focus();
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      previous?.focus();
    };
  }, [open, onClose]);

  if (!open) {
    return null;
  }
  const placement = side ? 'justify-end' : 'items-center justify-center p-4';
  const size = side ? 'h-full w-full max-w-xl rounded-none border-l' : `max-h-[90vh] w-full rounded-card border ${wide ? 'max-w-2xl' : 'max-w-md'}`;
  return (
    <div className={`fixed inset-0 z-50 flex bg-black/60 ${placement}`} onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <div ref={panel} tabIndex={-1} role="dialog" aria-modal="true" aria-labelledby={titleId}
        className={`flex flex-col border-ink-600 bg-ink-850 ${size}`}>
        <header className="flex items-center justify-between border-b border-ink-700 px-5 py-4">
          <h2 id={titleId} className="text-base">{title}</h2>
          <button type="button" onClick={onClose} aria-label="Close" className="rounded p-1 text-fg-muted hover:bg-ink-700 hover:text-fg">
            <X className="h-4 w-4" />
          </button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">{children}</div>
        {footer && <footer className="flex justify-end gap-2 border-t border-ink-700 px-5 py-3">{footer}</footer>}
      </div>
    </div>
  );
}

export function ConfirmDialog({ open, title, message, confirmLabel, danger, onConfirm, onClose }: {
  open: boolean; title: string; message: ReactNode; confirmLabel: string; danger?: boolean;
  onConfirm: () => Promise<void>; onClose: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const run = async () => {
    setBusy(true);
    try {
      await onConfirm();
      onClose();
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal open={open} title={title} onClose={onClose}
      footer={<>
        <Button onClick={onClose} disabled={busy}>Cancel</Button>
        <Button variant={danger ? 'danger' : 'primary'} loading={busy} onClick={run}>{confirmLabel}</Button>
      </>}>
      <p className="text-sm text-fg-muted">{message}</p>
    </Modal>
  );
}

export function Pagination({ page, totalPages, totalElements, onChange }: {
  page: number; totalPages: number; totalElements: number; onChange: (page: number) => void;
}) {
  if (totalPages <= 1) {
    return totalElements > 0 ? <p className="px-4 py-3 text-xs text-fg-muted">{totalElements} total</p> : null;
  }
  return (
    <nav aria-label="Pagination" className="flex items-center justify-between border-t border-ink-700 px-4 py-3">
      <p className="text-xs text-fg-muted">Page {page + 1} of {totalPages} ({totalElements} total)</p>
      <div className="flex gap-1">
        <Button size="sm" variant="ghost" aria-label="Previous page" disabled={page === 0} onClick={() => onChange(page - 1)}>
          <ChevronLeft className="h-4 w-4" />
        </Button>
        <Button size="sm" variant="ghost" aria-label="Next page" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
          <ChevronRight className="h-4 w-4" />
        </Button>
      </div>
    </nav>
  );
}

export function Table({ children }: { children: ReactNode }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[640px] border-collapse text-sm">{children}</table>
    </div>
  );
}

export function Avatar({ name }: { name: string }) {
  const letters = name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join('');
  return (
    <span aria-hidden className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-iris-soft text-xs font-semibold text-iris">
      {letters}
    </span>
  );
}

export function DataBoundary<T>({ loading, error, data, onRetry, isEmpty, empty, children, rows }: {
  loading: boolean; error: Error | null; data: T | undefined; onRetry: () => void;
  isEmpty: (data: T) => boolean; empty: ReactNode; children: (data: T) => ReactNode; rows?: number;
}) {
  if (error && data === undefined) {
    return <ErrorState message={error.message} onRetry={onRetry} />;
  }
  if (data === undefined) {
    return loading ? <SkeletonRows rows={rows} /> : null;
  }
  if (isEmpty(data)) {
    return <>{empty}</>;
  }
  return <div className={loading ? 'opacity-60 transition-opacity' : ''}>{children(data)}</div>;
}
