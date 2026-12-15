import { ApplicationStatus, JobApplication } from '../../core/api/applications-api';

export function application(
  id: string,
  title: string,
  company: string,
  status: ApplicationStatus,
  estimate: number | null,
  appliedAt: string | null,
): JobApplication {
  return {
    id,
    postingId: null,
    title,
    company,
    location: '',
    pay: '',
    status,
    appliedAt,
    notes: '',
    createdAt: appliedAt ?? '2026-11-20T16:00:00Z',
    estimate,
    sentResumeVersion: estimate === null ? null : 1,
    coverLetterId: null,
    snappedAt: estimate === null ? null : appliedAt,
    events: [],
  };
}

/** Visible text with a space between elements, which the compiled templates leave out. */
export function words(node: Node | null | undefined): string {
  if (!node) {
    return '';
  }
  const parts: string[] = [];
  const walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    parts.push(walker.currentNode.textContent ?? '');
  }
  return parts.join(' ').replace(/\s+/g, ' ').trim();
}

/** A nurse, a welder, and a teacher across three weeks; the middle week is empty. */
export const MIXED: JobApplication[] = [
  application('t1', 'Science Teacher', 'School district', 'applied', 70, '2026-11-18T16:00:00Z'),
  application('d1', 'ICU Nurse', 'Teaching hospital', 'draft', null, null),
  application('n1', 'Charge Nurse', 'Regional hospital', 'moving_forward', 77, '2026-11-03T16:00:00Z'),
  application('x1', 'Welding Inspector', 'Shipyard', 'withdrawn', null, '2026-11-19T16:00:00Z'),
  application('w1', 'Pipe Welder', 'Fabrication contractor', 'rejected', 61, '2026-11-05T16:00:00Z'),
];
