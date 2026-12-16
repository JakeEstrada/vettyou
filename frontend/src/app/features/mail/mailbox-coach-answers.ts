/**
 * Plain answers for connecting a job mailbox. No model call; nothing leaves the browser.
 * A keyword ending in `*` matches any word that starts with it. A phrase with a space matches as written.
 */
export type CoachSpot = 'intro' | 'email' | 'password' | 'host' | 'port' | 'connect';

interface Topic {
  readonly id: string;
  readonly keywords: readonly string[];
  readonly text: string;
  readonly spot: CoachSpot;
}

export interface CoachReply {
  readonly text: string;
  readonly spot: CoachSpot;
}

export const COACH_GREETING =
  "I'll fly you through connecting. Prefer a job-search address. Tap a field or ask me what anything means — we only read, and nothing changes until you confirm.";

export const COACH_FALLBACK =
  "I can explain the email, password, mail server, port, or what happens when you connect. Ask one of those, or tap a suggestion.";

export const COACH_SUGGESTIONS: readonly { readonly label: string; readonly spot: CoachSpot }[] = [
  { label: 'What is IMAP?', spot: 'intro' },
  { label: 'Which password?', spot: 'password' },
  { label: 'Mail server?', spot: 'host' },
  { label: 'Is this safe?', spot: 'connect' },
];

const TOPICS: readonly Topic[] = [
  {
    id: 'imap',
    keywords: ['imap', 'what is imap', 'mean*', 'means', 'jargon', 'technical', 'dont understand', "don't understand", 'confused', 'how does this work', 'how do i', 'how to'],
    text: "IMAP is just the usual way email apps read your inbox. You are not installing anything. You give Vettyou the same kind of login an email app would use, and we read applications and employer replies. We do not send, delete, or move messages.",
    spot: 'intro',
  },
  {
    id: 'password',
    keywords: ['password', 'passwords', 'app password', 'app-password', 'login', 'credential*', 'auth*', '2fa', 'two factor', 'mfa'],
    text: "Use the password for that mailbox. If your provider uses two-factor login, make an app password in their settings and paste that here — not your everyday password. We store it encrypted and never show it again.",
    spot: 'password',
  },
  {
    id: 'host',
    keywords: ['host', 'server', 'mail server', 'imap host', 'privateemail', 'namecheap', 'gmail', 'outlook', 'yahoo', 'where do i find'],
    text: "Mail server is the address your provider gives for IMAP. Namecheap Private Email is usually mail.privateemail.com. Gmail, Outlook, and others list an IMAP server in their help pages. If you are unsure, ask your email provider for the IMAP server name.",
    spot: 'host',
  },
  {
    id: 'port',
    keywords: ['port', '993', 'number', 'ports'],
    text: "Port is almost always 993 for secure IMAP. Leave it at 993 unless your provider says otherwise.",
    spot: 'port',
  },
  {
    id: 'safe',
    keywords: ['safe', 'security', 'secure', 'privacy', 'private', 'encrypt*', 'steal', 'hack*', 'trust', 'who can see', 'sell'],
    text: "The password is stored encrypted on the server and never shown back to you. Vettyou only reads mail for this account. Status on an application changes only after you confirm a line. Other accounts cannot see your mailbox.",
    spot: 'connect',
  },
  {
    id: 'job-email',
    keywords: ['job search', 'job-search', 'dedicated', 'separate', 'personal', 'which email', 'what email', 'apply from', 'email'],
    text: "Prefer an address you use only for job searches. That keeps employer replies in one place and out of your personal inbox. Connect the mailbox you actually apply from, so the replies land where we can read them.",
    spot: 'email',
  },
  {
    id: 'after',
    keywords: ['after', 'then', 'next', 'connected', 'what happens', 'read mail', 'confirm', 'status', 'connect'],
    text: "After you connect, this page reads like a small inbox. Each line is a message. You open it and confirm which ones belong to an application before anything changes on your tracker.",
    spot: 'connect',
  },
  {
    id: 'help',
    keywords: ['help', 'stuck', 'walk*', 'guide*', 'limmy', 'you help', 'assist*'],
    text: "That's what I'm here for. I'll hover over each field as we go. Tap a suggestion or a field, then fill it in when it makes sense.",
    spot: 'intro',
  },
];

export function coachAnswer(question: string): CoachReply {
  const text = question.trim().toLowerCase();
  if (!text) {
    return { text: COACH_FALLBACK, spot: 'intro' };
  }
  let best: Topic | null = null;
  let bestScore = 0;
  for (const topic of TOPICS) {
    let score = 0;
    for (const keyword of topic.keywords) {
      if (matches(text, keyword)) {
        score += keyword.includes(' ') ? 3 : 2;
      }
    }
    if (score > bestScore) {
      best = topic;
      bestScore = score;
    }
  }
  if (best && bestScore > 0) {
    return { text: best.text, spot: best.spot };
  }
  return { text: COACH_FALLBACK, spot: 'intro' };
}

function matches(text: string, keyword: string): boolean {
  if (keyword.includes(' ')) {
    return text.includes(keyword);
  }
  if (keyword.endsWith('*')) {
    const stem = keyword.slice(0, -1);
    return new RegExp(`\\b${escapeReg(stem)}\\w*\\b`, 'i').test(text);
  }
  return new RegExp(`\\b${escapeReg(keyword)}\\b`, 'i').test(text);
}

function escapeReg(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}
