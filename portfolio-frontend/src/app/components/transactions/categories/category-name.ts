import '../texts';
import { Pipe, PipeTransform } from '@angular/core';
import { Key, t } from '../../../core/i18n/i18n';
import { Category, CategoryType } from '../../services/category.service';
import { RememberedBy } from '../../services/statement.service';

export const TYPE_NAMES: Record<CategoryType, Key> = {
  INCOME: 'categories.typeIncome', SPENDING: 'categories.typeSpending', INVESTING: 'categories.typeInvesting', TRANSFER: 'categories.typeTransfer'
};

/** What a category can be remembered for. */
export const SAME_LABELS: Record<RememberedBy, Key> = {
  SHOP: 'categories.sameShop', PARTNER: 'categories.samePartner', KIND: 'categories.sameKind'
};

export function categoryName(category: Category): string {
  return category.standard ? t(`categories.${category.standard}`) : category.name ?? '';
}

/** Impure, so that a change of language shows at once. */
@Pipe({name: 'categoryName', standalone: true, pure: false})
export class CategoryNamePipe implements PipeTransform {
  transform(category: Category): string {
    return categoryName(category);
  }
}
