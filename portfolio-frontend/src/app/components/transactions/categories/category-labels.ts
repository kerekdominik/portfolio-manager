import '../texts';
import { Key, t } from '../../../core/i18n/i18n';
import { fullName } from '../../../shared/category-name/category-name';
import { Category, CategoryType, InvestmentAccount } from '../../services/category.service';
import { RememberedBy, Transaction, TransferPair } from '../../services/statement.service';

export const TYPE_NAMES: Record<CategoryType, Key> = {
  INCOME: 'categories.typeIncome', SPENDING: 'categories.typeSpending', INVESTING: 'categories.typeInvesting', TRANSFER: 'categories.typeTransfer'
};

/** What a category can be remembered for. */
export const SAME_LABELS: Record<RememberedBy, Key> = {
  SHOP: 'categories.sameShop', PARTNER_SENT: 'categories.sameSent', PARTNER_RECEIVED: 'categories.sameReceived', KIND: 'categories.sameKind'
};

export const KIND_NAMES: Record<Transaction['kind'], Key> = {
  CARD: 'transactions.card', TRANSFER: 'transactions.transfer', EXCHANGE: 'transactions.exchange', CASH: 'transactions.cash',
  FEE: 'transactions.bankFee', INTEREST: 'transactions.interest'
};

/** The shop, partner or kind that transactions have in common. */
export function sameName({rememberedBy, shop, partner, kind}: { rememberedBy: RememberedBy; shop: string | null; partner: string | null; kind: Transaction['kind'] | null }): string {
  switch (rememberedBy) {
    case 'PARTNER_SENT':
      return partner ? t('sortOut.sentToName', {name: partner}) : t('sortOut.sentTo');
    case 'PARTNER_RECEIVED':
      return partner ? t('sortOut.receivedFromName', {name: partner}) : t('sortOut.receivedFrom');
    default:
      return shop ?? (kind ? t(KIND_NAMES[kind]) : '');
  }
}

export const INVESTMENT_NAMES: Record<InvestmentAccount, Key> = {IBKR: 'categories.ibkr', MANUAL: 'categories.manual'};

const PAIRS: Record<TransferPair['type'], { out: Key; in: Key }> = {
  OWN_TRANSFER: {out: 'transfers.ownTo', in: 'transfers.ownFrom'},
  JOINT_ACCOUNT: {out: 'transfers.jointTo', in: 'transfers.jointFrom'},
  CONTRIBUTION: {out: 'transfers.paidBack', in: 'transfers.paidIn'}
};

/** @param amount of the side it is shown on */
export function pairLabel({type, accountName}: TransferPair, amount: number): string {
  return t(PAIRS[type][amount < 0 ? 'out' : 'in'], {name: accountName});
}

export function choiceName(category: Category, categories: Category[], investedIn: InvestmentAccount | null): string {
  const name = fullName(category, categories);
  return investedIn ? `${name} · ${t(INVESTMENT_NAMES[investedIn])}` : name;
}
