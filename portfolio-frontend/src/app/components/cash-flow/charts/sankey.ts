import { hueOf } from '../../../shared/category-name/category-label.component';
import { categoryName } from '../../../shared/category-name/category-name';
import { t } from '../../../core/i18n/i18n';
import { CashFlow, CategoryAmount } from '../../services/cash-flow.service';

const LARGEST = 8;
/** that a category is split into */
const MOST_PARTS = 6;
/** of all the money together, in pixels */
const MONEY_HEIGHT = 220;
/** of a band, so that it can be seen */
const THINNEST = 2;
/** room for a name and an amount */
const LABEL_HEIGHT = 44;
/** between bands in the detailed view */
const GAP = 4;
/** between the parts of two categories */
const GROUP_GAP = 8;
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
  /** what a category with subcategories is split into, the largest first */
  parts?: Part[];
  /** the name of the category this is a part of */
  whole?: string;
}

/** In pixels from the top. */
export interface Band extends Part {
  /** of its label */
  middle: number;
  /** the outline, 100 wide */
  path: string;
  /** where it ends next to its label */
  outerX: number;
  top: number;
  thickness: number;
  /** below its label, to its parts */
  goesOn: boolean;
}

export interface Sankey {
  height: number;
  moneyTop: number;
  moneyHeight: number;
  sources: Band[];
  uses: Band[];
  /** of the uses that are split, from top to bottom. Empty if they are not asked for */
  parts: Band[];
  /** there is something to ask for */
  canBeSplit: boolean;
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
      ...large.map(one => ({...ofCategory(one), parts: splitOf(one)})),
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

/**
 * Its subcategories, the largest first, and what is in the category itself. Of too many, the smallest are put together.
 * @return undefined if there is nothing to split, or a part is negative, because it could not be drawn
 */
function splitOf(category: CategoryAmount): Part[] | undefined {
  const {own, subcategories} = category;
  const ofWhole = {hue: hueOf(category), whole: categoryName(category)};
  const inSubcategories = real(subcategories.map(({id, name, amount}) => ({...ofWhole, name: name ?? '', amount, categoryId: id})));
  if (!inSubcategories.length || own < 0 || subcategories.some(({amount}) => amount < 0)) {
    return undefined;
  }
  const itself = real([{...ofWhole, name: t('cashFlow.withoutSubcategory'), amount: own}]);
  const most = MOST_PARTS - itself.length;
  const named = inSubcategories.length > most ? inSubcategories.slice(0, most - 1) : inSubcategories;
  const smaller = inSubcategories.slice(named.length);
  return [
    ...[...named, ...itself].sort((one, other) => other.amount - one.amount),
    ...real([{...ofWhole, name: t('cashFlow.smallerSubcategories'), amount: sum(smaller)}])
  ];
}

function real(parts: Part[]): Part[] {
  return parts.filter(({amount}) => amount >= NOTHING);
}

function sum(parts: { amount: number }[]): number {
  return parts.reduce((total, {amount}) => total + amount, 0);
}

/**
 * @param detailed with the parts of the categories that are split
 * @return null if no money moved
 */
export function sankeyOf(flow: CashFlow, detailed = false): Sankey | null {
  const {sources, uses} = partsOf(flow);
  const total = sum(sources);
  if (!total) {
    return null;
  }
  const left = columnOf(sources, detailed);
  const right = columnOf(uses, detailed);
  const height = Math.max(left.height, right.height);
  const moneyTop = (height - MONEY_HEIGHT) / 2;
  const leftTop = (height - left.height) / 2;
  const rightTop = (height - right.height) / 2;
  return {
    height, moneyTop, moneyHeight: MONEY_HEIGHT,
    sources: bandsOf(left, leftTop, moneyTop, 50, 0),
    uses: bandsOf(right, rightTop, moneyTop, 50, 100),
    parts: right.rows.flatMap(({split, top, thickness}) =>
      split ? bandsOf(split, rightTop + top + (thickness - split.height) / 2, rightTop + top, 0, 100) : []),
    canBeSplit: uses.some(({parts}) => parts)
  };
}

/** In pixels, from the top of its column. */
interface Row {
  part: Part;
  /** of its band, likewise the thickness */
  top: number;
  thickness: number;
  /** the middle of its label */
  middle: number;
  /** its parts, if they are shown */
  split?: Column;
}

interface Column {
  rows: Row[];
  height: number;
}

/** All bands on one side of the money. */
function columnOf(parts: Part[], detailed: boolean): Column {
  const thicknesses = thicknessesOf(parts.flatMap(part => detailed && part.parts ? part.parts : [part]));
  return stack(parts, part => thicknesses.get(part) ?? 0, detailed);
}

/** In proportion to the amounts, but none too thin to be seen. Together they are as high as the money. */
function thicknessesOf(parts: Part[]): Map<Part, number> {
  const thinnest = Math.min(THINNEST, MONEY_HEIGHT / parts.length);
  let thick = parts;
  let scale = MONEY_HEIGHT / sum(parts);
  // what the thin ones get is missing for the others, which can make the next one too thin
  while (thick.some(({amount}) => amount * scale < thinnest)) {
    thick = thick.filter(({amount}) => amount * scale >= thinnest);
    scale = (MONEY_HEIGHT - (parts.length - thick.length) * thinnest) / sum(thick);
  }
  return new Map(parts.map(part => [part, thick.includes(part) ? part.amount * scale : thinnest]));
}

/**
 * One below the other, with room for each label. What is split has its label above the band, so that the band can go on
 * to the parts. They are next to it and also use the room beside what is not split.
 * @param thicknessOf a band that is not split. One that is has the thickness of its parts together
 */
function stack(parts: Part[], thicknessOf: (part: Part) => number, detailed: boolean): Column {
  const gap = detailed ? GAP : 0;
  let bottom = 0;
  let nextSplit = 0;
  let height = 0;
  const rows = parts.map((part): Row => {
    if (detailed && part.parts) {
      const split = stack(part.parts, thicknessOf, detailed);
      const thickness = split.rows.reduce((all, row) => all + row.thickness, 0);
      const top = Math.max(bottom + LABEL_HEIGHT, nextSplit + (split.height - thickness) / 2);
      const bottomOfSplit = top + (thickness + split.height) / 2;
      bottom = top + thickness + gap;
      nextSplit = bottomOfSplit + GROUP_GAP;
      height = Math.max(height, bottom, bottomOfSplit);
      return {part, top, thickness, middle: top - LABEL_HEIGHT / 2, split};
    }
    const thickness = thicknessOf(part);
    const room = Math.max(thickness + gap, LABEL_HEIGHT);
    const middle = bottom + room / 2;
    bottom += room;
    height = Math.max(height, bottom);
    return {part, top: middle - thickness / 2, thickness, middle};
  });
  return {rows, height};
}

/** @param columnTop where the column starts, inner where the first band starts on the inner side, where they have no room between them */
function bandsOf({rows}: Column, columnTop: number, inner: number, innerX: number, outerX: number): Band[] {
  let innerTop = inner;
  return rows.map(({part, top: topInColumn, thickness, middle, split}) => {
    const top = columnTop + topInColumn;
    const path = bandPath([innerX, innerTop], [outerX, top], thickness);
    innerTop += thickness;
    return {...part, middle: columnTop + middle, path, outerX, top, thickness, goesOn: !!split};
  });
}

/** From the outer side to the inner one and back. */
function bandPath([innerX, inner]: [number, number], [outerX, outer]: [number, number], thickness: number): string {
  const bend = (outerX + innerX) / 2;
  const [a, b, c, d] = [outer, inner, inner + thickness, outer + thickness].map(y => y.toFixed(1));
  return `M${outerX},${a} C${bend},${a} ${bend},${b} ${innerX},${b} L${innerX},${c} C${bend},${c} ${bend},${d} ${outerX},${d} Z`;
}
