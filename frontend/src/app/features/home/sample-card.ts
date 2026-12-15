import { MailMessage } from '../../core/api/mail-api';
import { CardRequirement, JobCardView } from '../applications/job-card/job-card-data';
import { SAMPLE_CARD, SAMPLE_RECEIPT_QUOTE } from './sample-applications';
import { NEEDS, NeedStatus } from './sample-resume';

const STATUS: Record<NeedStatus, CardRequirement['status']> = {
  Matched: 'direct',
  Partial: 'partial',
  Missing: 'not_shown',
};

const EXPORT_CONTROL = 'Eligible to access export-controlled information';

const REQUIREMENTS: CardRequirement[] = [
  ...NEEDS.map((need) => ({ id: need.id, ask: need.ask, status: STATUS[need.status], shows: need.read })),
  {
    id: 'export',
    ask: EXPORT_CONTROL,
    status: 'unconfirmed',
    shows: "The resume doesn't say. Vettyou asks you and leaves it out of the estimate until you answer.",
  },
];

const matched = NEEDS.filter((need) => need.status === 'Matched').length;
const partial = NEEDS.filter((need) => need.status === 'Partial').length;
const missing = NEEDS.filter((need) => need.status === 'Missing').length;
const credit = matched + partial / 2;

const FORMULA =
  `${matched} matched count 1 each. ${partial} partial count half. ${missing} missing. ` +
  `${credit} of ${NEEDS.length} requirements is ${Math.round((100 * credit) / NEEDS.length)}.`;

const CHECKS = [
  'Text can be read',
  'Your name comes first',
  'Email is on it',
  'Phone is on it',
  'Standard section headings, in order',
  'Every line reads back in order',
  'Fits on one page',
  'Every character prints',
].map((label) => ({ label, passed: true, detail: '' }));

const DUTIES = ['customers', 'integrations', 'field'];

const POSTING = [
  `# ${SAMPLE_CARD.title}`,
  '',
  'You will work on site with our plant teams, learn how the floor runs, and ship the software that helps it run better.',
  '',
  'What you will do:',
  ...NEEDS.filter((need) => DUTIES.includes(need.id)).map((need) => `- ${need.ask}`),
  '',
  'What we look for:',
  ...NEEDS.filter((need) => !DUTIES.includes(need.id)).map((need) => `- ${need.ask}`),
  `- ${EXPORT_CONTROL}`,
].join('\n');

const RECEIPT: MailMessage = {
  id: 'sample-receipt',
  sentAt: '2026-12-05T18:10:00Z',
  fromName: 'Talent team',
  fromAddress: '',
  subject: 'We received your application',
  snippet: 'Thanks for applying. The hiring team reviews every application and will reach out if there is a fit.',
  quote: SAMPLE_RECEIPT_QUOTE,
  folder: 'INBOX',
  section: 'received',
  category: 'applied',
  reviewState: 'accepted',
  proposedApplicationId: SAMPLE_CARD.id,
  proposedTitle: SAMPLE_CARD.title,
  proposedCompany: SAMPLE_CARD.company,
};

/** The landing page's job card: the hero's sample job, sent and received, waiting on a reply. */
export const SAMPLE_CARD_VIEW: JobCardView = {
  application: SAMPLE_CARD,
  mail: { confirmed: [RECEIPT], waiting: [] },
  resume: {
    id: 'sample-resume-1',
    version: 1,
    createdAt: '2026-12-04T17:00:00Z',
    total: SAMPLE_CARD.estimate,
    sent: true,
    formula: FORMULA,
    requirements: REQUIREMENTS,
    checks: CHECKS,
    plainText: '',
    pages: 1,
    versions: [
      { id: 'sample-resume-1', version: 1, createdAt: '2026-12-04T17:00:00Z', total: SAMPLE_CARD.estimate, sent: true },
    ],
  },
  posting: { body: POSTING, sourceUrl: '' },
};
