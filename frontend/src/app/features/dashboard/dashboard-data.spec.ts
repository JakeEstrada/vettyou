import { median, sentOf, standingOf, stepIndex, weekOf, weeksOf, windowOf } from './dashboard-data';
import { MIXED, application } from './dashboard-fixtures';

describe('dashboard data', () => {
  it('counts every application past draft, oldest first, by the day it was sent', () => {
    const sent = sentOf(MIXED);
    expect(sent.map((item) => item.id)).toEqual(['n1', 'w1', 't1', 'x1']);
    expect(sent.map((item) => item.tone)).toEqual(['forward', 'rejected', 'waiting', 'withdrawn']);
    expect(sent[0].frozen).toBe(true);
    expect(sent[3].estimate).toBeNull();
  });

  it('groups sends into Monday weeks and keeps empty weeks', () => {
    expect(weekOf(Date.UTC(2026, 10, 8, 23))).toBe(Date.UTC(2026, 10, 2));
    expect(weekOf(Date.UTC(2026, 10, 2))).toBe(Date.UTC(2026, 10, 2));

    const weeks = weeksOf(sentOf(MIXED));
    expect(weeks.map((week) => week.label)).toEqual(['Nov 2', 'Nov 9', 'Nov 16']);
    expect(weeks.map((week) => week.total)).toEqual([2, 0, 2]);
    expect(weeks[0].counts).toEqual({ forward: 1, rejected: 1, waiting: 0, withdrawn: 0 });
    expect(weeks[2].counts).toEqual({ forward: 0, rejected: 0, waiting: 1, withdrawn: 1 });
    expect(weeksOf([])).toEqual([]);
  });

  it('lists where they stand in the order a search moves', () => {
    expect(standingOf(sentOf(MIXED)).map((row) => `${row.label} ${row.count}`)).toEqual([
      'Moving forward 1',
      'Rejected 1',
      'Applied 1',
      'Withdrawn 1',
    ]);
  });

  it('takes the median and states the date window', () => {
    expect(median([77, 61, 70])).toBe(70);
    expect(median([60, 61])).toBe(60.5);
    expect(median([])).toBeNull();

    expect(windowOf(sentOf(MIXED))).toBe('Nov 3 – Nov 19, 2026');
    const acrossYears = sentOf([
      application('a', 'Electrician', 'Utility', 'applied', 70, '2026-12-30T16:00:00Z'),
      application('b', 'Line Worker', 'Utility', 'applied', 65, '2027-01-04T16:00:00Z'),
    ]);
    expect(windowOf(acrossYears)).toBe('Dec 30, 2026 – Jan 4, 2027');
  });

  it('walks chart points with the arrow keys', () => {
    expect(stepIndex('ArrowLeft', null, 3)).toBe(1);
    expect(stepIndex('ArrowRight', 2, 3)).toBe(2);
    expect(stepIndex('Home', 2, 3)).toBe(0);
    expect(stepIndex('End', 0, 3)).toBe(2);
    expect(stepIndex('Enter', 1, 3)).toBeNull();
  });
});
