import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { Session } from '../../core/auth/session';
import { Startup } from '../../core/http/startup';
import { MascotChat } from '../ui/mascot-chat/mascot-chat';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive, RouterOutlet, MascotChat],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly session = inject(Session);

  protected readonly startup = inject(Startup);

  private readonly router = inject(Router);

  signOut(): void {
    this.session.signOut().subscribe(() => {
      void this.router.navigateByUrl('/');
    });
  }
}
