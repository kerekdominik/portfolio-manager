import { canMoveTo, isValid, monthRanges, moved, periodBetween, periodOf, switched } from './period';

describe('period', () => {
  it('is the month, quarter or year of a day', () => {
    expect(periodOf('month', '2028-02-10')).toEqual({kind: 'month', from: '2028-02-01', to: '2028-02-29'});
    expect(periodOf('quarter', '2026-12-31')).toEqual({kind: 'quarter', from: '2026-10-01', to: '2026-12-31'});
    expect(periodOf('quarter', '2026-05-01')).toEqual({kind: 'quarter', from: '2026-04-01', to: '2026-06-30'});
    expect(periodOf('year', '2026-05-01')).toEqual({kind: 'year', from: '2026-01-01', to: '2026-12-31'});
  });

  it('is known by its days', () => {
    for (const period of [periodOf('month', '2028-02-10'), periodOf('quarter', '2026-05-01'), periodOf('year', '2026-05-01')]) {
      expect(periodBetween(period.from, period.to)).toEqual(period);
    }
    expect(periodBetween('2026-01-02', '2026-01-31')).toEqual({kind: 'custom', from: '2026-01-02', to: '2026-01-31'});
    expect(periodBetween('2026-01-01', '2026-02-28').kind).toBe('custom');
  });

  it('moves to the one before and after, over the end of a year', () => {
    expect(moved(periodOf('month', '2026-03-31'), -1)).toEqual(periodOf('month', '2026-02-01'));
    expect(moved(periodOf('month', '2026-12-01'), 1)).toEqual(periodOf('month', '2027-01-01'));
    expect(moved(periodOf('quarter', '2026-01-01'), -1)).toEqual(periodOf('quarter', '2025-10-01'));
    expect(moved(periodOf('year', '2026-01-01'), 1)).toEqual(periodOf('year', '2027-01-01'));
  });

  it('does not move into the future or before the year 2000', () => {
    expect(canMoveTo(periodOf('month', '2026-12-01'), '2026-12-15')).toBeTrue();
    expect(canMoveTo(periodOf('month', '2027-01-01'), '2026-12-15')).toBeFalse();
    expect(canMoveTo(periodOf('month', '1999-12-01'), '2026-12-15')).toBeFalse();
  });

  it('changes its kind around its last day that is not in the future', () => {
    expect(switched(periodOf('year', '2026-01-01'), 'month', '2026-08-15')).toEqual(periodOf('month', '2026-08-01'));
    expect(switched(periodOf('year', '2025-01-01'), 'month', '2026-08-15')).toEqual(periodOf('month', '2025-12-01'));
    expect(switched(periodOf('month', '2025-02-01'), 'quarter', '2026-08-15')).toEqual(periodOf('quarter', '2025-01-01'));
    expect(switched(periodOf('month', '2025-02-01'), 'custom', '2026-08-15')).toEqual({kind: 'custom', from: '2025-02-01', to: '2025-02-28'});
  });

  it('knows which days the user can choose', () => {
    expect(isValid('2026-01-01', '2026-01-01', '2026-08-15')).toBeTrue();
    expect(isValid('2026-01-02', '2026-01-01', '2026-08-15')).toBeFalse();
    expect(isValid('', '2026-01-01', '2026-08-15')).toBeFalse();
    expect(isValid('0002-01-01', '2026-01-01', '2026-08-15')).toBeFalse();
    expect(isValid('2026-01-01', '2027-12-31', '2026-08-15')).toBeTrue();
    expect(isValid('2026-01-01', '2028-01-01', '2026-08-15')).toBeFalse();
    // days that do not exist
    expect(isValid('2026-02-30', '2026-03-31', '2026-08-15')).toBeFalse();
    expect(isValid('2026-02-01', '2026-02-29', '2026-08-15')).toBeFalse();
    expect(isValid('2026-01-01x', '2026-03-31', '2026-08-15')).toBeFalse();
  });

  it('joins months that follow each other', () => {
    expect(monthRanges(['2026-02', '2026-11', '2026-12', '2027-01'])).toEqual([['2026-02', '2026-02'], ['2026-11', '2027-01']]);
    expect(monthRanges([])).toEqual([]);
  });
});
