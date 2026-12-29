import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/envrionment.dev';

export interface Crypto {
  id: string;
  coinId?: string;
  name: string;
  symbol: string;
  quantity: number;
  currentPrice: number;
  price: number;
  purchaseDate: string;
  groupId?: number;
  groupName?: string;
}

@Injectable({
  providedIn: 'root'
})
export class CryptoService {
  private readonly baseUrl = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  getAllCryptoNames(): Observable<{ id: string; name: string; symbol: string }[]> {
    return this.http.get<{ id: string; name: string; symbol: string }[]>(`${this.baseUrl}/crypto/list`);
  }

  getAllCryptos(): Observable<Crypto[]> {
    return this.http.get<Crypto[]>(`${this.baseUrl}/crypto`);
  }

  createCrypto(crypto: Crypto): Observable<Crypto> {
    return this.http.post<Crypto>(`${this.baseUrl}/crypto`, crypto);
  }

  updateCrypto(id: string, crypto: Crypto): Observable<Crypto> {
    return this.http.put<Crypto>(`${this.baseUrl}/crypto/${id}`, crypto);
  }

  deleteCrypto(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/crypto/${id}`);
  }
}
