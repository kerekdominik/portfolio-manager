import '../texts';
import { setLanguage } from '../../../core/i18n/i18n';
import { CashFlow, CategoryAmount } from '../../services/cash-flow.service';
import { partsOf, sankeyOf } from './sankey';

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
});
