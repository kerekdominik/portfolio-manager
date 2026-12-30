import { showCurrency } from '../../core/i18n/i18n.pipes';
import { byAsset, byGroup, Lot, totals } from './holdings';

const lot = (over: Partial<Lot>): Lot => ({
  kind: 'stock', key: 'AAPL', symbol: 'AAPL', name: 'Apple', quantity: 1, price: 100, currentPrice: 100, ...over
});

describe('holdings', () => {
  beforeEach(() => showCurrency('USD', 1));
  afterAll(() => showCurrency('USD', 1));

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

    expect(byAsset([bitcoin, other])).toHaveSize(2);
  });

  it('adds up value and gain', () => {
    const all = totals([apple1, apple2, bitcoin]);

    expect(all).toEqual(jasmine.objectContaining({value: 8420, gain: -4505}));
    expect(all.percent).toBeCloseTo(-34.85, 2);
  });

  it('counts the exchange rate of the purchase day into the gain', () => {
    showCurrency('HUF', 360, {'2024-06-14': 400});
    const [holding] = byAsset([lot({price: 100, currentPrice: 110, purchaseDate: '2024-06-14'})]);

    expect(holding.percent).toBeCloseTo(-1, 10);
    expect(holding.inDollars.percent).toBeCloseTo(10, 10);
    expect(holding.inDollars.gain).toBeCloseTo(10, 10);
  });

  it('converts each purchase at the rate of its own day', () => {
    showCurrency('HUF', 300, {'2024-01-02': 400, '2025-01-02': 200});
    const all = totals([lot({purchaseDate: '2024-01-02'}), lot({purchaseDate: '2025-01-02', quantity: 2})]);

    // paid 40,000 + 2 x 20,000 forints, worth 3 x 30,000
    expect(all.cost * 300).toBeCloseTo(80000, 6);
    expect(all.gain * 300).toBeCloseTo(10000, 6);
    expect(all.percent).toBeCloseTo(12.5, 10);
  });

  it('uses the rate of today for a purchase day without a rate', () => {
    showCurrency('HUF', 360, {'1998-06-15': null});

    expect(totals([lot({currentPrice: 110, purchaseDate: '1998-06-15'})]).percent).toBeCloseTo(10, 10);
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
