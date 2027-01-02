import '../texts';
import { setLanguage } from '../../../core/i18n/i18n';
import { CashFlow, CategoryAmount } from '../../services/cash-flow.service';
import { Part, partsOf, sankeyOf } from './sankey';

describe('Sankey', () => {
  beforeEach(() => setLanguage('en'));

  const own = (name: string, amount: number): CategoryAmount => ({id: 40, name, standard: null, fixed: false, amount, own: amount, subcategories: []});
  const flow = (figures: Partial<CashFlow>) => ({income: [], spending: [], fees: 0, saved: 0, invested: 0, ...figures}) as unknown as CashFlow;
  const lines = (parts: { name: string; amount: number }[]) => parts.map(({name, amount}) => `${name} ${amount}`);
  const total = (parts: { amount: number }[]) => parts.reduce((all, {amount}) => all + amount, 0);

  it('goes from the income to the spending, what was invested and what was kept', () => {
    const {sources, uses} = partsOf(flow({income: [own('Job', 900), own('Gifts', 100)], spending: [own('Food', 300)], saved: 700, invested: 200}));

    expect(lines(sources)).toEqual(['Job 900', 'Gifts 100']);
    expect(lines(uses)).toEqual(['Food 300', 'Invested 200', 'Kept as cash 500']);
  });

  it('names the eight largest categories and puts the rest, the default Other and the fees together', () => {
    const spending = [100, 90, 80, 70, 60, 50, 40, 30, 20, 10].map(amount => own(`C${amount}`, amount));
    spending.splice(2, 0, {id: 9, name: null, standard: 'OTHER', fixed: false, amount: 85, own: 85, subcategories: []});
    const {uses} = partsOf(flow({income: [own('Job', 640)], spending, fees: 5, saved: 0}));

    expect(lines(uses)).toEqual(['C100 100', 'C90 90', 'C80 80', 'C70 70', 'C60 60', 'C50 50', 'C40 40', 'C30 30', 'Other and fees 120']);
    expect(partsOf(flow({spending, saved: -635})).uses[8].name).toBe('Other');
  });

  it('takes from savings what the income does not cover', () => {
    const {sources, uses} = partsOf(flow({income: [own('Job', 100)], spending: [own('Food', 80)], saved: 20, invested: 50}));

    expect(lines(sources)).toEqual(['Job 100', 'From savings 30']);
    expect(lines(uses)).toEqual(['Food 80', 'Invested 50']);
  });

  it('puts what is negative on the other side, so both stay equal', () => {
    const {sources, uses} = partsOf(flow({
      income: [own('Job', 100), own('Paid back', -10)], spending: [own('Food', 80), own('Trips', -25)], fees: 3, saved: 32, invested: -40
    }));

    expect(lines(sources)).toEqual(['Job 100', 'Trips 25', 'Taken back from investments 40']);
    expect(lines(uses)).toEqual(['Food 80', 'Other and fees 3', 'Paid back 10', 'Kept as cash 72']);
    expect(total(sources)).toBe(total(uses));

    const feesBack = partsOf(flow({income: [own('Job', 1000)], spending: [own('Food', 300)], fees: -5, saved: 705}));
    expect(lines(feesBack.sources)).toEqual(['Job 1000', 'Other and fees 5']);
    expect(total(feesBack.sources)).toBe(total(feesBack.uses));
  });

  it('leaves room for each label, and lets the bands fill the middle on both sides', () => {
    const {height, moneyTop, moneyHeight, sources, uses} = sankeyOf(flow({
      income: [own('Job', 1000)], spending: [own('Rent', 990), own('Tea', 5), own('Pen', 5)]
    }))!;

    expect(uses[1].middle - uses[0].middle).toBeGreaterThanOrEqual(44);
    expect(uses[2].middle - uses[1].middle).toBe(44);
    expect(uses[2].middle + 22).toBeLessThanOrEqual(height + 0.001);
    for (const side of [sources, uses]) {
      expect(side[0].path).toContain(` 50,${moneyTop.toFixed(1)} L`);
      expect(side.at(-1)!.path).toContain(` L50,${(moneyTop + moneyHeight).toFixed(1)} C`);
    }
  });

  it('is not there if no money moved', () => {
    expect(sankeyOf(flow({}))).toBeNull();
  });

  it('starts with who paid into a joint account, and shows what went back to the user on the other side', () => {
    const paidIn = partsOf(flow({contributions: {byUser: 500, byOthers: 300}, income: [own('Job', 100)], spending: [own('Food', 200)], saved: 700}));
    expect(lines(paidIn.sources)).toEqual(['Paid in by you 500', 'Paid in by others 300', 'Job 100']);
    expect(lines(paidIn.uses)).toEqual(['Food 200', 'Stayed on the account 700']);

    const wentBack = partsOf(flow({contributions: {byUser: -50, byOthers: 0}, spending: [own('Food', 200)], saved: -250}));
    expect(lines(wentBack.sources)).toEqual(['From the balance before 250']);
    expect(lines(wentBack.uses)).toEqual(['Food 200', 'Paid back to you 50']);
  });

  describe('with subcategories', () => {
    /** The subcategories have the ids 101, 102 and so on. */
    const split = (name: string, ownAmount: number, ...amounts: number[]): CategoryAmount => ({
      ...own(name, total([{amount: ownAmount}, ...amounts.map(amount => ({amount}))])), own: ownAmount,
      subcategories: amounts.map((amount, index) => ({id: 101 + index, name: `S${amount}`, fixed: false, amount}))
    });
    const partsOfFirst = (...spending: CategoryAmount[]): Part[] | undefined => partsOf(flow({spending, saved: -total(spending)})).uses[0].parts;

    it('splits a category into them and what is in the category itself, the largest first', () => {
      const parts = partsOfFirst(split('Car', 150, 300, 100))!;

      expect(lines(parts)).toEqual(['S300 300', 'Without a subcategory 150', 'S100 100']);
      expect(parts.map(({categoryId}) => categoryId)).toEqual([101, undefined, 102]);
      // as of the category with the id 40
      expect(parts.map(({hue}) => hue)).toEqual([100, 100, 100]);
      expect(parts.map(({whole}) => whole)).toEqual(['Car', 'Car', 'Car']);
      expect(lines(partsOfFirst(split('Car', 0, 300, 100))!)).toEqual(['S300 300', 'S100 100']);
    });

    it('puts the smallest together if there are more than six parts', () => {
      expect(lines(partsOfFirst(split('Car', 0, 60, 50, 40, 30, 20, 10))!)).toEqual(['S60 60', 'S50 50', 'S40 40', 'S30 30', 'S20 20', 'S10 10']);

      const parts = partsOfFirst(split('Car', 0, 70, 60, 50, 40, 30, 20, 10))!;
      expect(lines(parts)).toEqual(['S70 70', 'S60 60', 'S50 50', 'S40 40', 'S30 30', 'Smaller subcategories 30']);
      expect(parts[5].categoryId).toBeUndefined();
      expect(parts[5].hue).toBe(100);
    });

    it('never puts what is without a subcategory among the smaller subcategories', () => {
      const subcategories = [70, 60, 50, 40, 30, 20].map((amount, index) => ({id: 50 + index, name: `S${amount}`, fixed: false, amount}));
      const {uses} = partsOf(flow({spending: [{...own('Car', 275), own: 5, subcategories}], saved: -275}));
      expect(lines(uses[0].parts!)).toEqual(['S70 70', 'S60 60', 'S50 50', 'S40 40', 'Without a subcategory 5', 'Smaller subcategories 50']);
    });

    it('does not split a category with a negative part, or without subcategories', () => {
      expect(partsOfFirst(split('Car', 50, 300, -10))).toBeUndefined();
      expect(partsOfFirst(split('Car', -10, 300))).toBeUndefined();
      expect(partsOfFirst(own('Car', 300))).toBeUndefined();
      // everything in the subcategory was given back
      expect(partsOfFirst(split('Car', 300, 0))).toBeUndefined();
    });

    it('splits nothing but spending: no income, no Other and nothing that is more given back than spent', () => {
      const other = {...split('', 10, 20), name: null, standard: 'OTHER' as const};
      const large = [90, 80, 70, 60, 50, 40, 30, 20].map(amount => own(`C${amount}`, amount));
      const {sources, uses} = partsOf(flow({
        income: [split('Job', 0, 1000), split('Gifts', 0, -5)], spending: [...large, other, split('Small', 0, 10), split('Trips', 0, -25)], saved: 540, invested: 100
      }));

      expect(lines(sources)).toEqual(['Job 1000', 'Trips 25']);
      expect(lines(uses).slice(8)).toEqual(['Other 40', 'Gifts 5', 'Invested 100', 'Kept as cash 440']);
      expect([...sources, ...uses].filter(({parts}) => parts)).toEqual([]);
    });

    const middles = (bands: { middle: number }[]) => bands.map(({middle}) => Math.round(middle * 10) / 10);
    // 1000 are 220 pixels high
    const carAndRent = () => flow({income: [own('Job', 1000)], spending: [split('Car', 100, 300, 200), own('Rent', 300)], saved: 100});

    it('is the same as without them, until they are asked for', () => {
      const {height, moneyTop, sources, uses, parts, canBeSplit} = sankeyOf(carAndRent())!;

      expect([height, moneyTop]).toEqual([242, 11]);
      expect(middles(sources)).toEqual([121]);
      expect(middles(uses)).toEqual([66, 165, 220]);
      expect(uses[0].path).toBe('M100,0.0 C75,0.0 75,11.0 50,11.0 L50,143.0 C75,143.0 75,132.0 100,132.0 Z');
      expect(parts).toEqual([]);
      expect(canBeSplit).toBeTrue();
      expect(sankeyOf(flow({income: [own('Job', 300)], spending: [own('Rent', 300)]}))!.canBeSplit).toBeFalse();
    });

    it('goes on from a category to its parts, below its name', () => {
      const {height, moneyTop, sources, uses, parts} = sankeyOf(carAndRent(), true)!;

      // Car: 44 for its name, 132 and 4. Then 66 + 4, and 44 for the name of what is 22
      expect([height, moneyTop]).toEqual([294, 37]);
      expect(middles(sources)).toEqual([147]);
      expect(middles(uses)).toEqual([22, 215, 272]);
      expect(uses.map(({top, goesOn}) => [Math.round(top), goesOn])).toEqual([[44, true], [182, false], [261, false]]);
      expect(uses[0].path).toBe('M100,44.0 C75,44.0 75,37.0 50,37.0 L50,169.0 C75,169.0 75,176.0 100,176.0 Z');
      // the parts are 66 + 4, 44 + 4 and 44 high, and their middle is that of the band
      expect(lines(parts)).toEqual(['S300 300', 'S200 200', 'Without a subcategory 100']);
      expect(middles(parts)).toEqual([64, 123, 169]);
      expect(parts.map(({path}) => path)).toEqual([
        'M100,31.0 C50,31.0 50,44.0 0,44.0 L0,110.0 C50,110.0 50,97.0 100,97.0 Z',
        'M100,101.0 C50,101.0 50,110.0 0,110.0 L0,154.0 C50,154.0 50,145.0 100,145.0 Z',
        'M100,158.0 C50,158.0 50,154.0 0,154.0 L0,176.0 C50,176.0 50,180.0 100,180.0 Z'
      ]);
    });

    it('uses the room beside what is not split, and keeps the parts of different categories apart', () => {
      const {height, uses, parts} = sankeyOf(flow({
        income: [own('Job', 1000)], spending: [own('Rent', 500), split('Car', 0, 100, 60, 40), split('Food', 0, 100, 100)], saved: 100
      }), true)!;

      expect(middles(uses)).toEqual([57, 136, 254, 346]);
      // three beside Rent and Car, then 8 more before those of Food
      expect(middles(parts)).toEqual([136, 180, 224, 276, 320]);
      expect(height).toBe(368);
    });

    it('fills the category also if the parts are a cent more or less, and shows their real amounts', () => {
      const less = {...split('Car', 0, 33.33, 33.33, 33.33), amount: 100};
      const more = {...split('Car', 0, 33.34, 33.34, 33.34), amount: 100};

      for (const [category, amount] of [[less, 33.33], [more, 33.34]] as const) {
        const {uses, parts} = sankeyOf(flow({income: [own('Job', 100)], spending: [category]}), true)!;
        // 220 high, below the 44 of its name
        expect(uses[0].top).toBeCloseTo(44, 6);
        expect(parts.map(part => part.amount)).toEqual([amount, amount, amount]);
        expect(parts.map(({path}) => / 0,(\S+) L0,(\S+) /.exec(path)!.slice(1))).toEqual([['44.0', '117.3'], ['117.3', '190.7'], ['190.7', '264.0']]);
      }
    });

    it('draws small amounts thick enough to be seen, and still fills the middle and each category', () => {
      const figures = flow({income: [own('Job', 9900), own('Gifts', 100)], spending: [split('Car', 5, 130, 60, 5)], saved: 9800, invested: 6000});
      const thick = (bands: { thickness: number }[]) => bands.map(({thickness}) => Math.round(thickness * 100) / 100);

      // 10,000 are 220 high, so 5 would be 0.1. So 60, 5 and 5 have 2, and 214 are left for the 9,930 of the others
      const {sources, uses, parts, moneyTop} = sankeyOf(figures, true)!;
      expect(thick(parts)).toEqual([2.8, 2, 2, 2]);
      expect(thick(uses)).toEqual([8.8, 129.31, 81.89]);
      expect(thick(sources)).toEqual([217.8, 2.2]);
      expect(uses.at(-1)!.path).toContain(` L50,${(moneyTop + 220).toFixed(1)} C`);
      expect(parts.at(-1)!.path).toContain(` L0,${(uses[0].top + uses[0].thickness).toFixed(1)} C`);
      expect(lines(parts)).toEqual(['S130 130', 'S60 60', 'S5 5', 'Without a subcategory 5']);

      // as one band it is 4.4 high without any help
      expect(thick(sankeyOf(figures)!.uses)).toEqual([4.4, 132, 83.6]);
      const tiny = sankeyOf(flow({income: [own('Job', 9990), own('Interest', 10)], spending: [own('Tea', 10)], saved: 9990}))!;
      expect([thick(tiny.sources), thick(tiny.uses)]).toEqual([[218, 2], [2, 218]]);
    });

    it('has room for the label of each part, also if the sources need more room than all of them', () => {
      const {height, uses, parts} = sankeyOf(flow({
        income: [1, 2, 3, 4, 5, 6, 7].map(amount => own(`Job${amount}`, amount)), spending: [split('Car', 0, 27, 1)]
      }), true)!;

      // sources: 55 + 4 and 47.1 + 4 are more than 44, the other five are not
      expect(Math.round(height * 10) / 10).toBe(330.1);
      // the parts are 212.1 + 4 and 44 high, and all of them in the middle
      expect(middles(uses)).toEqual([45]);
      expect(middles(parts)).toEqual([155, 285.1]);
    });
  });
});
