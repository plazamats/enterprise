export function formatDateTime(value?: string | null): string {
  if (!value) {
    return 'Never';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return 'Unknown';
  }
  return date.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
}

export function formatRelative(value?: string | null, now: Date = new Date()): string {
  if (!value) {
    return 'Never';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return 'Unknown';
  }
  const seconds = Math.round((now.getTime() - date.getTime()) / 1000);
  if (seconds < 45) {
    return 'just now';
  }
  const units: [number, string][] = [[60, 'minute'], [3600, 'hour'], [86400, 'day'], [2592000, 'month']];
  let amount = Math.round(seconds / 60);
  let label = 'minute';
  for (const [size, name] of units) {
    if (seconds >= size) {
      amount = Math.round(seconds / size);
      label = name;
    }
  }
  if (seconds >= 31536000) {
    amount = Math.round(seconds / 31536000);
    label = 'year';
  }
  return `${amount} ${label}${amount === 1 ? '' : 's'} ago`;
}

const ACRONYMS = new Set(['hr', 'mfa', 'ip', 'id', 'api', 'oauth']);

export function humanize(value: string): string {
  const words = value.toLowerCase().split('_').filter(Boolean)
    .map((word) => (ACRONYMS.has(word) ? word.toUpperCase() : word));
  const text = words.join(' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function initials(fullName: string): string {
  return fullName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('');
}

export interface PasswordCheck {
  label: string;
  met: boolean;
}

export function passwordChecks(password: string): PasswordCheck[] {
  const bytes = new TextEncoder().encode(password).length;
  return [
    { label: 'At least 12 characters', met: [...password].length >= 12 },
    { label: 'At most 72 bytes', met: bytes > 0 && bytes <= 72 },
    { label: 'An uppercase letter', met: /\p{Lu}/u.test(password) },
    { label: 'A lowercase letter', met: /\p{Ll}/u.test(password) },
    { label: 'A digit', met: /\d/.test(password) },
    { label: 'A symbol', met: /[^\p{L}\p{N}\s]/u.test(password) },
  ];
}

export function isPasswordAcceptable(password: string): boolean {
  return passwordChecks(password).every((check) => check.met);
}
