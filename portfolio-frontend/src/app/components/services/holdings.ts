import { Crypto } from './crypto.service';
import { Stock } from './stock.service';

/** One purchase of a stock or a coin, with its prices in the main currency. */
export interface Lot {
  id?: number;
  purchaseDate?: string;
  kind: 'stock' | 'crypto';
  /** Identifies the asset: the stock symbol or the CoinGecko coin id. */
  key: string;
  symbol: string;
  name: string;
  quantity: number;
  price: number;
  currentPrice: number;
  groupName?: string | null;
  /** The purchase as it is stored, with its prices in US dollars. */
  purchase: Stock | Crypto;
}

export interface Totals {
  value: number;
  cost: number;
  gain: number;
  percent: number;
}

export interface Holding extends Totals {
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

export function totals(lots: Lot[]): Totals {
  const value = lots.reduce((sum, lot) => sum + lot.quantity * lot.currentPrice, 0);
  const cost = lots.reduce((sum, lot) => sum + lot.quantity * lot.price, 0);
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
