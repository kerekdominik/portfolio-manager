import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { QuantityChange } from './quantity-change';
import { ApiMessage } from './api-message';
import { environment } from '../../../environments/environment';

/** A purchase as the server returns it. */
export interface Stock {
  id: number;
  symbol: string;
  name: string;
  exchange: string;
  quantity: number;
  currentPrice: number;
  price: number;
  purchaseDate: string;
  groupName?: string | null;
  /** the money came from a bank account that is not in the app */
  paidFromOutside?: boolean;
}

/** What the server takes to add or change a purchase. */
export interface StockRequest {
  symbol: string;
  name: string;
  exchange: string;
  quantity: number;
  price: number;
  purchaseDate: string;
  /** '' means no group */
  groupId?: number | '';
  paidFromOutside: boolean;
}

export interface StockListItem {
  symbol: string;
  name: string;
  exchange: string;
}

@Injectable({
  providedIn: 'root'
})
export class StockService {
  private readonly baseUrl = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  getAllStockNames(): Observable<StockListItem[]> {
    return this.http.get<StockListItem[]>(`${this.baseUrl}/stock/list`);
  }

  getAllStocks(): Observable<Stock[]> {
    return this.http.get<Stock[]>(`${this.baseUrl}/stock`);
  }

  createStock(stock: StockRequest): Observable<ApiMessage> {
    return this.http.post<ApiMessage>(`${this.baseUrl}/stock`, stock);
  }

  updateStock(id: number, stock: StockRequest & { change?: QuantityChange }): Observable<ApiMessage> {
    return this.http.put<ApiMessage>(`${this.baseUrl}/stock/${id}`, stock);
  }

  deleteStock(id: number, change: QuantityChange): Observable<ApiMessage> {
    return this.http.delete<ApiMessage>(`${this.baseUrl}/stock/${id}`, {body: change});
  }
}
