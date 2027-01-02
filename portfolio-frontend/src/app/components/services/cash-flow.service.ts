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
  /** how many the user has excluded, so that they are only in the net worth, or in the balance of joint accounts */
  excluded: number;
  /** the day of the last known rate, if it is too old for some of the amounts */
  oldRateDay: string | null;
  /** all accounts of the view, also if one was chosen */
  accounts: AccountData[];
  incomplete: { accountId: number; months: string[] }[];
  /** up to six until the end of the period, the oldest first */
  months: MonthFlow[];
  /** null unless the period is one month of the calendar */
  changes: Changes | null;
  /** whether there is a view of a joint account */
  hasJointAccount: boolean;
  /** null for personal accounts */
  contributions: Contributions | null;
  /** null for personal accounts */
  balance: Balance | null;
  /** null for joint accounts, and if one account was chosen */
  netWorth: NetWorth | null;
}

/** What is at the bank and in the portfolio. Amounts are null if a balance or an exchange rate is not known. */
export interface NetWorth {
  /** the last one of the period, or today if that is earlier */
  day: string;
  /** null also before the first saved day, like the portfolio */
  total: number | null;
  cash: number | null;
  portfolio: number | null;
  /** uninvested money in Manual. Like the next two, null before the first saved day */
  brokerCash: number | null;
  /** sent to an investment account that has no data in the app */
  onTheWay: number | null;
  /** paid for purchases that are not in the bank data yet, so it is not in the total */
  notInBank: number | null;
  /** without what is newly tracked or was moved out */
  gain: number | null;
  /** the gain is the change in cash and what was invested, because the period starts before the first saved day */
  marketGainsMissing: boolean;
  /** the first saved day, null if there is none */
  portfolioSince: string | null;
  newlyTracked: number | null;
  movedOut: number | null;
  /** what left one account in the app and is not on the other one yet, less than zero if it only arrived */
  betweenAccounts: number | null;
  /** how many holdings are in no figure */
  withoutPrice: number;
  /** the day of the last known rate, if it is too old for the day */
  oldRateDay: string | null;
  /** how many months the cash lasts at the average money out of the last full months */
  runway: { months: number; fullMonths: number } | null;
  /** up to six until the end of the period, the oldest first */
  months: { month: string; cash: number | null; portfolio: number | null; inTransit: number | null; complete: boolean }[];
}

/** What was paid into joint accounts. It is part of the money in, but no income. */
export interface Contributions {
  /** less what went back to them, so it can be negative */
  byUser: number;
  /** all others together */
  byOthers: number;
}

export interface Balance {
  /** null if the balance or the exchange rate of an account is not known */
  amount: number | null;
  accounts: AccountBalance[];
}

export interface AccountBalance {
  accountId: number;
  /** the last one with data, null without a statement */
  day: string | null;
  /** in the currency of the account, null if it is not known */
  amount: number | null;
  /** in the main currency, null if the amount or the exchange rate is not known */
  converted: number | null;
}

export interface MonthFlow {
  /** yyyy-MM */
  month: string;
  moneyIn: number;
  moneyOut: number;
  complete: boolean;
  /** how many transactions are in no figure */
  leftOut: number;
  /** null for personal accounts */
  contributions: Contributions | null;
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
  /** with its subcategories. Negative if more was given back than spent, or than came in */
  amount: number;
  /** what is in the category itself. Only for this part is the category fixed or flexible */
  own: number;
  /** those with transactions, the largest first */
  subcategories: SubcategoryAmount[];
}

export interface SubcategoryAmount extends Pick<Category, 'id' | 'name' | 'fixed'> {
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
  /** null for all accounts of the view */
  accountName: string | null;
  /** the whole one, also if the payments are of one of its subcategories. Amounts are of all payments, not only of those on this page */
  category: CategoryAmount;
  /** the one the payments are of, also if it has none. Null if they are of the whole category */
  subcategory: SubcategoryAmount | null;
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
   * @param account null for all accounts of the view
   * @param joint whether it is of joint accounts instead of personal ones
   */
  get(days: Days, account: number | null, joint: boolean): Observable<CashFlow> {
    return this.http.get<CashFlow>(this.url, {params: paramsOf(days, account, joint)});
  }

  /** Of a category of income or spending, for the same days, account and view as the cash flow. */
  payments(category: number, days: Days, account: number | null, joint: boolean, page: number): Observable<CategoryPayments> {
    return this.http.get<CategoryPayments>(`${this.url}/categories/${category}`, {params: paramsOf(days, account, joint).set('page', page)});
  }
}

function paramsOf(days: Days, account: number | null, joint: boolean): HttpParams {
  let params = new HttpParams();
  if (days) {
    params = params.set('from', days.from).set('to', days.to);
  }
  if (account !== null) {
    params = params.set('account', account);
  }
  return joint ? params.set('joint', true) : params;
}
