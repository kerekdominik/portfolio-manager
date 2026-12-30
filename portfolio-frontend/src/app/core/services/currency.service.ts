import { inject, Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { finalize, Observable, share, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { PurchaseRates, showCurrency } from '../i18n/i18n.pipes';

export const CURRENCIES = ['HUF', 'EUR', 'USD', 'GBP', 'CHF'] as const;
export type Currency = typeof CURRENCIES[number];

export interface MainCurrency {
  currency: Currency;
  /** What one US dollar is worth in the main currency; null while the server has no exchange rate. */
  usdRate: number | null;
  /** The day that rate is from. */
  rateDay: string | null;
  /** The same rate on each day the user bought something. */
  purchaseRates: PurchaseRates;
}

/** The currency the user sees every amount in. Amounts are in US dollars and only the pipes that show them convert. */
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

  load(): Observable<MainCurrency> {
    this.pending ??= this.http.get<MainCurrency>(this.url).pipe(
      tap(current => this.apply(current)),
      finalize(() => this.pending = undefined),
      share()
    );
    return this.pending;
  }

  change(currency: Currency): Observable<MainCurrency> {
    return this.http.put<MainCurrency>(this.url, {currency}).pipe(tap(current => this.apply(current)));
  }

  private apply(current: MainCurrency): void {
    this.state.set(current);
    // without a rate the amounts stay in dollars
    if (current.usdRate === null) {
      showCurrency('USD', 1);
    } else {
      showCurrency(current.currency, current.usdRate, current.purchaseRates);
    }
  }
}
