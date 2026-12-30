import { formatCurrency, formatDate, formatNumber } from '@angular/common';
import { computed, Pipe, PipeTransform, signal } from '@angular/core';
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

/** What one US dollar was worth on each purchase day; null for a day without an exchange rate. */
export type PurchaseRates = Record<string, number | null>;

/** One signal for all, so that an amount never gets the sign of a currency it was not converted to. */
const shown = signal<{ code: string; usdRate: number; purchaseRates: PurchaseRates }>({code: 'USD', usdRate: 1, purchaseRates: {}});

/** Kept until the currency or the language changes, because the formatter is slow to create. */
const symbol = computed(() => symbolOf(shown().code));

function symbolOf(code: string): string {
  const parts = new Intl.NumberFormat(locale(), {style: 'currency', currency: code, currencyDisplay: 'narrowSymbol'})
    .formatToParts(0);
  const sign = parts.find(part => part.type === 'currency')?.value ?? code;
  // English puts the symbol first, where letters would run into the number: Ft 1,234
  return language() === 'en' && /[a-z]$/i.test(sign) ? `${sign}\u00a0` : sign;
}

/** @param usdRate what one US dollar is worth in that currency */
export function showCurrency(code: string, usdRate: number, purchaseRates: PurchaseRates = {}): void {
  shown.set({code, usdRate, purchaseRates});
}

export function showsDollars(): boolean {
  return shown().code === 'USD';
}

/**
 * What a dollar spent on that day cost in the shown currency, in dollars of today: 1.11 if the dollar has fallen
 * from 400 to 360 forints. A day without a rate counts as today.
 */
export function dollarOn(day: string | undefined): number {
  const {usdRate, purchaseRates} = shown();
  return ((day && purchaseRates[day]) || usdRate) / usdRate;
}

export function toShownCurrency(usd: number): number {
  return usd * shown().usdRate;
}

/** An amount in US dollars, converted to the shown currency. */
export function money(usd: number, digits?: string): string {
  return formatCurrency(toShownCurrency(usd), locale(), symbol(), shown().code, digits);
}

/** An amount that stays in US dollars. */
export function dollars(usd: number, digits?: string): string {
  return formatCurrency(usd, locale(), '$', 'USD', digits);
}

/** The symbols by language and currency, because the formatter is slow to create and a list has many amounts. */
const symbols = new Map<string, string>();

/** An amount that stays in its own currency, such as a bank transaction. */
export function amount(value: number, code: string, digits?: string): string {
  const key = locale() + code;
  const sign = symbols.get(key) ?? symbolOf(code);
  symbols.set(key, sign);
  return formatCurrency(value, locale(), sign, code, digits);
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

@Pipe({name: 'amount', standalone: true, pure: false})
export class AmountPipe implements PipeTransform {
  transform(value: number, code: string, digits?: string): string {
    return amount(value, code, digits);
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
