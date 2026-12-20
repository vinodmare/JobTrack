import type { ApplicationStatus } from '../api/types';
import { statusLabel } from '../lib';

export function StatusBadge({ status }: { status: ApplicationStatus }) {
  return <span className={`badge badge-${status.toLowerCase()}`}>{statusLabel(status)}</span>;
}
