import './texts';
import { Pipe, PipeTransform } from '@angular/core';
import { t } from '../../core/i18n/i18n';
import { Category } from '../../components/services/category.service';

export function categoryName(category: Pick<Category, 'name' | 'standard'>): string {
  return category.standard ? t(`categories.${category.standard}`) : category.name ?? '';
}

/** Impure, so that a change of language shows at once. */
@Pipe({name: 'categoryName', standalone: true, pure: false})
export class CategoryNamePipe implements PipeTransform {
  transform(category: Pick<Category, 'name' | 'standard'>): string {
    return categoryName(category);
  }
}
