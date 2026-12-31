import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Category } from './category.service';
import { Transaction } from './statement.service';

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

/** The payments that make up the figure of a category. */
export interface CategoryPayments {
  from: string;
  to: string;
  currency: string;
  /** null for all personal accounts */
  accountName: string | null;
  /** its amount is of all payments, not only of those on this page */
  category: CategoryAmount;
  /** the average of the complete ones of the three months before. Null if there is nothing to compare with */
  usual: { months: string[]; amount: number } | null;
  /** up to six until the end of the period, the oldest first */
  months: { month: string; amount: number; complete: boolean; leftOut: number }[];
  /** the months of the period that the data of an account does not have all of */
  incomplete: { accountName: string; months: string[] }[];
  /** how many are not in the amount because no exchange rate is known */
  withoutRate: number;
  /** the day of the last known rate, if it is too old for some of the payments */
  oldRateDay: string | null;
  /** newest first */
  payments: Payment[];
  more: boolean;
}

export interface Payment {
  transaction: Transaction;
  /** its amount in the main currency, null without an exchange rate */
  converted: number | null;
}

/** Null for the month of the newest data. */
export type Days = { from: string; to: string } | null;

@Injectable({
  providedIn: 'root'
})
export class CashFlowService {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiBaseUrl}/cashflow`;

  /**
   * @param days null for the month of the newest data
   * @param account null for all personal accounts
   */
  get(days: Days, account: number | null): Observable<CashFlow> {
    return this.http.get<CashFlow>(this.url, {params: paramsOf(days, account)});
  }

  /** Of a category of income or spending, for the same days and account as the cash flow. */
  payments(category: number, days: Days, account: number | null, page: number): Observable<CategoryPayments> {
    return this.http.get<CategoryPayments>(`${this.url}/categories/${category}`, {params: paramsOf(days, account).set('page', page)});
  }
}

function paramsOf(days: Days, account: number | null): HttpParams {
  let params = new HttpParams();
  if (days) {
    params = params.set('from', days.from).set('to', days.to);
  }
  return account === null ? params : params.set('account', account);
}
