import '../texts';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CATEGORY_TYPES, Category, CategoryType, INVESTMENT_ACCOUNTS, InvestmentAccount } from '../../services/category.service';
import { hueOf } from '../../../shared/category-name/category-label.component';
import { fullName, wholeOf } from '../../../shared/category-name/category-name';
import { INVESTMENT_NAMES, TYPE_NAMES } from './category-labels';

/** Picks one of the categories or subcategories, grouped by their type. */
@Component({
  selector: 'app-category-select',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    <select #select [class.coloured]="hue !== undefined" [style.--hue]="hue ?? 0" [style.--saturation]="hue === null ? '0%' : '70%'" [attr.aria-label]="label" [disabled]="disabled" (change)="chosen.emit(+select.value)">
      <option value="" [disabled]="!all" [selected]="value === null">{{ all || ('categories.choose' | t) }}</option>
      @for (group of groups; track group.type) {
        <optgroup [label]="typeNames[group.type] | t">
          @for (category of group.categories; track category.id) {
            <option [value]="category.id" [selected]="category.id === value">{{ fullName(category, group.categories) }}</option>
          }
        </optgroup>
      }
    </select>
    @if (investedIn !== undefined && isInvesting) {
      <select #place class="invested-in" [attr.aria-label]="'categories.investedIn' | t" [disabled]="disabled" (change)="invest(place.value)">
        <option value="" disabled [selected]="investedIn === null">{{ 'categories.investedIn' | t }}</option>
        @for (account of investmentAccounts; track account) {
          <option [value]="account" [selected]="account === investedIn">{{ investmentNames[account] | t }}</option>
        }
      </select>
    }`,
  styles: `
    .invested-in {
      margin-top: 8px;
    }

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
    }

    .coloured {
      border-left: 8px solid hsl(var(--hue) var(--saturation) 50%);
    }`
})
export class CategorySelectComponent {
  @Input({required: true}) label = '';
  @Input() value: number | null = null;
  @Input() disabled = false;
  /** the name of the choice of all categories, which is 0. Left out where one has to be chosen */
  @Input() all = '';
  /** where an investment went, null if it is not said yet. Left out where it is not asked */
  @Input() investedIn?: InvestmentAccount | null;
  @Output() readonly invested = new EventEmitter<InvestmentAccount>();
  readonly investmentAccounts = INVESTMENT_ACCOUNTS;
  readonly investmentNames = INVESTMENT_NAMES;
  @Output() readonly chosen = new EventEmitter<number>();
  readonly typeNames = TYPE_NAMES;
  readonly fullName = fullName;
  groups: { type: CategoryType; categories: Category[] }[] = [];

  /** Undefined without a choice, null for grey. */
  get hue(): number | null | undefined {
    const categories = this.groups.flatMap(group => group.categories);
    const chosen = categories.find(({id}) => id === this.value);
    return chosen && hueOf(wholeOf(chosen, categories));
  }

  get isInvesting(): boolean {
    return this.groups.some(({type, categories}) => type === 'INVESTING' && categories.some(({id}) => id === this.value));
  }

  invest(account: string): void {
    this.invested.emit(account as InvestmentAccount);
  }

  @Input({required: true}) set categories(categories: Category[]) {
    this.groups = CATEGORY_TYPES.map(type => ({type, categories: categories.filter(category => category.type === type)}))
      .filter(group => group.categories.length);
  }
}
