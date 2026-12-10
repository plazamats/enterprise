import { Check, Circle } from 'lucide-react';
import { passwordChecks } from '../lib/format';

export function PasswordChecklist({ password }: { password: string }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-1 text-xs" aria-label="Password requirements">
      {passwordChecks(password).map((check) => (
        <li key={check.label} className={`flex items-center gap-1.5 ${check.met ? 'text-ok' : 'text-fg-muted'}`}>
          {check.met ? <Check className="h-3 w-3" aria-hidden /> : <Circle className="h-3 w-3" aria-hidden />}
          <span>{check.label}</span>
          <span className="sr-only">{check.met ? 'met' : 'not met'}</span>
        </li>
      ))}
    </ul>
  );
}
