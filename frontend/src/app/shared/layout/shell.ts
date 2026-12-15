import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { IsActiveMatchOptions, NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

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

  /** Home stays lit while a job card is open on it (`/?card=`). */
  protected readonly home: IsActiveMatchOptions = {
    paths: 'exact',
    queryParams: 'ignored',
    fragment: 'ignored',
    matrixParams: 'ignored',
  };

  /** The signed-out links folded behind Menu on a phone. */
  protected readonly menu = signal(false);

  private readonly menuButton = viewChild<ElementRef<HTMLButtonElement>>('menuButton');

  constructor() {
    this.router.events
      .pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.menu.set(false));
  }

  closeMenu(): void {
    this.menu.set(false);
    this.menuButton()?.nativeElement.focus();
  }

  signOut(): void {
    this.session.signOut().subscribe(() => {
      void this.router.navigateByUrl('/');
    });
  }
}
