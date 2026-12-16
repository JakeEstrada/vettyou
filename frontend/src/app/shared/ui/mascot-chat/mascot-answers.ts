/**
 * Pre-written answers for the mascot. No model call and nothing leaves the browser.
 * A keyword ending in `*` matches any word that starts with it. A keyword with a space matches that
 * phrase. Anything else must match a whole word. Ties go to the topic listed first.
 */
interface Topic {
  readonly id: string;
  readonly keywords: readonly string[];
  readonly text: string;
}

export const GREETING =
  "I'm Limmy. Ask me anything about Vettyou. Fair warning: this chat is a short list of answers, and I'm not an AI, so I'll tell you when I don't know.";

export const FALLBACK =
  "I don't have a good answer for that, and I'd rather say so than make one up. I can talk about price, privacy, the score, job links, AI-enhanced mode, and getting started.";

export const SUGGESTIONS: readonly string[] = [
  'What is Vettyou?',
  'Is it free?',
  'Is the score an ATS score?',
  'Will it make things up?',
  'Is my data private?',
];

const TOPICS: readonly Topic[] = [
  {
    id: 'score',
    keywords: ['ats', 'score*', 'estimate*', 'percent*', 'rating', 'chance*', 'odds', 'probability', 'get the job', 'get hired', 'guarantee*'],
    text: "Blunt version: the score is a Vettyou estimate. It is not an employer's ATS score, and it is not your odds of getting hired. Every company sets up its own screening, and nobody outside can see it. Read the explanation under the number. That's the useful part.",
  },
  {
    id: 'fabricate',
    keywords: ['make up', 'made up', 'makes up', 'things up', 'fabricat*', 'invent*', 'lie', 'lies', 'lying', 'fake', 'exaggerat*', 'embellish*', 'hallucinat*', 'pad', 'stuff'],
    text: "No. Vettyou only uses what you told it and approved. If a posting asks for something you don't have, it says so instead of slipping it onto your resume. That can sting, but a made-up line falls apart at the first interview question about it.",
  },
  {
    id: 'bot',
    keywords: ['who are you', 'what are you', 'are you ai', 'are you an ai', 'are you a bot', 'are you real', 'real person', 'human', 'robot', 'your name', 'alien', 'beanie', 'hat'],
    text: "I'm Limmy. I'm from the dimension where you already have the job. I'm not an AI and I'm not a person. I match your question to a short list of pre-written answers. If I miss, it's me, not you. The beanie stays on.",
  },
  {
    id: 'privacy',
    keywords: ['privacy', 'private', 'data', 'secure', 'security', 'safe', 'sell', 'share', 'train*', 'who can see', 'openai'],
    text: "Your record belongs to your account. Other accounts can't see it, and it isn't used to train a shared model. Honest caveat: reading a job post, matching it to your record, and AI-enhanced writing send the relevant text to OpenAI to do the work. Vettyou keeps the results and the call counts, not the prompts. You can delete postings, jobs, projects, and saved entries whenever you want.",
  },
  {
    id: 'job-links',
    keywords: ['linkedin', 'indeed', 'workday', 'url', 'link', 'links', 'scrape*', 'import*', 'greenhouse', 'lever', 'paste', 'extension'],
    text: "LinkedIn, Indeed, and Workday don't allow automated copying, so Vettyou won't scrape them. Copy the job description, paste it in, and keep the link if you like. It's saved with the posting. Greenhouse and Lever links, and employer pages that publish structured job data, can be read straight from the link.",
  },
  {
    id: 'slow',
    keywords: ['slow', 'loading', 'load', 'down', 'wait*', 'stuck', 'broken', 'not working', 'waking', 'spinning', 'timeout'],
    text: "Probably the free server waking up. When nobody's used it for a while it goes to sleep, and the first request can take up to about two minutes. After that it's quick. If it's still broken after that, it's on us, not you.",
  },
  {
    id: 'price',
    keywords: ['free', 'cost*', 'pric*', 'pay', 'paid', 'money', 'subscription', 'plan', 'card', 'charge*'],
    text: "It's free right now, and there's no card to enter. The catch is that it runs on free hosting, so it can be slow to wake up.",
  },
  {
    id: 'modes',
    keywords: ['ai', 'ai enhanced', 'standard', 'mode', 'modes', 'difference', 'rewrite*', 'chatgpt', 'gpt'],
    text: "Standard builds your resume from your saved lines with fixed rules. AI-enhanced has a model rewrite bullets for the posting, then checks every bullet against your confirmed lines and refuses anything it can't trace. AI-enhanced usually reads better. Standard is completely predictable. Neither one invents experience.",
  },
  {
    id: 'professions',
    keywords: ['nurse*', 'welder*', 'teacher*', 'cook*', 'chef*', 'profession*', 'industry', 'industries', 'field', 'career*', 'trade*', 'developer*', 'engineer*', 'any job', 'non tech', 'tech'],
    text: "Any line of work. Nurses, welders, cooks, teachers, analysts, engineers. Nothing here assumes you write code. It works from what you've actually done, in your own words.",
  },
  {
    id: 'upload',
    keywords: ['upload*', 'existing resume', 'my resume', 'old resume', 'cv', 'pdf', 'word', 'docx'],
    text: "You can upload the resume you already have as a PDF, text, or Markdown file. For Word, export a PDF first. Vettyou sorts it into jobs, projects, and schools on your Resume page, where you can edit any line. Expect to clean some up. Old resumes are usually vaguer than you remember.",
  },
  {
    id: 'missing',
    keywords: ['missing', 'gap*', 'dont have', 'lack*', 'qualif*', 'requirement*', 'learn*', 'skill*'],
    text: "If you're missing something, the package says so in plain words. Vettyou won't paper over it. If you do have the experience and never wrote it down, answer the interview questions or add it to your record, then rematch.",
  },
  {
    id: 'cover-letter',
    keywords: ['cover letter', 'cover letters', 'letter*'],
    text: "Vettyou doesn't write cover letters for you. You can save letters you've written in your record, and an approved one can go out with an application. It won't pad one with things you haven't done.",
  },
  {
    id: 'apply',
    keywords: ['apply', 'applied', 'applying', 'submit*', 'track*', 'application*', 'status'],
    text: "Vettyou doesn't apply for you, and it never marks anything as applied on its own. You do that. When you do, it freezes the exact resume and score you sent, so later edits can't rewrite history.",
  },
  {
    id: 'email',
    keywords: ['email', 'emails', 'mailbox', 'inbox', 'gmail', 'outlook', 'imap', 'mail'],
    text: "You can connect a mailbox over IMAP so Vettyou can spot replies to your applications. It reads mail. It doesn't send, delete, or move anything, and no application changes status until you confirm it.",
  },
  {
    id: 'templates',
    keywords: ['templat*', 'design*', 'look', 'layout', 'format*', 'font*', 'style*'],
    text: "Templates change how your resume looks, never what it says. Every version exports as a PDF, and the package checks that PDF for readability.",
  },
  {
    id: 'contact',
    keywords: ['contact', 'support', 'talk to', 'someone', 'bug', 'report', 'feedback', 'complain*'],
    text: "There's no live support chat yet, and I can't pass messages along. I'd rather tell you that than pretend someone's reading this.",
  },
  {
    id: 'start',
    keywords: ['start*', 'begin*', 'sign up', 'signup', 'register', 'account', 'how do i', 'first', 'how to'],
    text: "Make an account, then add your work history in your own words. Plain and specific beats polished. Then paste a job description and generate a package. You'll see what matches, what's missing, and a resume built only from what you approved.",
  },
  {
    id: 'about',
    keywords: ['vettyou', 'does it do', 'does this do', 'this site', 'this app', 'how it works', 'how does it work', 'how does this work'],
    text: "Vettyou turns what you've actually done into resumes for specific jobs. You add your experience, paste a posting, and it shows what matches, what's missing, and a resume that only says true things about you. It won't make you sound like someone else.",
  },
  {
    id: 'thanks',
    keywords: ['thank*', 'thx', 'cool', 'great', 'awesome', 'nice'],
    text: "Anytime. Go get 'em.",
  },
  {
    id: 'hello',
    keywords: ['hi', 'hello', 'hey', 'yo', 'sup', 'howdy'],
    text: "Hey. What do you want to know? Price, privacy, the score, job links, and getting started are my strong suits.",
  },
];

function words(question: string): string[] {
  return question
    .toLowerCase()
    .replace(/['’]/g, '')
    .replace(/[^a-z0-9+#]+/g, ' ')
    .trim()
    .split(' ')
    .filter((word) => word.length > 0);
}

function matches(keyword: string, tokens: readonly string[], phrase: string): boolean {
  if (keyword.includes(' ')) {
    return phrase.includes(` ${keyword} `);
  }
  if (keyword.endsWith('*')) {
    const stem = keyword.slice(0, -1);
    return tokens.some((token) => token.startsWith(stem));
  }
  return tokens.includes(keyword);
}

export function answer(question: string): string {
  const tokens = words(question);
  const phrase = ` ${tokens.join(' ')} `;
  let best: Topic | null = null;
  let bestScore = 0;
  for (const topic of TOPICS) {
    const score = topic.keywords.filter((keyword) => matches(keyword, tokens, phrase)).length;
    if (score > bestScore) {
      best = topic;
      bestScore = score;
    }
  }
  return best?.text ?? FALLBACK;
}
