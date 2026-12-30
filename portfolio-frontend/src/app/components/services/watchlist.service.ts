import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { forkJoin, map, Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CurrencyService } from '../../core/services/currency.service';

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

  constructor(private readonly http: HttpClient, private readonly currencies: CurrencyService) {}

  /** The followed assets, with their prices in the main currency. */
  list(): Observable<WatchedAsset[]> {
    return forkJoin([this.http.get<WatchedAsset[]>(this.url), this.currencies.load()]).pipe(
      map(([assets]) => assets.map(asset => ({
        ...asset, price: asset.price === null ? null : this.currencies.convert(asset.price)
      })))
    );
  }

  add(type: AssetType, externalId: string): Observable<WatchedAsset> {
    return this.http.post<WatchedAsset>(this.url, {type, externalId});
  }

  remove(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
