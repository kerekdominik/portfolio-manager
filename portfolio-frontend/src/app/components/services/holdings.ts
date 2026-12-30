import { dollarOn } from '../../core/i18n/i18n.pipes';

/** One purchase of a stock or a coin. */
export interface Lot {
  id?: number;
  purchaseDate?: string;
  kind: 'stock' | 'crypto';
  /** Identifies the asset: the stock symbol or the CoinGecko coin id. */
  key: string;
  symbol: string;
  name: string;
  quantity: number;
  /** In US dollars, as it was paid. */
  price: number;
  currentPrice: number;
  groupName?: string | null;
}

/**
 * Amounts are in US dollars of today, as the money pipe expects. The cost is converted at the rate of each purchase day,
 * so the gain includes exchange rate changes.
 */
export interface Totals {
  value: number;
  cost: number;
  gain: number;
  percent: number;
}

export interface Holding extends Totals {
  /** The same totals without exchange rate changes. */
  inDollars: Totals;
  kind: Lot['kind'];
  symbol: string;
  name: string;
  quantity: number;
  averagePrice: number;
  currentPrice: number;
  purchases: number;
  /** The single purchases, oldest first. */
  lots: Lot[];
}

export interface GroupTotals extends Totals {
  name: string;
  symbols: string[];
}

/** Stands for the missing group; shown translated. */
export const NO_GROUP = 'No group';

/**
 * The price that was paid, in US dollars of today: the money pipe turns it into what it cost in the main currency
 * at the rate of the purchase day.
 */
export function costPrice(lot: Lot): number {
  return lot.price * dollarOn(lot.purchaseDate);
}

/** Follows the main currency: called in a computed signal, it is worked out again when the rates change. */
export function totals(lots: Lot[], priceOf: (lot: Lot) => number = costPrice): Totals {
  const value = lots.reduce((sum, lot) => sum + lot.quantity * lot.currentPrice, 0);
  const cost = lots.reduce((sum, lot) => sum + lot.quantity * priceOf(lot), 0);
  return {value, cost, gain: value - cost, percent: cost ? (value - cost) / cost * 100 : 0};
}

/** One entry per asset, largest value first. */
export function byAsset(lots: Lot[]): Holding[] {
  return [...groupBy(lots, lot => `${lot.kind}:${lot.key}`).values()]
    .map(purchases => {
      const [first] = purchases;
      const sum = totals(purchases);
      const quantity = purchases.reduce((total, lot) => total + lot.quantity, 0);
      return {
        ...sum,
        inDollars: totals(purchases, lot => lot.price),
        kind: first.kind,
        symbol: first.symbol.toUpperCase(),
        name: first.name,
        quantity,
        averagePrice: quantity ? sum.cost / quantity : 0,
        currentPrice: first.currentPrice,
        purchases: purchases.length,
        lots: [...purchases].sort((a, b) => (a.purchaseDate ?? '').localeCompare(b.purchaseDate ?? ''))
      };
    })
    .sort((a, b) => b.value - a.value);
}

/** One entry per group, with the assets outside any group last. */
export function byGroup(lots: Lot[]): GroupTotals[] {
  return [...groupBy(lots, lot => lot.groupName || NO_GROUP)]
    .map(([name, members]) => ({
      ...totals(members),
      name,
      symbols: [...new Set(members.map(lot => lot.symbol.toUpperCase()))]
    }))
    .sort((a, b) => Number(a.name === NO_GROUP) - Number(b.name === NO_GROUP));
}

function groupBy(lots: Lot[], keyOf: (lot: Lot) => string): Map<string, Lot[]> {
  const groups = new Map<string, Lot[]>();
  for (const lot of lots) {
    const key = keyOf(lot);
    groups.set(key, [...(groups.get(key) ?? []), lot]);
  }
  return groups;
}
