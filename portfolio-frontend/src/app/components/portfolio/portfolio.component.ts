import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DayPipe, MoneyPipe, num, NumPipe, showsDollars, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key, t } from '../../core/i18n/i18n';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatMenu, MatMenuItem, MatMenuTrigger } from '@angular/material/menu';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { filter } from 'rxjs';
import { GroupsTableComponent } from './groups-table/groups-table.component';
import { StockDialogComponent } from './stock-table/stock-dialog/stock-dialog.component';
import { CryptoDialogComponent } from './crypto-table/crypto-dialog/crypto-dialog.component';
import { ConfirmDialogComponent } from '../../shared/components/confirm-dialog/confirm-dialog.component';
import { HoldingsService } from '../services/holdings.service';
import { Stock, StockListItem, StockService } from '../services/stock.service';
import { Crypto, CryptoListItem, CryptoService } from '../services/crypto.service';
import { byAsset, Holding, Lot, costPrice } from '../services/holdings';
import { SignedPipe } from '../services/signed.pipe';
import { RateNoteComponent } from '../../shared/components/rate-note/rate-note.component';

type Filter = 'all' | Lot['kind'];

/** The forms fill the screen on phones; see styles.css. */
const FORM_DIALOG: MatDialogConfig = {width: '400px', maxWidth: '100vw', panelClass: 'form-dialog'};

@Component({
  selector: 'app-portfolio',
  standalone: true,
  imports: [MoneyPipe, DayPipe, NumPipe, TranslatePipe, MatMenu, MatMenuItem, MatMenuTrigger, MatProgressSpinner,
    GroupsTableComponent, SignedPipe, RateNoteComponent],
  templateUrl: './portfolio.component.html',
  styleUrl: './portfolio.component.css'
})
export class PortfolioComponent implements OnInit {
  readonly filters: { value: Filter; label: Key }[] = [
    {value: 'all', label: 'holdings.all'}, {value: 'stock', label: 'common.stocks'}, {value: 'crypto', label: 'common.crypto'}
  ];
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  filter: Filter = 'all';
  readonly showsDollars = showsDollars;
  readonly costPrice = costPrice;
  opened = new Set<string>();
  showGroups = false;
  errorMessage = '';

  private readonly lots = signal<Lot[]>([]);
  private readonly holdings = computed(() => byAsset(this.lots()));
  private stockList: StockListItem[] = [];
  private cryptoList: CryptoListItem[] = [];

  private readonly dialog = inject(MatDialog);
  private readonly holdingsService = inject(HoldingsService);
  private readonly stockService = inject(StockService);
  private readonly cryptoService = inject(CryptoService);
  private readonly destroyRef = inject(DestroyRef);

  get visible(): Holding[] {
    return this.holdings().filter(holding => this.filter === 'all' || holding.kind === this.filter);
  }

  ngOnInit(): void {
    this.load();
    // names offered by the add and edit forms
    this.stockService.getAllStockNames().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: list => this.stockList = list,
      error: err => console.error('Failed to load the stock list', err)
    });
    this.cryptoService.getAllCryptoNames().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: list => this.cryptoList = list,
      error: err => console.error('Failed to load the crypto list', err)
    });
  }

  /** @param quietly keep the current rows on screen while they are fetched again */
  load(quietly = false): void {
    if (!quietly) {
      this.state = 'loading';
    }
    this.holdingsService.getLots().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: lots => {
        this.lots.set(lots);
        this.state = lots.length ? 'ready' : 'empty';
      },
      error: err => {
        console.error('Failed to load the holdings', err);
        this.state = 'error';
      }
    });
  }

  key(holding: Holding): string {
    return `${holding.kind}:${holding.lots[0].key}`;
  }

  toggle(holding: Holding): void {
    const key = this.key(holding);
    if (!this.opened.delete(key)) {
      this.opened.add(key);
    }
  }

  add(kind: Lot['kind']): void {
    this.openForm(kind);
  }

  edit(lot: Lot): void {
    // a lot is the record from the API plus its kind and key, which is what the form edits
    this.openForm(lot.kind, lot as unknown as Stock & Crypto);
  }

  delete(holding: Holding, lot: Lot): void {
    this.errorMessage = '';
    const message = t('holdings.confirmDelete', {quantity: num(lot.quantity, '1.0-8'), symbol: holding.symbol});
    this.dialog.open(ConfirmDialogComponent, {data: {message}})
      .afterClosed()
      .pipe(filter(Boolean))
      .subscribe(() => {
        const request = lot.kind === 'stock' ? this.stockService.deleteStock(lot.id!) : this.cryptoService.deleteCrypto(lot.id!);
        request.subscribe({
          next: () => this.load(true),
          error: err => {
            console.error('Failed to delete', err);
            this.errorMessage = t('holdings.deleteFailed', {name: holding.name});
          }
        });
      });
  }

  private openForm(kind: Lot['kind'], element?: Stock & Crypto): void {
    const ref = kind === 'stock'
      ? this.dialog.open(StockDialogComponent, {...FORM_DIALOG, data: {element, stockList: this.stockList}})
      : this.dialog.open(CryptoDialogComponent, {...FORM_DIALOG, data: {element, cryptoList: this.cryptoList}});
    ref.afterClosed().pipe(filter(Boolean)).subscribe(() => this.load(true));
  }
}
