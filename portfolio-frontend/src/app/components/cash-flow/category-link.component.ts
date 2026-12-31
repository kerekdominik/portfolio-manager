import { Component, Input } from '@angular/core';
import { Params, RouterLink } from '@angular/router';
import { CategoryLabelComponent } from '../../shared/category-name/category-label.component';
import { CategoryNamePipe } from '../../shared/category-name/category-name';
import { Category } from '../services/category.service';

/** Where the payments of a category are, for a router link. */
export function paymentsPath(categoryId: number): [string, number] {
  return ['/cash-flow/category', categoryId];
}

/** The label of a category, which opens its payments. */
@Component({
  selector: 'app-category-link',
  standalone: true,
  imports: [CategoryLabelComponent, CategoryNamePipe, RouterLink],
  template: `
    <a [routerLink]="paymentsPath(category.id)" [queryParams]="params">
      <app-category-label [category]="category">{{ category | categoryName }}</app-category-label>
    </a>`,
  styles: `
    a {
      display: inline-flex;
      min-height: 44px;
      align-items: center;
      gap: 6px;
      color: var(--app-accent);
      font-weight: 700;
      text-decoration: none;
    }

    /* without a text for screen readers, where the browser knows that */
    a::after {
      content: '›';
      content: '›' / '';
    }`
})
export class CategoryLinkComponent {
  readonly paymentsPath = paymentsPath;
  @Input({required: true}) category!: Pick<Category, 'id' | 'name' | 'standard'>;
  /** the days and the account the payments are of */
  @Input({required: true}) params: Params = {};
}
