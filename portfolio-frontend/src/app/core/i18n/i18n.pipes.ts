import { formatCurrency, formatDate, formatNumber, getCurrencySymbol } from '@angular/common';
import { Pipe, PipeTransform, signal } from '@angular/core';
import { Key, language, locale, t } from './i18n';

/*
 * All of these are impure, so that a change of language shows at once: Angular's own number and date pipes
 * read the locale only when their input changes.
 */

@Pipe({name: 't', standalone: true, pure: false})
export class TranslatePipe implements PipeTransform {
  transform(key: Key, params?: Record<string, string | number>): string {
    return t(key, params);
  }
}

/** One signal for both, so that an amount never gets the sign of a currency it was not converted to. */
const shown = signal({code: 'USD', usdRate: 1});

/** @param usdRate what one US dollar is worth in that currency */
export function showCurrency(code: string, usdRate: number): void {
  shown.set({code, usdRate});
}

export function toShownCurrency(usd: number): number {
  return usd * shown().usdRate;
}

/** An amount in US dollars, converted to the shown currency. */
export function money(usd: number, digits?: string): string {
  const {code} = shown();
  const symbol = getCurrencySymbol(code, 'narrow', locale());
  // English puts the symbol first, where letters would run into the number: Ft 1,234
  const separated = language() === 'en' && /[a-z]$/i.test(symbol) ? `${symbol}\u00a0` : symbol;
  return formatCurrency(toShownCurrency(usd), locale(), separated, code, digits);
}

export function num(value: number, digits?: string): string {
  return formatNumber(value, locale(), digits);
}

export function day(value: Date | string, format = 'mediumDate'): string {
  return formatDate(value, format, locale());
}

@Pipe({name: 'money', standalone: true, pure: false})
export class MoneyPipe implements PipeTransform {
  transform(value: number | null | undefined, digits?: string): string {
    return value == null ? '' : money(value, digits);
  }
}

@Pipe({name: 'num', standalone: true, pure: false})
export class NumPipe implements PipeTransform {
  transform(value: number | null | undefined, digits?: string): string {
    return value == null ? '' : num(value, digits);
  }
}

@Pipe({name: 'day', standalone: true, pure: false})
export class DayPipe implements PipeTransform {
  transform(value: Date | string | null | undefined, format?: string): string {
    return value ? day(value, format) : '';
  }
}
