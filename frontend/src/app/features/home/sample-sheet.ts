import { NgTemplateOutlet } from '@angular/common';
import { Component, input, output } from '@angular/core';

import {
  NEEDS,
  SAMPLE_CONTACT,
  SAMPLE_JOBS,
  SAMPLE_PROJECTS,
  SAMPLE_SCHOOLS,
  SAMPLE_SKILLS,
  SAMPLE_SUMMARY,
  kindOf,
} from './sample-resume';

@Component({
  selector: 'app-sample-sheet',
  imports: [NgTemplateOutlet],
  templateUrl: './sample-sheet.html',
  styleUrl: './sample-sheet.scss',
})
export class SampleSheet {
  readonly picked = input('');

  readonly pick = output<string>();

  protected readonly contact = SAMPLE_CONTACT;

  protected readonly summary = SAMPLE_SUMMARY;

  protected readonly jobs = SAMPLE_JOBS;

  protected readonly projects = SAMPLE_PROJECTS;

  protected readonly schools = SAMPLE_SCHOOLS;

  protected readonly skills = SAMPLE_SKILLS;

  protected kind(need: string): string {
    return kindOf(NEEDS.find((item) => item.id === need)?.status);
  }

  protected choose(need: string, event?: Event): void {
    event?.preventDefault();
    this.pick.emit(need);
  }
}
