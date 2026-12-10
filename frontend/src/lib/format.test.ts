import { formatRelative, humanize, initials, isPasswordAcceptable, passwordChecks } from './format';

describe('format helpers', () => {
  it('humanizes enum values', () => {
    expect(humanize('PENDING_VERIFICATION')).toBe('Pending verification');
    expect(humanize('ACTIVE')).toBe('Active');
    expect(humanize('HR_MANAGER')).toBe('HR manager');
    expect(humanize('MFA_ENABLED')).toBe('MFA enabled');
    expect(humanize('SUPER_ADMIN')).toBe('Super admin');
  });

  it('builds initials from at most two words', () => {
    expect(initials('Ada Lovelace')).toBe('AL');
    expect(initials('Grace Brewster Hopper')).toBe('GB');
    expect(initials('')).toBe('');
  });

  it('describes relative times', () => {
    const now = new Date('2026-12-06T12:00:00Z');
    expect(formatRelative('2026-12-06T11:59:50Z', now)).toBe('just now');
    expect(formatRelative('2026-12-06T11:00:00Z', now)).toBe('1 hour ago');
    expect(formatRelative('2026-12-04T12:00:00Z', now)).toBe('2 days ago');
    expect(formatRelative(undefined, now)).toBe('Never');
    expect(formatRelative('not a date', now)).toBe('Unknown');
  });

  it('mirrors the backend password policy', () => {
    expect(isPasswordAcceptable('Tr0ub4dor&3xyz!')).toBe(true);
    expect(isPasswordAcceptable('short1!A')).toBe(false);
    expect(isPasswordAcceptable('alllowercase123!')).toBe(false);
    expect(isPasswordAcceptable('NoDigitsHere!!!!')).toBe(false);
    expect(isPasswordAcceptable('NoSymbolsHere1234')).toBe(false);
    expect(isPasswordAcceptable(`Aa1!${'x'.repeat(80)}`)).toBe(false);
    expect(passwordChecks('').every((check) => !check.met)).toBe(true);
  });
});
