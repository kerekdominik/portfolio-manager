/*
 * The API speaks in calendar days (yyyy-MM-dd) and the date picker in local midnights.
 * Converting through UTC (toISOString) moves the day back east of Greenwich.
 */

export function toIsoDate(date: Date): string {
  const twoDigits = (value: number) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${twoDigits(date.getMonth() + 1)}-${twoDigits(date.getDate())}`;
}

export function fromIsoDate(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number);
  return new Date(year, month - 1, day);
}
