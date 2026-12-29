import { Injectable } from '@angular/core';
import { forkJoin, map, Observable } from 'rxjs';
import { CryptoService } from './crypto.service';
import { StockService } from './stock.service';
import { Lot } from './holdings';

@Injectable({
  providedIn: 'root'
})
export class HoldingsService {
  constructor(private readonly stocks: StockService, private readonly cryptos: CryptoService) {}

  /** Every purchase in the portfolio, stocks and coins together. */
  getLots(): Observable<Lot[]> {
    return forkJoin([this.stocks.getAllStocks(), this.cryptos.getAllCryptos()]).pipe(
      map(([stocks, cryptos]) => [
        ...stocks.map(stock => ({...stock, kind: 'stock' as const, key: stock.symbol})),
        ...cryptos.map(crypto => ({...crypto, kind: 'crypto' as const, key: crypto.coinId!}))
      ])
    );
  }
}
