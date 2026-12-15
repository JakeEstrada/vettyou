import { ApplicationStatus, statusLabel } from '../../core/api/applications-api';

export type StatusTone = 'forward' | 'rejected' | 'waiting' | 'other';

export const FORWARD: ApplicationStatus[] = ['moving_forward', 'interview', 'offer'];

export const WAITING: ApplicationStatus[] = ['applied', 'no_reply'];

/** Status comes from confirmed email, so a board column is only a view. Nothing is dragged between them. */
export const BOARD: { id: string; label: string; statuses: ApplicationStatus[] }[] = [
  { id: 'draft', label: 'Not sent yet', statuses: ['draft'] },
  { id: 'sent', label: 'Applications', statuses: ['applied', 'no_reply'] },
  { id: 'forward', label: 'Moving forward', statuses: ['moving_forward', 'interview', 'offer'] },
  { id: 'rejected', label: 'Rejections', statuses: ['rejected'] },
  { id: 'withdrawn', label: 'Withdrawn', statuses: ['withdrawn'] },
];

/** Statuses only a reply from the employer can set. */
export const REPLIES: ApplicationStatus[] = [...FORWARD, 'rejected'];

export function toneOf(status: ApplicationStatus): StatusTone {
  if (FORWARD.includes(status)) {
    return 'forward';
  }
  if (status === 'rejected') {
    return 'rejected';
  }
  return WAITING.includes(status) ? 'waiting' : 'other';
}

export function labelOf(status: ApplicationStatus): string {
  return status === 'draft' ? 'Not sent yet' : statusLabel(status);
}
