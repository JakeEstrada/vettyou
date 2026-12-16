import { isDateLine, jobDates, readDates } from './record-dates';

describe('readDates', () => {
  it('stores month ranges as dates', () => {
    expect(readDates('May 2025 – Present')).toEqual({ startDate: '2025-05-01', endDate: null, current: true, line: '' });
    expect(readDates('Jun 2014 - Jun 2022')).toEqual({
      startDate: '2014-06-01',
      endDate: '2022-06-01',
      current: false,
      line: '',
    });
    expect(readDates('03/2020 to 11/2021')?.endDate).toBe('2021-11-01');
  });

  it('keeps a range written in years as words and never invents a month', () => {
    expect(readDates('2024 - present')).toEqual({ startDate: null, endDate: null, current: true, line: '2024 – Present' });
    expect(readDates('2019–2021')).toEqual({ startDate: null, endDate: null, current: false, line: '2019 – 2021' });
  });

  it('clears on blank and refuses text that is not a range', () => {
    expect(readDates('  ')).toEqual({ startDate: null, endDate: null, current: false, line: '' });
    expect(readDates('last spring')).toBeNull();
    expect(readDates('Since 2024')).toBeNull();
    expect(readDates('May 2025 - Jan 2024')).toBeNull();
    expect(readDates('Present - 2024')).toBeNull();
  });
});

describe('jobDates', () => {
  it('shows stored months, or the dates line from the text, once', () => {
    expect(jobDates({ startDate: '2023-01-01', endDate: null, current: true }, 'Built a thing')).toBe('Jan 2023 – Present');
    expect(jobDates({ startDate: null, endDate: null, current: true }, 'Built a thing\n2024 - Present')).toBe(
      '2024 – Present',
    );
    expect(isDateLine('2024 - Present')).toBe(true);
    expect(isDateLine('Led a crew of 12 in 2024')).toBe(false);
  });
});
