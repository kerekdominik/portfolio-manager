import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { QuantityChange } from './quantity-change';
import { ApiMessage } from './api-message';
import { environment } from '../../../environments/environment';

/** A purchase as the server returns it. */
export interface Crypto {
  id: number;
  coinId: string;
  name: string;
  symbol: string;
  quantity: number;
  currentPrice: number;
  price: number;
  purchaseDate: string;
  groupName?: string | null;
  /** the money came from a bank account that is not in the app */
  paidFromOutside?: boolean;
}

/** What the server takes to add or change a purchase. */
export interface CryptoRequest {
  /** the CoinGecko coin id, not the id of the purchase */
  id: string;
  quantity: number;
  price: number;
  purchaseDate: string;
  /** '' means no group */
  groupId?: number | '';
  paidFromOutside: boolean;
}

export interface CryptoListItem {
  id: string;
  name: string;
  symbol: string;
}

@Injectable({
  providedIn: 'root'
})
export class CryptoService {
  private readonly baseUrl = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  getAllCryptoNames(): Observable<CryptoListItem[]> {
    return this.http.get<CryptoListItem[]>(`${this.baseUrl}/crypto/list`);
  }

  getAllCryptos(): Observable<Crypto[]> {
    return this.http.get<Crypto[]>(`${this.baseUrl}/crypto`);
  }

  createCrypto(crypto: CryptoRequest): Observable<ApiMessage> {
    return this.http.post<ApiMessage>(`${this.baseUrl}/crypto`, crypto);
  }

  updateCrypto(id: number, crypto: CryptoRequest & { change?: QuantityChange }): Observable<ApiMessage> {
    return this.http.put<ApiMessage>(`${this.baseUrl}/crypto/${id}`, crypto);
  }

  deleteCrypto(id: number, change: QuantityChange): Observable<ApiMessage> {
    return this.http.delete<ApiMessage>(`${this.baseUrl}/crypto/${id}`, {body: change});
  }
}
