import { computed, inject, Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { finalize, Observable, share, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { showCurrency } from '../i18n/i18n.pipes';

export const CURRENCIES = ['HUF', 'EUR', 'USD', 'GBP', 'CHF'] as const;
export type Currency = typeof CURRENCIES[number];

export interface MainCurrency {
  currency: Currency;
  /** What one US dollar is worth in the main currency; null while the server has no exchange rate. */
  usdRate: number | null;
  /** The day that rate is from. */
  rateDay: string | null;
}

/** The currency the user sees every amount in. Prices arrive in US dollars and are converted for display only. */
@Injectable({
  providedIn: 'root'
})
export class CurrencyService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiBaseUrl}/user/me/currency`;
  private readonly state = signal<MainCurrency | undefined>(undefined);
  /** Shared by everything on a page that loads at the same time. */
  private pending?: Observable<MainCurrency>;

  /** Undefined until it was loaded. */
  readonly current = this.state.asReadonly();
  /** Without a rate the amounts stay in dollars. */
  private readonly rate = computed(() => this.state()?.usdRate ?? 1);

  load(): Observable<MainCurrency> {
    return this.pending ??= this.http.get<MainCurrency>(this.url).pipe(
      tap(current => this.apply(current)),
      finalize(() => this.pending = undefined),
      share()
    );
  }

  change(currency: Currency): Observable<MainCurrency> {
    return this.http.put<MainCurrency>(this.url, {currency}).pipe(tap(current => this.apply(current)));
  }

  /** @param usd an amount in US dollars */
  convert(usd: number): number {
    return usd * this.rate();
  }

  private apply(current: MainCurrency): void {
    this.state.set(current);
    showCurrency(current.usdRate === null ? 'USD' : current.currency);
  }
}
