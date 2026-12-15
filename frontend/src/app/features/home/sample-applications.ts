import { ApplicationEvent, ApplicationStatus, JobApplication } from '../../core/api/applications-api';
import { SAMPLE_SCORE } from './sample-resume';

function sent(
  id: string,
  title: string,
  company: string,
  status: ApplicationStatus,
  estimate: number,
  day: string,
  extra: Partial<JobApplication> = {},
): JobApplication {
  const at = `2026-${day}T17:00:00Z`;
  return {
    id,
    postingId: null,
    title,
    company,
    location: '',
    pay: '',
    status,
    appliedAt: at,
    notes: '',
    createdAt: at,
    estimate,
    sentResumeVersion: 1,
    coverLetterId: null,
    snappedAt: at,
    events: [],
    ...extra,
  };
}

function update(id: string, status: ApplicationStatus, day: string, note = ''): ApplicationEvent {
  return { id, status, note, createdAt: `2026-${day}T17:00:00Z` };
}

/** The receipt email's quote; confirming that email set the applied status. */
export const SAMPLE_RECEIPT_QUOTE = 'We received your application for Forward Deployed Engineer.';

export const SAMPLE_CARD: JobApplication = sent(
  'sample-forward',
  'Forward Deployed Engineer',
  'Manufacturing company',
  'applied',
  SAMPLE_SCORE,
  '12-05',
  {
    location: 'On-site',
    createdAt: '2026-12-03T17:00:00Z',
    notes:
      'Ask how many days a week are on site with the plant team. Lead with the ERP that replaced whiteboard scheduling, then the time clock that kept working offline.',
    events: [update('f1', 'draft', '12-03'), update('f2', 'applied', '12-05', SAMPLE_RECEIPT_QUOTE)],
  },
);

export const SAMPLE_APPLICATIONS: JobApplication[] = [
  sent('sample-insurance', 'Software Engineer', 'Insurance company', 'rejected', 55, '10-07'),
  sent('sample-consultant', 'Technical Consultant', 'ERP partner firm', 'offer', 86, '10-09'),
  sent('sample-backend', 'Backend Engineer', 'Payments company', 'rejected', 58, '10-14'),
  sent('sample-integration', 'Integration Engineer', 'Healthcare software company', 'rejected', 66, '10-16'),
  sent('sample-founding', 'Founding Engineer', 'Seed-stage startup', 'moving_forward', 69, '10-21'),
  sent('sample-customer', 'Customer Engineer', 'Developer tools company', 'no_reply', 71, '10-23'),
  sent('sample-architect', 'Solutions Architect', 'Supply chain software company', 'interview', 78, '10-28'),
  sent('sample-support', 'Support Engineer', 'Accounting software company', 'no_reply', 67, '11-02'),
  sent('sample-embedded', 'Embedded Software Engineer', 'Medical device maker', 'rejected', 63, '11-04'),
  sent('sample-systems', 'Software Engineer, Manufacturing Systems', 'Industrial equipment maker', 'moving_forward', 83, '11-06'),
  sent('sample-data', 'Data Engineer', 'Retail analytics company', 'rejected', 52, '11-10'),
  sent('sample-frontend', 'Frontend Engineer', 'Media company', 'rejected', 49, '11-12'),
  sent('sample-solutions', 'Solutions Engineer', 'Logistics software company', 'interview', 84, '11-18', {
    location: 'Remote',
    sentResumeVersion: 2,
  }),
  sent('sample-account', 'Technical Account Engineer', 'Fleet telematics company', 'rejected', 75, '11-20'),
  sent('sample-fullstack', 'Full-Stack Engineer', 'Construction software startup', 'moving_forward', 81, '11-25'),
  sent('sample-implementation', 'Implementation Engineer', 'Field-service software company', 'no_reply', 79, '11-30'),
  sent('sample-platform', 'Platform Engineer', 'Cloud infrastructure company', 'rejected', 80, '12-01'),
  sent('sample-field', 'Field Applications Engineer', 'Robotics startup', 'applied', 77, '12-03'),
  SAMPLE_CARD,
  sent('sample-tools', 'Software Engineer, Internal Tools', 'Furniture manufacturer', 'applied', 74, '12-08'),
  sent('sample-erp', 'ERP Developer', 'Cabinet manufacturer', 'applied', 82, '12-10'),
  sent('sample-product', 'Product Engineer', 'Scheduling software startup', 'applied', 70, '12-11'),
];
