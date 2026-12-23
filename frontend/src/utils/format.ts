import type { ClaimStatus, PolicyStatus, RiskLevel } from '../api/types';

const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const inrShort = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
});

export function formatMoney(value: number | string | null | undefined): string {
  if (value === null || value === undefined) return '-';
  const num = typeof value === 'string' ? Number(value) : value;
  return Number.isFinite(num) ? inr.format(num) : '-';
}

export function formatMoneyShort(value: number | null | undefined): string {
  if (value === null || value === undefined) return '-';
  return inrShort.format(value);
}

export function formatNumber(value: number | null | undefined, digits = 0): string {
  if (value === null || value === undefined) return '-';
  return value.toLocaleString('en-IN', { maximumFractionDigits: digits, minimumFractionDigits: digits });
}

export function formatPercent(value: number | null | undefined, digits = 2): string {
  if (value === null || value === undefined) return '-';
  return `${Number(value).toFixed(digits)}%`;
}

export function formatFactor(value: number | null | undefined): string {
  if (value === null || value === undefined) return '-';
  return Number(value).toFixed(2);
}

export function formatDate(value: string | null | undefined): string {
  if (!value) return '-';
  const date = new Date(value.length <= 10 ? `${value}T00:00:00` : value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '-';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function monthLabel(month: string): string {
  // month is yyyy-MM
  const [year, m] = month.split('-').map(Number);
  if (!year || !m) return month;
  return new Date(year, m - 1, 1).toLocaleDateString('en-IN', { month: 'short', year: '2-digit' });
}

const ACRONYMS: Record<string, string> = { UPI: 'UPI' };

export function titleCase(value: string): string {
  return value
    .toLowerCase()
    .split('_')
    .map((part) => ACRONYMS[part.toUpperCase()] ?? part.charAt(0).toUpperCase() + part.slice(1))
    .join(' ');
}

export function ageFromDateOfBirth(dateOfBirth: string | undefined | null, onDate = new Date()): number | null {
  if (!dateOfBirth) return null;
  const dob = new Date(`${dateOfBirth}T00:00:00`);
  if (Number.isNaN(dob.getTime())) return null;
  let age = onDate.getFullYear() - dob.getFullYear();
  const monthDiff = onDate.getMonth() - dob.getMonth();
  if (monthDiff < 0 || (monthDiff === 0 && onDate.getDate() < dob.getDate())) {
    age -= 1;
  }
  return age;
}

export function todayIso(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

export const POLICY_STATUSES: PolicyStatus[] = ['ACTIVE', 'LAPSED', 'CANCELLED', 'EXPIRED'];
export const CLAIM_STATUSES: ClaimStatus[] = ['SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'SETTLED'];
export const RISK_LEVELS: RiskLevel[] = ['LOW', 'MEDIUM', 'HIGH'];

/** Statuses a policy can move to from its current status (mirrors PolicyStatus on the backend). */
export function allowedPolicyStatuses(current: PolicyStatus): PolicyStatus[] {
  if (current === 'ACTIVE') return ['LAPSED', 'CANCELLED', 'EXPIRED'];
  if (current === 'LAPSED') return ['ACTIVE', 'CANCELLED', 'EXPIRED'];
  return [];
}
