/** Why a holding has another quantity than before; a sale has a date and a price in US dollars. */
export interface QuantityChange {
  reason: 'SOLD' | 'MISTAKE';
  /** What the user saw, so that the server notices a change made elsewhere in the meantime. */
  previousQuantity: number;
  date?: string;
  price?: number;
}
