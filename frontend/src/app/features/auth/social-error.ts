export function socialErrorMessage(code: string | null): string {
  switch (code) {
    case 'email':
      return 'That provider did not share a verified email, so no account was created.';
    case 'denied':
      return 'The sign-in was cancelled.';
    case 'unavailable':
      return 'That sign-in is not set up yet.';
    case 'failed':
      return 'Sign-in did not finish. Try again.';
    default:
      return '';
  }
}
