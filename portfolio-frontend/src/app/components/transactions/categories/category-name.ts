import '../texts';
import { Pipe, PipeTransform } from '@angular/core';
import { Key, t } from '../../../core/i18n/i18n';
import { Category, CategoryType, InvestmentAccount } from '../../services/category.service';
import { RememberedBy, TransferPair } from '../../services/statement.service';

export const TYPE_NAMES: Record<CategoryType, Key> = {
  INCOME: 'categories.typeIncome', SPENDING: 'categories.typeSpending', INVESTING: 'categories.typeInvesting', TRANSFER: 'categories.typeTransfer'
};

/** What a category can be remembered for. */
export const SAME_LABELS: Record<RememberedBy, Key> = {
  SHOP: 'categories.sameShop', PARTNER: 'categories.samePartner', KIND: 'categories.sameKind'
};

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

export function categoryName(category: Pick<Category, 'name' | 'standard'>): string {
  return category.standard ? t(`categories.${category.standard}`) : category.name ?? '';
}

/** Impure, so that a change of language shows at once. */
@Pipe({name: 'categoryName', standalone: true, pure: false})
export class CategoryNamePipe implements PipeTransform {
  transform(category: Category): string {
    return categoryName(category);
  }
}
