import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export const CATEGORY_TYPES = ['INCOME', 'SPENDING', 'INVESTING', 'TRANSFER'] as const;
export type CategoryType = typeof CATEGORY_TYPES[number];
/** Where money that was invested went. */
export const INVESTMENT_ACCOUNTS = ['IBKR', 'MANUAL'] as const;
export type InvestmentAccount = typeof INVESTMENT_ACCOUNTS[number];
export type StandardCategory = 'SALARY' | 'OTHER_INCOME' | 'HOUSING' | 'GROCERIES' | 'EATING_OUT' | 'TRANSPORT' | 'SHOPPING'
  | 'SUBSCRIPTIONS' | 'HEALTH' | 'OTHER' | 'JOINT_ACCOUNT' | 'INVESTING' | 'OWN_TRANSFER';

export interface Category {
  id: number;
  /** null for a default category */
  name: string | null;
  /** which default category it is, null for one of the user's own */
  standard: StandardCategory | null;
  type: CategoryType;
  /** for spending only */
  fixed: boolean;
  /** how many transactions have it, without those of its subcategories */
  transactions: number;
  /** the category it is a subcategory of, null for a category */
  parentId: number | null;
}

export interface CategoryRequest {
  name: string;
  type: CategoryType;
  fixed: boolean;
  /** the category it belongs to, null for a category of its own */
  parentId: number | null;
}

@Injectable({
  providedIn: 'root'
})
export class CategoryService {
  private readonly url = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  /** Each category is followed by its subcategories. */
  list(): Observable<Category[]> {
    return this.http.get<Category[]>(`${this.url}/categories`);
  }

  create(category: CategoryRequest): Observable<Category> {
    return this.http.post<Category>(`${this.url}/categories`, category);
  }

  update(id: number, category: CategoryRequest): Observable<void> {
    return this.http.put<void>(`${this.url}/categories/${id}`, category);
  }

  /** @param moveTo the category its transactions get, null if it has none */
  delete(id: number, moveTo: number | null): Observable<void> {
    return this.http.delete<void>(`${this.url}/categories/${id}`, {params: moveTo === null ? {} : {moveTo}});
  }

  /**
   * @param all also for all others of the same shop, partner or kind, past and future
   * @param investedIn for an investing category only
   * @returns the ids of the transactions that have the category now
   */
  correct(transactionId: number, categoryId: number, all: boolean, investedIn: InvestmentAccount | null): Observable<number[]> {
    return this.http.put<{ changed: number[] }>(`${this.url}/transactions/${transactionId}/category`, {categoryId, all, investedIn}).pipe(
      map(({changed}) => changed)
    );
  }
}
