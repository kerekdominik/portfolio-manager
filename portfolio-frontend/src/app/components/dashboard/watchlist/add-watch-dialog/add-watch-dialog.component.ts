import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatDialogActions, MatDialogClose, MatDialogContent, MatDialogRef, MatDialogTitle } from '@angular/material/dialog';
import { MatAutocomplete, MatAutocompleteTrigger } from '@angular/material/autocomplete';
import { MatButton } from '@angular/material/button';
import { MatFormField, MatHint, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatOption } from '@angular/material/core';
import { map, Subscription } from 'rxjs';
import { t } from '../../../../core/i18n/i18n';
import { TranslatePipe } from '../../../../core/i18n/i18n.pipes';
import { CryptoService } from '../../../services/crypto.service';
import { StockService } from '../../../services/stock.service';
import { AssetType, WatchlistService } from '../../../services/watchlist.service';

export interface Asset {
  externalId: string;
  name: string;
  symbol: string;
}

/**
 * The assets whose name or symbol contains the text, exact and leading matches first:
 * there are thousands of coins, many named after the big ones.
 */
export function matches(assets: Asset[], text: string, limit = 20): Asset[] {
  const wanted = text.trim().toLowerCase();
  if (!wanted) {
    return [];
  }
  // lower is better: exact name, exact symbol, start of either, anywhere in either
  const rank = (asset: Asset) => {
    const name = asset.name.toLowerCase();
    const symbol = asset.symbol.toLowerCase();
    if (name === wanted) {
      return 0;
    }
    if (symbol === wanted) {
      return 1;
    }
    if (name.startsWith(wanted) || symbol.startsWith(wanted)) {
      return 2;
    }
    return name.includes(wanted) || symbol.includes(wanted) ? 3 : 4;
  };
  return assets
    .map(asset => ({asset, rank: rank(asset)}))
    .filter(entry => entry.rank < 4)
    .sort((a, b) => a.rank - b.rank || a.asset.name.length - b.asset.name.length)
    .slice(0, limit)
    .map(entry => entry.asset);
}

@Component({
  selector: 'app-add-watch-dialog',
  standalone: true,
  imports: [TranslatePipe, MatDialogTitle, MatDialogContent, MatDialogActions, MatDialogClose, MatAutocomplete,
    MatAutocompleteTrigger, MatOption, MatButton, MatFormField, MatLabel, MatHint, MatInput],
  templateUrl: './add-watch-dialog.component.html',
  styleUrl: './add-watch-dialog.component.css'
})
export class AddWatchDialogComponent implements OnInit {
  type: AssetType = 'CRYPTOCURRENCY';
  options: Asset[] = [];
  suggestions: Asset[] = [];
  chosen?: Asset;
  loading = false;
  errorMessage = '';

  private listRequest?: Subscription;
  private readonly ref = inject<MatDialogRef<AddWatchDialogComponent, boolean>>(MatDialogRef);
  private readonly cryptos = inject(CryptoService);
  private readonly stocks = inject(StockService);
  private readonly watchlist = inject(WatchlistService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.select(this.type);
  }

  select(type: AssetType): void {
    this.type = type;
    this.options = [];
    this.suggestions = [];
    this.chosen = undefined;
    this.errorMessage = '';
    this.loading = true;
    this.listRequest?.unsubscribe();
    const list = type === 'STOCK'
      ? this.stocks.getAllStockNames().pipe(map(all => all.map(s => ({externalId: s.symbol, name: s.name, symbol: s.symbol}))))
      : this.cryptos.getAllCryptoNames().pipe(map(all => all.map(c => ({externalId: c.id, name: c.name, symbol: c.symbol}))));
    this.listRequest = list.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: options => {
        this.options = options;
        this.loading = false;
      },
      error: err => {
        console.error('Failed to load the asset list', err);
        this.loading = false;
        this.errorMessage = t('addWatch.listFailed');
      }
    });
  }

  search(text: string): void {
    this.chosen = undefined;
    this.suggestions = matches(this.options, text);
  }

  choose(asset: Asset): void {
    this.chosen = asset;
    this.errorMessage = '';
  }

  readonly label = (asset?: Asset): string => asset ? `${asset.name} (${asset.symbol.toUpperCase()})` : '';

  save(): void {
    if (!this.chosen) {
      return;
    }
    this.watchlist.add(this.type, this.chosen.externalId).subscribe({
      next: () => this.ref.close(true),
      error: (err: HttpErrorResponse) => {
        console.error('Failed to add to the watchlist', err);
        this.errorMessage = t(err.status === 409 ? 'addWatch.duplicate' : 'addWatch.failed');
      }
    });
  }
}
