import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { InvestmentAccount } from './category.service';
import { environment } from '../../../environments/environment';

export type Bank = 'REVOLUT' | 'OTP';

export interface BankAccount {
  id: number;
  bank: Bank;
  currency: string;
  name: string;
  joint: boolean;
  /** the last balance outside the pockets, null if nothing is saved */
  available: number | null;
  /** the last balance of all pockets together, null if there are none */
  inPockets: number | null;
  pockets: Pocket[];
  /** where the balance the user confirmed was not the expected one: neither income nor spending */
  differences: { day: string; amount: number }[];
}

/** Money set aside inside an account. */
export interface Pocket {
  id: number;
  name: string;
  /** others put money in and take it out as well */
  shared: boolean;
}

/** Amounts are in the currency of the account, not in the main currency. */
export interface Transaction {
  id: number;
  day: string;
  /** when it was made, in the time of the bank */
  startedAt: string;
  /** null for OTP, whose statements have no balances */
  balanceAfter: number | null;
  kind: 'CARD' | 'TRANSFER' | 'EXCHANGE' | 'CASH' | 'FEE' | 'INTEREST';
  /** null for anything but a card payment */
  shop: string | null;
  /** the short name of the other side of a transfer, or the full one of a company. Null if it is not known, and if others paid into a joint account */
  partner: string | null;
  amount: number;
  fee: number;
  currency: string;
  accountName: string;
  /** it changed the balance of the pockets only */
  inPockets: boolean;
  /** null if no money was moved to, from or between the user's pockets */
  move: 'TO_POCKET' | 'FROM_POCKET' | 'BETWEEN_POCKETS' | null;
  /** null if the pocket is not known or there is none */
  pocket: string | null;
  madeByOther: boolean;
  /** the user said so, otherwise the pocket and who made it are worked out from the statement */
  confirmed: boolean;
  /** null if it has none yet */
  categoryId: number | null;
  /** what others can get the same category by, null if nothing */
  rememberedBy: RememberedBy | null;
  /** the user said that its shop or partner gets no category by itself */
  decideEachTime: boolean;
  /** for an investing category, null if the user was not asked yet */
  investedIn: InvestmentAccount | null;
  pair: TransferPair | null;
  /** why an own transfer has no pair, null for anything else */
  missingSide: 'OUTSIDE' | 'NOT_UPLOADED' | null;
  /** Who paid it into a joint account. NONE if its category counts, null if the user cannot say so */
  contribution: 'BY_USER' | 'BY_OTHERS' | 'NONE' | null;
  /** the user keeps it out of the figures of the cash flow */
  excluded: boolean;
  /** the payment this money was paid back for, which gives it its category. Null if there is none */
  paidBackFor: BillPayment | null;
  /** how much was paid back for this payment, null if nothing was */
  paidBack: number | null;
}

/** A payment that money was paid back for, or can be. */
export interface BillPayment {
  transactionId: number;
  day: string;
  kind: Transaction['kind'];
  shop: string | null;
  /** the short name of who received a transfer */
  partner: string | null;
  /** less than zero, in the currency of the money paid back */
  amount: number;
}

export interface PaymentsToChoose {
  /** how many before the money was received are searched */
  days: number;
  /** those it is an equal share of, the nearest first */
  likely: BillPayment[];
  /** the newest first */
  others: BillPayment[];
}

/** The other side of money moved between two accounts of the user. */
export interface TransferPair {
  /** what it is for the account it is shown on: a contribution is seen from the joint account */
  type: 'OWN_TRANSFER' | 'JOINT_ACCOUNT' | 'CONTRIBUTION';
  accountName: string;
  day: string;
  /** null if the other side is in the same file */
  transactionId: number | null;
  /** its number in the same file, null if it is saved */
  row: number | null;
}

/** A pair of the preview that the user does not want, by the number of its row and its other side. */
export interface UndonePair {
  row: number;
  transactionId?: number;
  otherRow?: number;
}

/** Money sent to a partner and money received from them are remembered separately. */
export type RememberedBy = 'SHOP' | 'PARTNER_SENT' | 'PARTNER_RECEIVED' | 'KIND';

export interface TransactionPage {
  transactions: Transaction[];
  more: boolean;
  /** how many there are on all pages */
  found: number;
  /** what money received was probably paid back for, by its id and the nearest first */
  suggestedPayments: Record<number, BillPayment[]>;
}

export const TRANSACTION_ORDERS = ['NEWEST', 'OLDEST', 'LARGEST', 'SMALLEST'] as const;
/** By the day, or by the amount without its sign in the main currency. */
export type TransactionOrder = typeof TRANSACTION_ORDERS[number];

/** Which transactions are listed and in which order. What is null leaves none out. */
export interface TransactionFilter {
  account: number | null;
  /** only those that need a category */
  withoutCategory: boolean;
  /** the first day, yyyy-MM-dd */
  from: string | null;
  /** the last day */
  to: string | null;
  category: number | null;
  direction: 'IN' | 'OUT' | null;
  /** without the sign, in the currency of the account */
  smallest: number | null;
  largest: number | null;
  /** only those the user has excluded from the figures */
  excluded: boolean;
  sort: TransactionOrder;
}

export const ALL_TRANSACTIONS: TransactionFilter = {
  account: null, withoutCategory: false, from: null, to: null, category: null, direction: null, smallest: null, largest: null, excluded: false, sort: 'NEWEST'
};

/** Only what differs from the list of all. The address of the page has the same names as that of the server. */
export function paramsOf(filter: TransactionFilter): Record<string, string | number | boolean> {
  return Object.fromEntries(Object.entries(filter).filter(([name, value]) => value !== ALL_TRANSACTIONS[name as keyof TransactionFilter]));
}

/** What the user searches for. */
export interface SearchText {
  text: string;
  /** the ids of those with the text in their name, because the server does not know the names of the default ones */
  categories: number[];
}

export interface StatementRow {
  /** its place in the file */
  number: number;
  day: string;
  startedAt: string;
  balanceAfter: number | null;
  text: string;
  amount: number;
  fee: number;
  status: 'NEW' | 'SAVED' | 'SKIPPED';
  /** it is new and not a move to or from a pocket */
  categorisable: boolean;
  /** it is money paid into a joint account, which needs no category */
  paidIn: boolean;
  /** the category remembered for it */
  categoryId: number | null;
  /** for a well-known shop without a remembered category, null if there is no suggestion */
  suggestedCategoryId: number | null;
  rememberedBy: RememberedBy | null;
  /** rows with the same number are of the same shop, partner or kind, null if that is not known */
  same: number | null;
  /** the user said that its shop or partner gets no category by itself */
  decideEachTime: boolean;
  /** remembered with an investing category */
  investedIn: InvestmentAccount | null;
  pair: TransferPair | null;
}

/** The rows of one account, which has one currency. */
export interface StatementSection {
  bank: Bank;
  currency: string;
  /** the account the rows were compared with, null if none was chosen or recognised */
  accountId: number | null;
  /** the day whose closing balance the user has to give, null if the statement has balances */
  balanceDay: string | null;
  /** the statement was exported after that day, otherwise the balance at the export is meant */
  dayOver: boolean;
  /** what that balance should be, null if it cannot be known */
  expectedBalance: number | null;
  parts: StatementPart[];
}

export interface SavedStatement {
  /** how many transactions were added */
  saved: number;
  /** how many saved earlier got the name of their partner */
  named: number;
}

export interface StatementPreview {
  /** the file was filtered by more than its dates */
  rowsMayBeMissing: boolean;
  /** how many transactions saved earlier would get the name of their partner */
  withoutName: number;
  sections: StatementSection[];
}

/** Rows with a balance of their own: Current, or Savings for the pockets. */
export interface StatementPart {
  product: string;
  /** the index of the first row whose balance does not follow from the row before, null if all do */
  brokenRow: number | null;
  /** false if the balances do not fit to those saved for the account */
  continues: boolean;
  rows: StatementRow[];
}

/** One upload into one account. */
export interface StatementImport {
  id: number;
  accountId: number;
  importedAt: string;
  firstDay: string;
  lastDay: string;
  /** how many transactions it added */
  rowCount: number;
}

/** Either an existing account or the name of a new one. */
export interface AccountChoice {
  currency: string;
  accountId?: number;
  newName?: string;
  joint?: boolean;
  /** only for a statement without balances */
  balance?: number;
}

/** A category chosen for a row of a statement, by the number of the row. */
export interface RowCategory {
  row: number;
  categoryId: number;
  /** also for all others of the same shop, partner or kind, past and future */
  all: boolean;
  /** for an investing category only */
  investedIn: InvestmentAccount | null;
  /** it was suggested and the user left it */
  suggested?: true;
}

@Injectable({
  providedIn: 'root'
})
export class StatementService {
  private readonly url = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  accounts(): Observable<BankAccount[]> {
    return this.http.get<BankAccount[]>(`${this.url}/bank-accounts`);
  }

  /** @param search null for all. Sent in the body, because addresses are written to logs and it can be a name */
  transactions(page: number, filter: TransactionFilter, search: SearchText | null): Observable<TransactionPage> {
    const params = {page, ...paramsOf(filter)};
    return search ? this.http.post<TransactionPage>(`${this.url}/transactions/search`, search, {params})
      : this.http.get<TransactionPage>(`${this.url}/transactions`, {params});
  }

  /** Saves nothing. */
  preview(file: File, choices: AccountChoice[], undonePairs: UndonePair[]): Observable<StatementPreview> {
    return this.http.post<StatementPreview>(`${this.url}/statements/preview`, form(file, choices, undonePairs));
  }

  /**
   * @param confirmed save it although its balances do not add up
   * @returns how many transactions were added
   */
  save(file: File, choices: AccountChoice[], categories: RowCategory[], undonePairs: UndonePair[], confirmed: boolean): Observable<SavedStatement> {
    const data = form(file, choices, undonePairs);
    data.append('categories', json(categories));
    const params = confirmed ? {confirmed} : undefined;
    return this.http.post<SavedStatement>(`${this.url}/statements`, data, {params});
  }

  /** The imports of all accounts, newest first. */
  imports(): Observable<StatementImport[]> {
    return this.http.get<StatementImport[]>(`${this.url}/statements`);
  }

  undo(importId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/statements/${importId}`);
  }

  share(pocketId: number, shared: boolean): Observable<void> {
    return this.http.put<void>(`${this.url}/pockets/${pocketId}`, {shared});
  }

  /** @param name the pocket the transaction belongs to, null if it is not known */
  correct(transactionId: number, name: string | null, madeByOther: boolean): Observable<void> {
    return this.http.put<void>(`${this.url}/transactions/${transactionId}/pocket`, {name, madeByOther});
  }

  /** @param byUser whether the user paid the money into the joint account. If someone else did, it loses its category as well. Answers with the transaction as it is now */
  markContribution(transactionId: number, byUser: boolean): Observable<Transaction> {
    return this.http.put<Transaction>(`${this.url}/transactions/${transactionId}/contribution`, {byUser});
  }

  /** Keeps it out of the figures of the cash flow, or includes it again. Answers with the transaction as it is now */
  exclude(transactionId: number, excluded: boolean): Observable<Transaction> {
    return this.http.put<Transaction>(`${this.url}/transactions/${transactionId}/excluded`, {excluded});
  }

  /** The payments that money received can be paid back for. */
  paymentsFor(transactionId: number): Observable<PaymentsToChoose> {
    return this.http.get<PaymentsToChoose>(`${this.url}/transactions/${transactionId}/payments`);
  }

  /** Says which payment the money was paid back for. */
  linkPayment(transactionId: number, paymentId: number): Observable<void> {
    return this.http.put<void>(`${this.url}/transactions/${transactionId}/paid-back-for`, {paymentId});
  }

  unlinkPayment(transactionId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/transactions/${transactionId}/paid-back-for`);
  }

  /** No payment is suggested for the money any more. */
  declineSplit(transactionId: number): Observable<void> {
    return this.http.put<void>(`${this.url}/transactions/${transactionId}/split-declined`, null);
  }

  /** The two sides are not paired again. */
  undoPair(transactionId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/transactions/${transactionId}/pair`);
  }

  /** Deletes its transactions as well. */
  deleteAccount(accountId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/bank-accounts/${accountId}`);
  }
}

function form(file: File, choices: AccountChoice[], undonePairs: UndonePair[]): FormData {
  const data = new FormData();
  data.append('file', file);
  data.append('choices', json(choices));
  data.append('undonePairs', json(undonePairs));
  return data;
}

function json(content: unknown): Blob {
  return new Blob([JSON.stringify(content)], {type: 'application/json'});
}
