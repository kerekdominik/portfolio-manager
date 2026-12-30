import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface BankAccount {
  id: number;
  currency: string;
  name: string;
  joint: boolean;
  /** the last balance outside the pockets, null if nothing is saved */
  available: number | null;
  /** the last balance of all pockets together, null if there are none */
  inPockets: number | null;
  pockets: Pocket[];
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
  kind: 'CARD' | 'TRANSFER' | 'EXCHANGE';
  /** null for anything but a card payment */
  shop: string | null;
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
}

export interface TransactionPage {
  transactions: Transaction[];
  more: boolean;
}

export interface StatementRow {
  day: string;
  text: string;
  amount: number;
  fee: number;
  status: 'NEW' | 'SAVED' | 'SKIPPED';
}

/** The rows of one account, which has one currency. */
export interface StatementSection {
  currency: string;
  /** the account the rows were compared with, null if none was chosen or recognised */
  accountId: number | null;
  parts: StatementPart[];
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

  /** @param account null for all accounts */
  transactions(page: number, account: number | null): Observable<TransactionPage> {
    let params = new HttpParams().set('page', page);
    if (account !== null) {
      params = params.set('account', account);
    }
    return this.http.get<TransactionPage>(`${this.url}/transactions`, {params});
  }

  /** Saves nothing. */
  preview(file: File, choices: AccountChoice[]): Observable<StatementSection[]> {
    return this.http.post<{ sections: StatementSection[] }>(`${this.url}/statements/preview`, form(file, choices)).pipe(
      map(preview => preview.sections)
    );
  }

  /**
   * @param confirmed save it although its balances do not add up
   * @returns how many transactions were added
   */
  save(file: File, choices: AccountChoice[], confirmed: boolean): Observable<number> {
    const params = confirmed ? {confirmed} : undefined;
    return this.http.post<{ saved: number }>(`${this.url}/statements`, form(file, choices), {params}).pipe(
      map(result => result.saved)
    );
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

  /** Deletes its transactions as well. */
  deleteAccount(accountId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/bank-accounts/${accountId}`);
  }
}

function form(file: File, choices: AccountChoice[]): FormData {
  const data = new FormData();
  data.append('file', file);
  data.append('choices', new Blob([JSON.stringify(choices)], {type: 'application/json'}));
  return data;
}
