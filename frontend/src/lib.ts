import { useEffect } from 'react';

const pad = (n: number) => String(n).padStart(2, '0');

/** 'YYYY-MM-DD' -> localized date, built from parts so the day never shifts with the timezone. */
export function formatDate(value: string | null): string {
  if (!value) return '—';
  const [y, m, d] = value.split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString(undefined, { dateStyle: 'medium' });
}

export function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
}

/** ISO instant -> value for <input type="datetime-local"> in the viewer's timezone. */
export function toLocalInput(iso: string): string {
  const d = new Date(iso);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** <input type="datetime-local"> value -> ISO instant (UTC) for the API. */
export function fromLocalInput(value: string): string {
  return new Date(value).toISOString();
}

export function formatSalary(min: number | null, max: number | null): string {
  const fmt = (n: number) => n.toLocaleString();
  if (min != null && max != null) return `${fmt(min)} – ${fmt(max)}`;
  if (min != null) return `from ${fmt(min)}`;
  if (max != null) return `up to ${fmt(max)}`;
  return '—';
}

export function statusLabel(status: string): string {
  return status.charAt(0) + status.slice(1).toLowerCase();
}

export function useDocumentTitle(title: string): void {
  useEffect(() => {
    document.title = `${title} · JobTrack`;
  }, [title]);
}
