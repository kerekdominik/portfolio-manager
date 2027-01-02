import { ParamMap } from '@angular/router';
import { fullName } from '../../../shared/category-name/category-name';
import { FIRST_DAY, isValid } from '../../../shared/cash-flow/period';
import { Category } from '../../services/category.service';
import { paramsOf, SearchText, TransactionFilter, TRANSACTION_ORDERS, TransactionOrder } from '../../services/statement.service';

const ID = /^[1-9]\d{0,14}$/;
/** Like the amounts that are saved. */
const AMOUNT = /^\d{1,15}(\.\d{1,4})?$/;

/** Those that are letters of their own and not one with an accent. */
const PLAIN_LETTERS: Record<string, string> = {ł: 'l', ø: 'o', đ: 'd', ß: 'ss', æ: 'ae', œ: 'oe'};

const PATTERNS: Record<string, RegExp> = {
  account: ID, category: ID, direction: /^(IN|OUT)$/, smallest: AMOUNT, largest: AMOUNT, sort: new RegExp(`^(${TRANSACTION_ORDERS.join('|')})$`)
};

/** An address can have anything. Null if something in it cannot be shown. */
export function filterOf(address: ParamMap, today: string): TransactionFilter | null {
  const fits = Object.entries(PATTERNS).every(([name, pattern]) => !address.has(name) || pattern.test(address.get(name) ?? ''));
  const filter: TransactionFilter = {
    account: numberOf(address.get('account')),
    withoutCategory: address.get('withoutCategory') === 'true',
    from: address.get('from'),
    to: address.get('to'),
    category: numberOf(address.get('category')),
    direction: address.get('direction') as TransactionFilter['direction'],
    smallest: numberOf(address.get('smallest')),
    largest: numberOf(address.get('largest')),
    excluded: address.get('excluded') === 'true',
    sort: (address.get('sort') ?? 'NEWEST') as TransactionOrder
  };
  return fits && daysFit(filter.from, filter.to, today) && inOrder(filter.smallest, filter.largest) ? filter : null;
}

/** @param from the first day, null if there is none. Likewise the last one */
export function daysFit(from: string | null, to: string | null, today: string): boolean {
  return isValid(from ?? to ?? FIRST_DAY, to ?? from ?? FIRST_DAY, today);
}

/** @param smallest as it was typed, empty if there is none */
export function amountsFit(smallest: string, largest: string): boolean {
  return [smallest, largest].every(amount => !amount || AMOUNT.test(amount)) && inOrder(numberOf(smallest), numberOf(largest));
}

function inOrder(smallest: number | null, largest: number | null): boolean {
  return smallest === null || largest === null || smallest <= largest;
}

export function numberOf(text: string | null): number | null {
  return text ? Number(text) : null;
}

/** The names of the filters that leave something out. The order does not. */
export function filtersInUse(filter: TransactionFilter): string[] {
  return Object.keys(paramsOf({...filter, sort: 'NEWEST'}));
}

/** What to search for, with the categories that have the text in the name that is shown. Null without a text. */
export function searchOf(typed: string, categories: Category[]): SearchText | null {
  const text = typed.trim();
  const simple = simplified(text);
  return text ? {text, categories: categories.filter(category => simplified(fullName(category, categories)).includes(simple)).map(({id}) => id)} : null;
}

/** Without accents and capital letters. TransactionSearchService does the same with the other names. */
function simplified(text: string): string {
  return text.toLowerCase().normalize('NFD').replaceAll(/\p{M}/gu, '').replaceAll(/[łøđßæœ]/g, letter => PLAIN_LETTERS[letter]).replaceAll(/\s+/g, ' ');
}
