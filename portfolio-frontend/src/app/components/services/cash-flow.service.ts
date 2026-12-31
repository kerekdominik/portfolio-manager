import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Category } from './category.service';

/** All amounts are in the main currency, converted by the server. Days are yyyy-MM-dd. */
export interface CashFlow {
  from: string;
  to: string;
  currency: string;
  /** how many there are in the period, also those in no figure */
  transactions: number;
  moneyIn: number;
  /** fees included */
  moneyOut: number;
  saved: number;
  /** 0.25 for a quarter of the money in, null without income */
  savingsRate: number | null;
  invested: number;
  fees: number;
  /** the largest first */
  spending: CategoryAmount[];
  /** the largest first */
  income: CategoryAmount[];
  /** how many transactions are in no figure because they have no category */
  withoutCategory: number;
  /** the money in and out of those, fees included */
  uncategorisedIn: number;
  uncategorisedOut: number;
  /** how many are in no figure because no exchange rate is known */
  withoutRate: number;
  /** the day of the last known rate, if it is too old for some of the amounts */
  oldRateDay: string | null;
  /** all personal accounts, also if one was chosen */
  accounts: AccountData[];
  incomplete: { accountId: number; months: string[] }[];
  /** up to six until the end of the period, the oldest first */
  months: MonthFlow[];
  /** null unless the period is one month of the calendar */
  changes: Changes | null;
}

export interface MonthFlow {
  /** yyyy-MM */
  month: string;
  moneyIn: number;
  moneyOut: number;
  complete: boolean;
  /** how many transactions are in no figure */
  leftOut: number;
}

export interface Changes {
  /** the complete ones of the three before, yyyy-MM. The average is of these */
  months: string[];
  /** how many transactions of the month and those compared with are in no figure */
  leftOut: number;
  /** the largest difference first */
  categories: CategoryChange[];
}

export interface CategoryChange extends Pick<Category, 'id' | 'name' | 'standard'> {
  amount: number;
  /** the average of the months before */
  usual: number;
}

export interface CategoryAmount extends Pick<Category, 'id' | 'name' | 'standard' | 'fixed'> {
  /** negative if more was given back than spent, or than came in */
  amount: number;
}

export interface AccountData {
  id: number;
  name: string;
  currency: string;
  /** null without a statement */
  dataFrom: string | null;
  dataUntil: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class CashFlowService {
  private readonly http = inject(HttpClient);

  /**
   * @param days null for the month of the newest data
   * @param account null for all personal accounts
   */
  get(days: { from: string; to: string } | null, account: number | null): Observable<CashFlow> {
    let params = new HttpParams();
    if (days) {
      params = params.set('from', days.from).set('to', days.to);
    }
    if (account !== null) {
      params = params.set('account', account);
    }
    return this.http.get<CashFlow>(`${environment.apiBaseUrl}/cashflow`, {params});
  }
}
