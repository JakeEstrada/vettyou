import { Component, computed, input } from '@angular/core';

import { JobApplication } from '../../core/api/applications-api';
import { day } from '../../shared/format/dates';
import { BOARD } from '../applications/application-status';
import { ApplicationDashboard } from '../dashboard/application-dashboard';
import { sentOf } from '../dashboard/dashboard-data';

const SHOWN = 3;

@Component({
  selector: 'app-dashboard-preview',
  imports: [ApplicationDashboard],
  templateUrl: './dashboard-preview.html',
  styleUrl: './dashboard-preview.scss',
})
export class DashboardPreview {
  readonly items = input<JobApplication[]>([]);

  readonly rail = ['Home', 'Resume', 'ATS global', 'Meet Limmy'];

  /** The board as the dashboard shows it, newest first, a few tickets per column. */
  readonly columns = computed(() => {
    const newest = sentOf(this.items()).reverse();
    return BOARD.map((column) => {
      const items = newest.filter((item) => column.statuses.includes(item.status));
      return {
        id: column.id,
        label: column.label,
        count: items.length,
        shown: items.slice(0, SHOWN).map((item) => ({
          id: item.id,
          title: item.title,
          company: item.company,
          date: day(new Date(item.time).toISOString()),
          estimate: item.estimate === null ? '—' : `${item.estimate}/100`,
        })),
        more: Math.max(0, items.length - SHOWN),
      };
    }).filter((column) => column.count > 0);
  });
}
