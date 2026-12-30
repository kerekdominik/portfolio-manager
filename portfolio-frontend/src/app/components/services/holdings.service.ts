import { Injectable } from '@angular/core';
import { forkJoin, map, Observable } from 'rxjs';
import { CurrencyService } from '../../core/services/currency.service';
import { Crypto, CryptoService } from './crypto.service';
import { Stock, StockService } from './stock.service';
import { Lot } from './holdings';

@Injectable({
  providedIn: 'root'
})
export class HoldingsService {
  constructor(private readonly stocks: StockService, private readonly cryptos: CryptoService,
              private readonly currencies: CurrencyService) {}

  /** Every purchase in the portfolio, stocks and coins together, in the main currency. */
  getLots(): Observable<Lot[]> {
    return forkJoin([this.stocks.getAllStocks(), this.cryptos.getAllCryptos(), this.currencies.load()]).pipe(
      map(([stocks, cryptos]) => [
        ...stocks.map(stock => ({...this.converted(stock), kind: 'stock' as const, key: stock.symbol})),
        ...cryptos.map(crypto => ({...this.converted(crypto), kind: 'crypto' as const, key: crypto.coinId}))
      ])
    );
  }

  private converted<P extends Stock | Crypto>(purchase: P) {
    return {
      ...purchase,
      price: this.currencies.convert(purchase.price),
      currentPrice: this.currencies.convert(purchase.currentPrice),
      purchase
    };
  }
}
