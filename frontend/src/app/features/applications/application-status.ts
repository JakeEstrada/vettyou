import { ApplicationStatus, statusLabel } from '../../core/api/applications-api';

export type StatusTone = 'forward' | 'rejected' | 'waiting' | 'other';

export const FORWARD: ApplicationStatus[] = ['moving_forward', 'interview', 'offer'];

export const WAITING: ApplicationStatus[] = ['applied', 'no_reply'];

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
