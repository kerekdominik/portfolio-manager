import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { InvestmentAccount } from './category.service';
import { RememberedBy, Transaction } from './statement.service';

/** Transactions without a category that have a shop, a partner or a kind in common. */
export interface Line {
  /** the newest of its transactions, which stands for the line in a choice */
  transactionId: number;
  rememberedBy: RememberedBy;
  /** null for anything but a shop */
  shop: string | null;
  /** null for anything but a partner, and if the name is not known */
  partner: string | null;
  kind: Transaction['kind'];
  lastDay: string;
  totals: { currency: string; amount: number }[];
  /** the total in the main currency, null if an exchange rate is missing */
  converted: number | null;
  /** the newest first */
  transactions: LineTransaction[];
  /** for a well-known shop, null if there is no suggestion. It counts only once it is confirmed */
  suggestedCategoryId: number | null;
}

export type LineTransaction = Pick<Transaction, 'id' | 'day' | 'startedAt' | 'amount' | 'fee' | 'currency' | 'accountName' | 'balanceAfter' | 'pocket'>;

export interface Uncategorised {
  /** the one with the most transactions first */
  lines: Line[];
  /** how many are in no line, so they can only be categorised one by one */
  others: number;
}

/** Null where there is no limit. Days are yyyy-MM-dd. */
export interface Scope {
  from: string | null;
  to: string | null;
  account: number | null;
}

/** Either a category or 'each time'. */
export type Choice = { categoryId: number; investedIn: InvestmentAccount | null } | { decideEachTime: true };

/** What was there before a choice. Only the server looks into it. */
export type Before = Readonly<Record<string, unknown>>;

export interface Remembered {
  id: number;
  rememberedBy: RememberedBy;
  shop: string | null;
  partner: string | null;
  /** null for anything but a kind */
  kind: Transaction['kind'] | null;
  /** null if the user decides each time */
  categoryId: number | null;
  investedIn: InvestmentAccount | null;
  decideEachTime: boolean;
  transactions: number;
  /** of the newest transaction, null if there is none */
  lastDay: string | null;
  lastAmount: number | null;
  lastCurrency: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class SortOutService {
  private readonly url = environment.apiBaseUrl;
  private readonly http = inject(HttpClient);

  uncategorised(scope: Scope): Observable<Uncategorised> {
    let params = new HttpParams();
    Object.entries(scope).filter(([, value]) => value !== null).forEach(([name, value]) => params = params.set(name, value));
    return this.http.get<Uncategorised>(`${this.url}/uncategorised`, {params});
  }

  /**
   * @param transactionIds one transaction of each line
   * @param onlyThese for these transactions instead of their lines, and nothing is remembered
   * @returns what undoes it
   */
  choose(transactionIds: number[], choice: Choice, onlyThese = false): Observable<Before> {
    return this.http.put<Before>(`${this.url}/uncategorised`, {transactionIds, ...choice, onlyThese});
  }

  /** Each line gets the category that is suggested for it. */
  confirmSuggestions(transactionIds: number[]): Observable<Before> {
    return this.http.put<Before>(`${this.url}/uncategorised`, {transactionIds, suggested: true});
  }

  undo(before: Before): Observable<void> {
    return this.http.put<void>(`${this.url}/uncategorised/undo`, before);
  }

  remembered(): Observable<Remembered[]> {
    return this.http.get<Remembered[]>(`${this.url}/remembered-categories`);
  }

  change(id: number, choice: Choice): Observable<void> {
    return this.http.put<void>(`${this.url}/remembered-categories/${id}`, choice);
  }

  forget(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/remembered-categories/${id}`);
  }
}
