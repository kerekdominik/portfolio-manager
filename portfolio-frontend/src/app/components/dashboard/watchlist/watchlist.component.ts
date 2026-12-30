import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DayPipe, MoneyPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { t } from '../../../core/i18n/i18n';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { filter } from 'rxjs';
import { WatchedAsset, WatchlistService } from '../../services/watchlist.service';
import { toIsoDate } from '../../services/dates';
import { SignedPipe } from '../../services/signed.pipe';
import { AddWatchDialogComponent } from './add-watch-dialog/add-watch-dialog.component';

@Component({
  selector: 'app-watchlist',
  standalone: true,
  imports: [MoneyPipe, DayPipe, TranslatePipe, MatProgressSpinner, SignedPipe],
  templateUrl: './watchlist.component.html',
  styleUrl: './watchlist.component.css'
})
export class WatchlistComponent implements OnInit {
  state: 'loading' | 'error' | 'ready' = 'loading';
  assets: WatchedAsset[] = [];
  errorMessage = '';

  private readonly today = toIsoDate(new Date());
  private readonly watchlist = inject(WatchlistService);
  private readonly dialog = inject(MatDialog);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  /** @param quietly keep the current rows on screen while they are fetched again */
  load(quietly = false): void {
    if (!quietly) {
      this.state = 'loading';
    }
    this.watchlist.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: assets => {
        this.assets = assets;
        this.state = 'ready';
      },
      error: err => {
        console.error('Failed to load the watchlist', err);
        this.state = 'error';
      }
    });
  }

  /** Cheap coins need more digits; elsewhere they would only come from converting. */
  digits(price: number): string {
    return price >= 1 ? '1.2-2' : '1.2-8';
  }

  isOld(asset: WatchedAsset): boolean {
    return !!asset.priceDate && asset.priceDate !== this.today;
  }

  openAdd(): void {
    this.dialog.open(AddWatchDialogComponent, {width: '400px', maxWidth: '100vw', panelClass: 'form-dialog'})
      .afterClosed()
      .pipe(filter(Boolean))
      .subscribe(() => this.load(true));
  }

  remove(asset: WatchedAsset): void {
    this.errorMessage = '';
    this.watchlist.remove(asset.id).subscribe({
      next: () => this.load(true),
      error: err => {
        console.error('Failed to remove from the watchlist', err);
        this.errorMessage = t('watchlist.removeFailed', {name: asset.name});
      }
    });
  }
}
