import { MatDialog } from '@angular/material/dialog';
import { from, map, Observable, switchMap } from 'rxjs';

/** Why a holding has another quantity than before; a sale has a date and a price in US dollars. */
export interface QuantityChange {
  reason: 'SOLD' | 'MISTAKE';
  /** What the user saw, so that the server notices a change made elsewhere in the meantime. */
  previousQuantity: number;
  date?: string;
  price?: number;
}

/** The purchase as it was before the change. */
export interface ChangedLot {
  symbol: string;
  quantity: number;
  purchaseDate?: string;
}

export interface SoldOrMistakeData {
  lot: ChangedLot;
  /** How much of it goes. */
  removed: number;
  save: (change: QuantityChange) => Observable<unknown>;
}

/** Asks and saves the answer; false if the user turned back. Loaded when needed, to keep it out of the start bundle. */
export function askSoldOrMistake(dialog: MatDialog, data: SoldOrMistakeData): Observable<boolean> {
  return from(import('./sold-or-mistake.component')).pipe(
    switchMap(({SoldOrMistakeComponent}) =>
      dialog.open(SoldOrMistakeComponent, {width: '400px', maxWidth: 'calc(100vw - 32px)', data}).afterClosed()),
    map(Boolean)
  );
}

/** Saves an edited purchase and asks first if there is less of it than before; false if the user turned back. */
export function saveEdited(dialog: MatDialog, lot: ChangedLot, quantity: number,
                           save: (change?: QuantityChange) => Observable<unknown>): Observable<boolean> {
  if (quantity > 0 && quantity < lot.quantity) {
    return askSoldOrMistake(dialog, {lot, removed: lot.quantity - quantity, save});
  }
  const raised = quantity > lot.quantity;
  return save(raised ? {reason: 'MISTAKE', previousQuantity: lot.quantity} : undefined).pipe(map(() => true));
}
