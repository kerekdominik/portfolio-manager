import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { DailyCryptoPricesComponent } from './daily-crypto-prices/daily-crypto-prices.component';
import { HoldingsService } from '../services/holdings.service';
import { byAsset, byGroup, GroupTotals, Holding, Lot, totals, Totals } from '../services/holdings';
import { SignedPipe } from '../services/signed.pipe';

interface Overview {
  total: Totals;
  stocks: Totals;
  crypto: Totals;
  holdings: Holding[];
  /** The same assets, best gain first, with the bar length as a share of the largest gain or loss. */
  gains: (Holding & { bar: number })[];
  stockShare: number;
  groups: GroupTotals[];
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CurrencyPipe, DecimalPipe, RouterLink, MatProgressSpinner, DailyCryptoPricesComponent, SignedPipe],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit {
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  overview?: Overview;

  private readonly holdingsService = inject(HoldingsService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    this.holdingsService.getLots().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: lots => {
        this.state = lots.length ? 'ready' : 'empty';
        this.overview = this.summarise(lots);
      },
      error: err => {
        console.error('Failed to load the portfolio', err);
        this.state = 'error';
      }
    });
  }

  private summarise(lots: Lot[]): Overview {
    const holdings = byAsset(lots);
    const total = totals(lots);
    const stocks = totals(lots.filter(lot => lot.kind === 'stock'));
    const largest = Math.max(...holdings.map(holding => Math.abs(holding.gain)), 1);
    return {
      total,
      stocks,
      crypto: totals(lots.filter(lot => lot.kind === 'crypto')),
      holdings,
      gains: [...holdings]
        .sort((a, b) => b.gain - a.gain)
        .map(holding => ({...holding, bar: Math.abs(holding.gain) / largest * 100})),
      stockShare: total.value ? Math.round(stocks.value / total.value * 100) : 0,
      groups: byGroup(lots)
    };
  }
}
