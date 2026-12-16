import { Component, input, output, signal } from '@angular/core';

export interface ResumeFile {
  fileName: string;
  body: string;
  encoding: 'text' | 'base64';
}

const MAX_TEXT = 200_000;
const MAX_PDF_BYTES = 5_000_000;

@Component({
  selector: 'app-resume-drop',
  templateUrl: './resume-drop.html',
  styleUrl: './resume-drop.scss',
  host: {
    '[class.compact]': 'compact()',
    '(document:dragover)': '$event.preventDefault()',
    '(document:drop)': '$event.preventDefault()',
  },
})
export class ResumeDrop {
  readonly label = input('Drop a resume here');

  readonly compact = input(false);

  readonly busy = input(false);

  readonly picked = output<ResumeFile[]>();

  readonly over = signal(false);

  readonly error = signal('');

  dragOver(event: DragEvent): void {
    event.preventDefault();
    if (event.dataTransfer) {
      event.dataTransfer.dropEffect = 'copy';
    }
    this.over.set(true);
  }

  dragLeave(event: DragEvent): void {
    const target = event.currentTarget as HTMLElement;
    if (!(event.relatedTarget instanceof Node) || !target.contains(event.relatedTarget)) {
      this.over.set(false);
    }
  }

  async drop(event: DragEvent): Promise<void> {
    event.preventDefault();
    this.over.set(false);
    await this.readAll(event.dataTransfer?.files);
  }

  async choose(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    await this.readAll(input.files ?? undefined);
    input.value = '';
  }

  private async readAll(list: FileList | undefined): Promise<void> {
    this.error.set('');
    if (!list || list.length === 0 || this.busy()) {
      return;
    }
    if (list.length > 30) {
      this.error.set('Drop up to 30 files at a time.');
      return;
    }
    const files: ResumeFile[] = [];
    const problems: string[] = [];
    for (const file of Array.from(list)) {
      const read = await this.read(file);
      if (typeof read === 'string') {
        problems.push(`${file.name}: ${read}`);
      } else {
        files.push(read);
      }
    }
    if (problems.length > 0) {
      this.error.set(problems.join(' '));
    }
    if (files.length > 0) {
      this.picked.emit(files);
    }
  }

  private async read(file: File): Promise<ResumeFile | string> {
    const pdf = /\.pdf$/i.test(file.name);
    const text = /\.(txt|md|markdown)$/i.test(file.name);
    if (!pdf && !text) {
      return 'Use a .txt, .md, or .pdf file. For Word, export a PDF or paste the text.';
    }
    if (pdf) {
      if (file.size > MAX_PDF_BYTES) {
        return 'That PDF is over 5 MB. Paste the text instead.';
      }
      return { fileName: file.name, body: await toBase64(file), encoding: 'base64' };
    }
    const body = await file.text();
    if (body.trim().length === 0) {
      return 'That file is empty.';
    }
    if (body.length > MAX_TEXT) {
      return 'That file is too long. Keep it under 200,000 characters.';
    }
    return { fileName: file.name, body, encoding: 'text' };
  }
}

async function toBase64(file: File): Promise<string> {
  const bytes = new Uint8Array(await file.arrayBuffer());
  let binary = '';
  const size = 0x8000;
  for (let index = 0; index < bytes.length; index += size) {
    binary += String.fromCharCode(...bytes.subarray(index, index + size));
  }
  return btoa(binary);
}
