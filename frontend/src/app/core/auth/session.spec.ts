import { HttpErrorResponse } from '@angular/common/http';

import { apiUnreachable, messageOf } from './session';

describe('messageOf', () => {
  it('names a missing API instead of a generic failure', () => {
    expect(messageOf(new HttpErrorResponse({ status: 0 }))).toBe('The server is still starting. Wait a moment and try again.');
    expect(
      messageOf(new HttpErrorResponse({ status: 200, error: { text: '<!doctype html><title>Vettyou</title>' } })),
    ).toBe('Could not reach the Vettyou API.');
    expect(apiUnreachable(new HttpErrorResponse({ status: 401 }))).toBe(false);
  });
});
