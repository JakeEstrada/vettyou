import { TestBed } from '@angular/core/testing';

import { ApplicationDashboard } from './application-dashboard';
import { MIXED, application, words } from './dashboard-fixtures';

async function render(items = MIXED) {
  await TestBed.configureTestingModule({ imports: [ApplicationDashboard] }).compileComponents();
  const fixture = TestBed.createComponent(ApplicationDashboard);
  fixture.componentRef.setInput('items', items);
  fixture.detectChanges();
  return { fixture, el: fixture.nativeElement as HTMLElement };
}

describe('ApplicationDashboard', () => {
  it('shows totals, both charts, and the estimate note', async () => {
    const { el } = await render();

    const tiles = Array.from(el.querySelectorAll('.tiles li')).map(words);
    expect(tiles).toEqual([
      'Applications sent 4 Nov 3 – Nov 19, 2026',
      'Heard back 2 of 4 sent · 1 still waiting',
      'Moving forward 1 No interview or offer yet',
      'Median Vettyou estimate 70 of the resumes you sent',
    ]);
    expect(words(el.querySelector('.legend'))).toBe(
      'Moving forward Rejected Waiting on a reply Withdrawn',
    );

    expect(el.querySelectorAll('app-sent-chart tbody tr').length).toBe(3);
    expect(el.querySelectorAll('app-sent-chart rect.part').length).toBe(4);
    expect(el.querySelectorAll('app-estimate-chart circle').length).toBe(3);

    const note = words(el.querySelector('.note'));
    expect(note).toContain('Among 4 applications sent Nov 3 – Nov 19, 2026, 2 heard back: 1 moving forward and 1 rejected.');
    expect(note).toContain('It is not an employer ATS score and not your odds of hearing back.');
    expect(el.textContent).not.toContain('ICU Nurse');
  });

  it('reads each week from the keyboard', async () => {
    const { el, fixture } = await render();
    const chart = el.querySelector('app-sent-chart svg') as SVGElement;

    chart.dispatchEvent(new FocusEvent('focus'));
    fixture.detectChanges();
    expect(words(el.querySelector('app-sent-chart .tip'))).toBe(
      'Week of Nov 16 2 sent Waiting on a reply: 1 Withdrawn: 1',
    );

    chart.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft' }));
    fixture.detectChanges();
    expect(words(el.querySelector('app-sent-chart .tip'))).toBe('Week of Nov 9 0 sent');

    chart.dispatchEvent(new KeyboardEvent('keydown', { key: 'Home' }));
    fixture.detectChanges();
    expect(words(el.querySelector('app-sent-chart .tip'))).toBe(
      'Week of Nov 2 2 sent Moving forward: 1 Rejected: 1',
    );

    chart.dispatchEvent(new FocusEvent('blur'));
    fixture.detectChanges();
    expect(el.querySelector('app-sent-chart .tip')).toBeNull();
  });

  it('shows the application under the pointer on the estimate chart', async () => {
    const { el, fixture } = await render();
    const chart = el.querySelector('app-estimate-chart svg') as SVGElement;
    chart.getBoundingClientRect = () => ({ left: 0, top: 0, width: 560, height: 220 }) as DOMRect;
    const first = el.querySelector('app-estimate-chart circle') as SVGCircleElement;

    chart.dispatchEvent(new MouseEvent('pointermove', { clientX: Number(first.getAttribute('cx')) + 2 }));
    fixture.detectChanges();
    const tip = words(el.querySelector('app-estimate-chart .tip'));
    expect(tip).toBe('Charge Nurse Regional hospital Vettyou estimate 77 when sent Moving forward Sent Nov 3, 2026');
    expect(first.getAttribute('r')).toBe('6.5');

    chart.dispatchEvent(new MouseEvent('pointerleave'));
    fixture.detectChanges();
    expect(el.querySelector('app-estimate-chart .tip')).toBeNull();
  });

  it('keeps the empty layout when nothing has been sent', async () => {
    const { el } = await render([application('d1', 'ICU Nurse', 'Teaching hospital', 'draft', null, null)]);
    expect(el.querySelector('.tiles li strong')?.textContent).toBe('0');
    expect(el.textContent).toContain('No sent applications yet.');
    expect(el.querySelector('app-sent-chart')).not.toBeNull();
    expect(el.querySelectorAll('app-sent-chart tbody tr').length).toBe(8);
  });
});
