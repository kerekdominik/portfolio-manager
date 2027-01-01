import './texts';
import { fromIsoDate, toIsoDate } from '../../components/services/dates';
import { locale, t } from '../../core/i18n/i18n';
import { day } from '../../core/i18n/i18n.pipes';

export const PERIOD_KINDS = ['month', 'quarter', 'year', 'custom'] as const;
export type PeriodKind = typeof PERIOD_KINDS[number];

/** Its first and last day, yyyy-MM-dd. Such days can be compared as text. */
export interface Period {
  kind: PeriodKind;
  from: string;
  to: string;
}

type FixedKind = Exclude<PeriodKind, 'custom'>;

const MONTHS: Record<FixedKind, number> = {month: 1, quarter: 3, year: 12};
/** The server accepts nothing earlier. */
export const FIRST_DAY = '2000-01-01';

/** The month, quarter or year the day is in. */
export function periodOf(kind: FixedKind, dayInIt: string): Period {
  const date = fromIsoDate(dayInIt);
  const start = Math.floor(date.getMonth() / MONTHS[kind]) * MONTHS[kind];
  return {
    kind,
    from: toIsoDate(new Date(date.getFullYear(), start, 1)),
    to: toIsoDate(new Date(date.getFullYear(), start + MONTHS[kind], 0))
  };
}

/** The month, quarter or year with exactly these days, otherwise a custom period. */
export function periodBetween(from: string, to: string): Period {
  return (['month', 'quarter', 'year'] as const).map(kind => periodOf(kind, from))
    .find(period => period.from === from && period.to === to) ?? {kind: 'custom', from, to};
}

export function periodName({kind, from, to}: Period): string {
  const year = from.slice(0, 4);
  switch (kind) {
    case 'month':
      return monthName(from.slice(0, 7));
    case 'quarter':
      return t('cashFlow.quarterOf', {year, quarter: Math.ceil(Number(from.slice(5, 7)) / 3)});
    case 'year':
      return year;
    default:
      return `${day(from)} – ${day(to)}`;
  }
}

/** The one before or after. Days chosen by the user have none. */
export function moved(period: Period, by: 1 | -1): Period {
  if (period.kind === 'custom') {
    return period;
  }
  const date = fromIsoDate(period.from);
  return periodOf(period.kind, toIsoDate(new Date(date.getFullYear(), date.getMonth() + by * MONTHS[period.kind], 1)));
}

export function canMoveTo(period: Period, today: string): boolean {
  return period.from >= FIRST_DAY && period.from <= today;
}

/** Keeps the end of the period in view, as far as it has come. */
export function switched(period: Period, kind: PeriodKind, today: string): Period {
  if (kind === 'custom') {
    return {...period, kind};
  }
  return periodOf(kind, period.to < today ? period.to : today);
}

/** Whether the server accepts the days. An input that is not filled in gives an empty text, an address can have anything. */
export function isValid(from: string, to: string, today: string): boolean {
  return exists(from) && exists(to) && from >= FIRST_DAY && from <= to && to <= `${Number(today.slice(0, 4)) + 1}-12-31`;
}

/** The calendar makes 2 March of 30 February. */
function exists(isoDate: string): boolean {
  return toIsoDate(fromIsoDate(isoDate)) === isoDate;
}

/** The first and the last month of each run of months, which are yyyy-MM and in order. */
export function monthRanges(months: string[]): [string, string][] {
  const ranges: [string, string][] = [];
  for (const month of months) {
    const last = ranges.at(-1);
    if (last && moved(periodOf('month', `${last[1]}-01`), 1).from === `${month}-01`) {
      last[1] = month;
    } else {
      ranges.push([month, month]);
    }
  }
  return ranges;
}

/** @param month yyyy-MM */
export function monthName(month: string): string {
  return fromIsoDate(`${month}-01`).toLocaleDateString(locale(), {year: 'numeric', month: 'long'});
}

/** Those that follow each other as a range. */
export function monthNames(months: string[]): string {
  return monthRanges(months).map(([first, last]) => first === last ? monthName(first) : `${monthName(first)} – ${monthName(last)}`).join(', ');
}
