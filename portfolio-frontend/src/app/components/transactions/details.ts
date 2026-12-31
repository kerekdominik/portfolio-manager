import './texts';
import { t } from '../../core/i18n/i18n';
import { amount, day } from '../../core/i18n/i18n.pipes';
import { Transaction } from '../services/statement.service';
import { KIND_NAMES } from './categories/category-labels';

const MIDNIGHT = '00:00';

/**
 * What helps to recognise a transaction, next to its day, amount and account.
 *
 * @param kind left out if the page already says it. Only shown next to the name of a shop or partner
 */
export function details({startedAt, day: completed, fee, balanceAfter, kind, partner}: Pick<Transaction, 'startedAt' | 'day' | 'fee' | 'balanceAfter'>
  & Partial<Pick<Transaction, 'kind' | 'partner'>>, currency: string): string {
  return [
    kind && (kind === 'CARD' || partner) ? t(KIND_NAMES[kind]) : null,
    made(startedAt, completed),
    fee ? t('transactions.fee', {amount: amount(fee, currency)}) : null,
    balanceAfter === null ? null : t('transactions.balanceAfter', {amount: amount(balanceAfter, currency)})
  ].filter(text => text !== null).join(' · ');
}

/** The day only if it was completed on another one, and the time only if the bank gives it. */
function made(startedAt: string, completed: string): string | null {
  const time = startedAt.slice(11, 16) === MIDNIGHT ? null : day(startedAt, 'shortTime');
  if (startedAt.slice(0, 10) === completed) {
    return time && t('transactions.madeAt', {time});
  }
  return t('transactions.made', {day: time ? `${day(startedAt)}, ${time}` : day(startedAt)});
}
