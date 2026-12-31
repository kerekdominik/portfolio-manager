import { Observable } from 'rxjs';
import { QuantityChange } from '../../services/quantity-change';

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
