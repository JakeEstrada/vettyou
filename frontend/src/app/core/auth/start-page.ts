import { inject, Injectable } from '@angular/core';
import { catchError, forkJoin, map, Observable, of } from 'rxjs';

import { ApplicationsApi } from '../api/applications-api';
import { EducationApi } from '../api/education-api';
import { ProfileApi } from '../api/profile-api';
import { ProjectApi } from '../api/project-api';

/** Where a sign-in lands: the resume upload when the account has nothing saved yet, otherwise the dashboard. */
@Injectable({ providedIn: 'root' })
export class StartPage {
  private readonly profiles = inject(ProfileApi);

  private readonly projects = inject(ProjectApi);

  private readonly schools = inject(EducationApi);

  private readonly applications = inject(ApplicationsApi);

  after(): Observable<string> {
    return forkJoin([
      this.profiles.experiences(),
      this.projects.list(),
      this.schools.list(),
      this.applications.list(),
    ]).pipe(
      map((lists) => (lists.every((list) => list.length === 0) ? '/resume' : '/')),
      catchError(() => of('/')),
    );
  }
}
