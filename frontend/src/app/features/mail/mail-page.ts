import { Component } from '@angular/core';

import { MailboxConnect } from './mailbox-connect';

/** Connect the mailbox used for applications, then read it like a small inbox. */
@Component({
  selector: 'app-mail-page',
  imports: [MailboxConnect],
  templateUrl: './mail-page.html',
  styleUrl: './mail-page.scss',
})
export class MailPage {}
