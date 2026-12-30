import { byAsset, byGroup, Lot, totals } from './holdings';

const lot = (over: Partial<Lot>): Lot => ({
  kind: 'stock', key: 'AAPL', symbol: 'AAPL', name: 'Apple', quantity: 1, price: 100, currentPrice: 100,
  purchase: {} as Lot['purchase'], ...over
});

describe('holdings', () => {
  const apple1 = lot({quantity: 10, price: 172.5, currentPrice: 228, groupName: 'Tech'});
  const apple2 = lot({quantity: 5, price: 240, currentPrice: 228, groupName: 'Tech'});
  const bitcoin = lot({kind: 'crypto', key: 'bitcoin', symbol: 'btc', name: 'Bitcoin', quantity: 0.5, price: 20000, currentPrice: 10000});

  it('combines the purchases of one asset', () => {
    const [, apple] = byAsset([apple1, apple2, bitcoin]);

    expect(apple).toEqual(jasmine.objectContaining(
      {symbol: 'AAPL', quantity: 15, averagePrice: 195, currentPrice: 228, value: 3420, gain: 495, purchases: 2}));
    expect(apple.percent).toBeCloseTo(16.92, 2);
  });

  it('lists assets by value, largest first', () => {
    expect(byAsset([apple1, apple2, bitcoin]).map(h => h.symbol)).toEqual(['BTC', 'AAPL']);
  });

  it('keeps two coins that share a symbol apart', () => {
    const other = lot({kind: 'crypto', key: 'bitcoin-clone', symbol: 'btc', name: 'Clone'});

    expect(byAsset([bitcoin, other]).length).toBe(2);
  });

  it('adds up value and gain', () => {
    const all = totals([apple1, apple2, bitcoin]);

    expect(all).toEqual(jasmine.objectContaining({value: 8420, gain: -4505}));
    expect(all.percent).toBeCloseTo(-34.85, 2);
  });

  it('reports no percentage change for an empty or free position', () => {
    expect(totals([]).percent).toBe(0);
    expect(totals([lot({price: 0})]).percent).toBe(0);
  });

  it('sums each group and puts ungrouped assets last', () => {
    const groups = byGroup([bitcoin, apple1, apple2]);

    expect(groups.map(g => [g.name, g.symbols.join(), g.value])).toEqual([['Tech', 'AAPL', 3420], ['No group', 'BTC', 5000]]);
  });
});
