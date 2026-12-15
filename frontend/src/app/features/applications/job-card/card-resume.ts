import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, input, TemplateRef } from '@angular/core';
import { RouterLink } from '@angular/router';

import { PREVIEW_HEIGHT, PREVIEW_WIDTH, resumeFileUrl } from '../../../core/api/tailored-resume-api';
import { day } from '../../../shared/format/dates';
import { JobCardView, noResumeText } from './job-card-data';

@Component({
  selector: 'app-card-resume',
  imports: [NgTemplateOutlet, RouterLink],
  templateUrl: './card-resume.html',
  styleUrl: './card-resume.scss',
})
export class CardResumeTab {
  readonly view = input.required<JobCardView>();

  readonly level = input(3);

  readonly sample = input(false);

  readonly art = input<TemplateRef<unknown> | null>(null);

  protected readonly day = day;

  protected readonly width = PREVIEW_WIDTH;

  protected readonly height = PREVIEW_HEIGHT;

  readonly postingId = computed(() => this.view().application.postingId);

  readonly missing = computed(() => noResumeText(this.view()));

  readonly preview = computed(() => this.file('preview.png'));

  readonly pdf = computed(() => this.file('resume.pdf'));

  private file(name: 'resume.pdf' | 'preview.png'): string {
    const postingId = this.postingId();
    const resume = this.view().resume;
    return postingId && resume ? resumeFileUrl(postingId, resume.id, name) : '';
  }
}
