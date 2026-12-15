export type NeedStatus = 'Matched' | 'Partial' | 'Missing';

export type Need = { id: string; ask: string; status: NeedStatus; read: string };

export type Seg = { text: string; need?: string; strong?: boolean; link?: boolean };

export type Role = { title: string; dates: string; lines: Seg[][] };

export type Entry = {
  title?: string;
  org?: string;
  link?: boolean;
  dates?: string;
  meta?: string;
  lines: Seg[][];
  roles?: Role[];
};

const t = (text: string, style: Partial<Seg> = {}): Seg => ({ text, ...style });
const h = (text: string, need: string, style: Partial<Seg> = {}): Seg => ({ text, need, ...style });
const plain = (text: string): Seg[] => [t(text)];
const hit = (text: string, need: string): Seg[] => [h(text, need)];

export const kindOf = (status: NeedStatus | undefined): string =>
  status === 'Matched' ? 'ok' : status === 'Partial' ? 'part' : 'miss';

export const SAMPLE_JOB = 'Forward Deployed Engineer';

export const SAMPLE_COMPANY = 'a manufacturing company';

export const NEEDS: Need[] = [
  {
    id: 'builder',
    ask: 'Strong builder who takes a product from 0 to 1 and into production',
    status: 'Matched',
    read: 'Took the shop from whiteboard scheduling to its first ERP in production, and stayed on it.',
  },
  {
    id: 'stack',
    ask: 'Comfortable across the whole stack',
    status: 'Matched',
    read: 'The React UI, the API, a C# site, and shop-floor hardware.',
  },
  {
    id: 'customers',
    ask: 'Works directly with customers or end users',
    status: 'Matched',
    read: 'Sold and managed projects from estimate through installation, and meets owners to find an inefficient process, then fixes it.',
  },
  {
    id: 'body',
    ask: 'A visible body of work',
    status: 'Matched',
    read: 'Public work on GitHub, a portfolio site, and shipped projects.',
  },
  {
    id: 'consulting',
    ask: 'Forward-deployed, solutions, or technical consulting experience',
    status: 'Partial',
    read: 'A software engineer and consultant who scopes and builds for owners. Not a forward-deployed role.',
  },
  {
    id: 'integrations',
    ask: "Integrations and data models against a customer's real systems",
    status: 'Partial',
    read: "Data models and integrations on the ERP, the bookkeeping app, and the C# site. Not the company's own platform on a factory's systems.",
  },
  {
    id: 'ai',
    ask: 'AI-native, with concrete proof it makes you faster',
    status: 'Partial',
    read: 'The summary says AI-native, and the bookkeeping app trains its own model. No measured speed-up from AI.',
  },
  {
    id: 'field',
    ask: 'Turn field learnings into platform direction',
    status: 'Partial',
    read: 'The shop software became the system the shop runs. No separate platform team took the field requirements.',
  },
  {
    id: 'domain',
    ask: 'Aerospace, defense, or manufacturing background',
    status: 'Partial',
    read: 'A custom woodworking shop and shop-floor hardware. Not aerospace or defense.',
  },
  {
    id: 'jira',
    ask: 'Experience with Jira',
    status: 'Missing',
    read: 'The resume never mentions Jira.',
  },
  {
    id: 'design',
    ask: 'System design',
    status: 'Missing',
    read: 'No system design work is on the resume.',
  },
  {
    id: 'structures',
    ask: 'Data structures',
    status: 'Missing',
    read: "The resume doesn't show data structures work.",
  },
];

function counted(status: NeedStatus): number {
  return NEEDS.filter((need) => need.status === status).length;
}

/** The sample resume's coverage. Missing requirements count as zero. */
export const SAMPLE_MATCHED = counted('Matched');

export const SAMPLE_PARTIAL = counted('Partial');

export const SAMPLE_MISSING = counted('Missing');

export const SAMPLE_CREDIT = SAMPLE_MATCHED + SAMPLE_PARTIAL / 2;

export const SAMPLE_SCORE = Math.round((100 * SAMPLE_CREDIT) / NEEDS.length);

export const SAMPLE_CONTACT: Seg[] = [
  t('City, ST'),
  t('Phone'),
  t('Email', { link: true }),
  h('Portfolio', 'body', { link: true }),
  h('GitHub', 'body', { link: true }),
  t('LinkedIn', { link: true }),
];

export const SAMPLE_SUMMARY: Seg[] = [
  h('AI-native', 'ai', { strong: true }),
  t(' full-stack software engineer', { strong: true }),
  t(' and technical consultant with '),
  h('hands-on manufacturing experience', 'domain'),
  t(
    '. Works directly with business owners and shop staff to find where time gets lost, then builds and deploys software that simplifies the work.',
  ),
];

export const SAMPLE_JOBS: Entry[] = [
  {
    title: 'Software Engineer & Consultant',
    org: 'Consulting practice',
    link: true,
    dates: 'May 2025 – Present',
    meta: 'City, ST · Independent practice',
    lines: [
      hit(
        'Meet with local business owners to identify inefficient business processes, and recommend and implement better solutions',
        'customers',
      ),
      hit(
        'Gather the requirements for each product and present the work to the business owner as it comes together',
        'consulting',
      ),
      hit("Built the practice's customer portal in C# and ASP.NET Core", 'stack'),
    ],
  },
  {
    org: 'Custom woodworking shop',
    link: true,
    dates: 'Jun 2022 – Present',
    meta: 'City, ST',
    lines: [],
    roles: [
      {
        title: 'Founding Software Engineer',
        dates: '2024 – Present',
        lines: [
          [
            h("Built and deployed the company's first ERP, replacing whiteboard scheduling", 'builder'),
            t(' and '),
            h('bringing job tracking, payroll, and payments into one system', 'field'),
          ],
          hit(
            'Deployed a Raspberry Pi RFID time clock that stores punches during network outages and syncs them when connectivity returns. Diagnosed and fixed reader, display, API, and network issues during live shifts',
            'stack',
          ),
          plain(
            'Automated reconciliation of QuickBooks balance-sheet and bank CSV exports with Python, producing an Excel report of matched transactions and exceptions for review, which then led to the bookkeeping app below',
          ),
        ],
      },
      {
        title: 'Sales & Project Manager',
        dates: 'Jun 2022 – Present',
        lines: [
          hit(
            'Sold and managed custom staircase projects from estimate through installation. Defined scope and pricing with customers and coordinated schedules with shop staff and installers',
            'customers',
          ),
          hit('Fabricated custom staircase components in the shop and installed them on-site', 'domain'),
          plain(
            'Created CAD drawings and 3D models to help customers evaluate designs, ordered materials, and obtained city permits',
          ),
          plain('Managed payroll and day-to-day accounting'),
        ],
      },
    ],
  },
  {
    title: 'Embedded Software Engineer Intern',
    org: 'Installation studio',
    link: true,
    dates: 'Sep 2025 – Jan 2026',
    meta: 'Remote · Museum installation',
    lines: [
      plain('Wrote Arduino C/C++ for stepper motors and radar, and kept the sensor input and the motor motion in sync'),
    ],
  },
];

export const SAMPLE_PROJECTS: Entry[] = [
  {
    title: 'Shop ERP',
    org: 'Web application',
    link: true,
    dates: '2025 – 2026',
    meta: 'React, Node.js, Express, MongoDB · API on Render, app on Vercel',
    lines: [
      plain(
        'Built semantic search from vector embeddings of worksheet notes so a similar past job can be found when the wording differs',
      ),
      plain(
        'Uses Document AI, the vision model, to read a worksheet photo or PDF into job fields. A second model checks that read, and unclear handwriting is flagged for staff review',
      ),
      plain(
        'Built a voice assistant with ElevenLabs and OpenAI tool calls so staff can ask about active jobs and hear answers from records they may see',
      ),
      plain('Turns job addresses into map pins with the U.S. Census Geocoder, and uses OpenStreetMap when the Census has no point'),
      plain('Integrated Twilio for messaging customers, creating automated messages, and messaging employees'),
      plain('Used Socket.IO to sync job-stage changes across screens, and blocks two edits from silently overwriting each other'),
    ],
  },
  {
    title: 'Van tracker',
    org: 'In development',
    meta: 'C++, ESP32, Freematics ONE+, SIM7070G, LTE-M',
    lines: [
      plain('Wrote C++ firmware to send vehicle GPS coordinates over an LTE-M connection to the shop ERP'),
      plain(
        "Buffers GPS readings during a cellular outage, sends them when service returns, and keeps an older reading from moving the van's pin backward",
      ),
    ],
  },
  {
    title: 'Bookkeeping app',
    dates: '2026',
    meta: 'TypeScript, Fastify, Drizzle, PostgreSQL',
    lines: [
      hit(
        'Syncs bank accounts through Plaid into a ledger for tracking and tax categorization. New transactions do not overwrite saved edits',
        'integrations',
      ),
      hit(
        'Trained a gradient-boosting classifier to suggest tax categories for bank transactions, using public category data and user-reviewed transactions. Validated each updated model before deployment',
        'ai',
      ),
    ],
  },
];

export const SAMPLE_SCHOOLS: Entry[] = [
  { title: 'B.S. Computer Science', org: 'State university', dates: 'Jan 2024 – May 2026', lines: [] },
  { title: 'A.A. Mathematics', org: 'Community college', dates: 'Jan 2021 – Dec 2023', lines: [] },
  { title: 'SQL Certification', org: 'Online course', lines: [] },
];

export const SAMPLE_SKILLS: [string, string][] = [
  ['Languages', 'JavaScript, TypeScript, Python, C, C++, C#, SQL'],
  ['Web', 'React, HTML, CSS, ASP.NET Core, Socket.IO'],
  ['Tools', 'Linux, Bash, Git, Cursor, Claude, ChatGPT, Twilio, Plaid'],
  ['Data', 'JSON, MongoDB, PostgreSQL'],
  ['Cloud', 'Render, Vercel, AWS S3'],
  ['Hardware', 'Arduino, stepper motors, radar, Raspberry Pi, RFID, Freematics ONE+'],
];

export function sampleSegs(): Seg[] {
  const entries = [...SAMPLE_JOBS, ...SAMPLE_PROJECTS, ...SAMPLE_SCHOOLS];
  const lines = entries.flatMap((entry) => [...entry.lines, ...(entry.roles ?? []).flatMap((role) => role.lines)]);
  return [...SAMPLE_CONTACT, ...SAMPLE_SUMMARY, ...lines.flat()];
}
