import { hueOf } from '../../../shared/category-name/category-label.component';
import { categoryName } from '../../../shared/category-name/category-name';
import { t } from '../../../core/i18n/i18n';
import { CashFlow, CategoryAmount } from '../../services/cash-flow.service';

const LARGEST = 8;
/** of all the money together, in pixels */
const MONEY_HEIGHT = 220;
/** room for a name and an amount */
const LABEL_HEIGHT = 44;
/** Smaller amounts come from adding up decimals. */
const NOTHING = 0.005;
/** of what was paid into a joint account */
const OWN_HUE = 210;
const OTHERS_HUE = 280;

/** One source or use of money, always more than zero. */
export interface Part {
  name: string;
  amount: number;
  /** null for grey */
  hue: number | null;
  /** left out if it is no category, or more than one */
  categoryId?: number;
}

/** @param middle the pixels from the top to the middle of its label, path the outline of its band, 100 wide */
export interface Band extends Part {
  middle: number;
  path: string;
}

export interface Sankey {
  height: number;
  moneyTop: number;
  moneyHeight: number;
  sources: Band[];
  uses: Band[];
}

/**
 * Where the money came from and went to. Both sides are equal. Something negative, such as more refunds than spending,
 * is on the other side.
 */
export function partsOf(flow: CashFlow): { sources: Part[]; uses: Part[] } {
  const invested = hueOf({id: 0, standard: 'INVESTING'});
  const other = t(flow.fees ? 'cashFlow.otherAndFees' : 'categories.OTHER');
  const kept = flow.saved - flow.invested;
  const {contributions} = flow;
  const byUser = contributions?.byUser ?? 0;
  const spending = flow.spending.filter(({amount}) => amount > 0);
  const large = spending.filter(({standard}) => standard !== 'OTHER').slice(0, LARGEST);
  const rest = sum(spending) - sum(large) + flow.fees;
  return {
    sources: real([
      {name: t('cashFlow.paidInByUser'), amount: byUser, hue: OWN_HUE},
      {name: t('cashFlow.paidInByOthers'), amount: contributions?.byOthers ?? 0, hue: OTHERS_HUE},
      ...flow.income.map(one => ofCategory(one)),
      ...flow.spending.map(one => ofCategory(one, -1)),
      {name: t('cashFlow.takenBack'), amount: -flow.invested, hue: invested},
      {name: other, amount: -rest, hue: null},
      {name: t(contributions ? 'cashFlow.fromBalance' : 'cashFlow.fromSavings'), amount: -kept, hue: null}
    ]),
    uses: real([
      ...large.map(one => ofCategory(one)),
      {name: other, amount: rest, hue: null},
      ...flow.income.map(one => ofCategory(one, -1)),
      {name: t('cashFlow.paidBack'), amount: -byUser, hue: OWN_HUE},
      {name: t('cashFlow.invested'), amount: flow.invested, hue: invested},
      {name: t(contributions ? 'cashFlow.stayed' : 'cashFlow.kept'), amount: kept, hue: hueOf({id: 0, standard: 'SALARY'})}
    ])
  };
}

function ofCategory(category: CategoryAmount, sign = 1): Part {
  return {name: categoryName(category), amount: sign * category.amount, hue: hueOf(category), categoryId: category.id};
}

function real(parts: Part[]): Part[] {
  return parts.filter(({amount}) => amount >= NOTHING);
}

function sum(parts: { amount: number }[]): number {
  return parts.reduce((total, {amount}) => total + amount, 0);
}

/** @return null if no money moved */
export function sankeyOf(flow: CashFlow): Sankey | null {
  const {sources, uses} = partsOf(flow);
  const total = sum(sources);
  if (!total) {
    return null;
  }
  const slotsOf = (parts: Part[]) => parts.map(({amount}) => Math.max(amount / total * MONEY_HEIGHT, LABEL_HEIGHT));
  const heightOf = (parts: Part[]) => slotsOf(parts).reduce((all, slot) => all + slot, 0);
  const height = Math.max(heightOf(sources), heightOf(uses));
  const moneyTop = (height - MONEY_HEIGHT) / 2;

  const bands = (parts: Part[], outerX: number): Band[] => {
    const slots = slotsOf(parts);
    let slotTop = (height - heightOf(parts)) / 2;
    let inner = moneyTop;
    return parts.map((part, index) => {
      const thickness = part.amount / total * MONEY_HEIGHT;
      const middle = slotTop + slots[index] / 2;
      const path = bandPath(outerX, middle - thickness / 2, inner, thickness);
      slotTop += slots[index];
      inner += thickness;
      return {...part, middle, path};
    });
  };
  return {height, moneyTop, moneyHeight: MONEY_HEIGHT, sources: bands(sources, 0), uses: bands(uses, 100)};
}

/** From the outer side to the middle and back. */
function bandPath(outerX: number, outer: number, inner: number, thickness: number): string {
  const bend = (outerX + 50) / 2;
  const [a, b, c, d] = [outer, inner, inner + thickness, outer + thickness].map(y => y.toFixed(1));
  return `M${outerX},${a} C${bend},${a} ${bend},${b} 50,${b} L50,${c} C${bend},${c} ${bend},${d} ${outerX},${d} Z`;
}
