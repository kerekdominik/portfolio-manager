import './texts';
import { Pipe, PipeTransform } from '@angular/core';
import { t } from '../../core/i18n/i18n';
import { Category } from '../../components/services/category.service';

/** One of the user's own or a subcategory has no standard. */
type Named = Pick<Category, 'name'> & Partial<Pick<Category, 'standard'>>;

/** Of a subcategory only what is shown next to its category. Anywhere else it needs the {@link fullName}. */
export function categoryName(category: Named): string {
  return category.standard ? t(`categories.${category.standard}`) : category.name ?? '';
}

/** The one a subcategory belongs to, otherwise the category itself. */
export function wholeOf(category: Category, categories: Category[]): Category {
  return categories.find(({id}) => id === category.parentId) ?? category;
}

/** With the category of a subcategory in front, such as Car › Fuel. */
export function fullName(category: Category, categories: Category[]): string {
  const whole = wholeOf(category, categories);
  return whole === category ? categoryName(category) : `${categoryName(whole)} › ${categoryName(category)}`;
}

/** Impure, so that a change of language shows at once. */
@Pipe({name: 'categoryName', standalone: true, pure: false})
export class CategoryNamePipe implements PipeTransform {
  transform(category: Named): string {
    return categoryName(category);
  }
}
