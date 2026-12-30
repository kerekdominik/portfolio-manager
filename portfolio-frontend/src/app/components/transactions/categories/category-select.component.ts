import '../texts';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CATEGORY_TYPES, Category, CategoryType } from '../../services/category.service';
import { CategoryNamePipe, TYPE_NAMES } from './category-name';

/** Picks one of the categories, grouped by their type. */
@Component({
  selector: 'app-category-select',
  standalone: true,
  imports: [CategoryNamePipe, TranslatePipe],
  template: `
    <select #select [attr.aria-label]="label" [disabled]="disabled" (change)="chosen.emit(+select.value)">
      <option value="" disabled [selected]="value === null">{{ 'categories.choose' | t }}</option>
      @for (group of groups; track group.type) {
        <optgroup [label]="typeNames[group.type] | t">
          @for (category of group.categories; track category.id) {
            <option [value]="category.id" [selected]="category.id === value">{{ category | categoryName }}</option>
          }
        </optgroup>
      }
    </select>`,
  styles: `
    select {
      box-sizing: border-box;
      width: 100%;
      max-width: 360px;
      min-height: 44px;
      padding: 0 12px;
      border: 1px solid var(--app-line);
      border-radius: 8px;
      background: var(--app-surface);
      color: var(--app-ink);
      font: inherit;
      font-size: 16px;
    }`
})
export class CategorySelectComponent {
  @Input({required: true}) label = '';
  @Input() value: number | null = null;
  @Input() disabled = false;
  @Output() readonly chosen = new EventEmitter<number>();
  readonly typeNames = TYPE_NAMES;
  groups: { type: CategoryType; categories: Category[] }[] = [];

  @Input({required: true}) set categories(categories: Category[]) {
    this.groups = CATEGORY_TYPES.map(type => ({type, categories: categories.filter(category => category.type === type)}))
      .filter(group => group.categories.length);
  }
}
