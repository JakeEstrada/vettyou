import { Component, input } from '@angular/core';

import { JobApplication } from '../../core/api/applications-api';
import { ApplicationDashboard } from '../dashboard/application-dashboard';

@Component({
  selector: 'app-dashboard-preview',
  imports: [ApplicationDashboard],
  templateUrl: './dashboard-preview.html',
  styleUrl: './dashboard-preview.scss',
})
export class DashboardPreview {
  readonly items = input<JobApplication[]>([]);

  readonly rail = ['Home', 'Resume', 'Review', 'Record', 'Applications', 'Email', 'ATS global'];
}
