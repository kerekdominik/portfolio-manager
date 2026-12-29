import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/envrionment.dev';

export type AssetType = 'STOCK' | 'CRYPTOCURRENCY';

export interface WatchedAsset {
  id: number;
  type: AssetType;
  externalId: string;
  name: string;
  symbol: string;
  /** null while no price is known */
  price: number | null;
  priceDate: string | null;
  ytdPercent: number | null;
}

@Injectable({
  providedIn: 'root'
})
export class WatchlistService {
  private readonly url = `${environment.apiBaseUrl}/watchlist`;

  constructor(private readonly http: HttpClient) {}

  list(): Observable<WatchedAsset[]> {
    return this.http.get<WatchedAsset[]>(this.url);
  }

  add(type: AssetType, externalId: string): Observable<WatchedAsset> {
    return this.http.post<WatchedAsset>(this.url, {type, externalId});
  }

  remove(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
