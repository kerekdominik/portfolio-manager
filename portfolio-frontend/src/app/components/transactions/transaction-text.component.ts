import './texts';
import { Component, Input } from '@angular/core';
import { Key, t } from '../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { CategoryLabelComponent } from '../../shared/category-name/category-label.component';
import { categoryName } from '../../shared/category-name/category-name';
import { Category } from '../services/category.service';
import { Transaction } from '../services/statement.service';
import { choiceName, KIND_NAMES, pairLabel } from './categories/category-labels';
import { details } from './details';

const MOVES: Record<NonNullable<Transaction['move']>, Key> = {
  TO_POCKET: 'transactions.toPocket', FROM_POCKET: 'transactions.fromPocket', BETWEEN_POCKETS: 'transactions.betweenPockets'
};

/** Everything a list says about a transaction next to its amount. */
@Component({
  selector: 'app-transaction-text',
  standalone: true,
  imports: [CategoryLabelComponent, DayPipe, TranslatePipe],
  templateUrl: './transaction-text.component.html',
  styles: `
    small {
      display: block;
      color: var(--app-muted);
      font-size: 13px;
    }

    .needs-category {
      color: var(--app-ink);
      font-weight: 600;
    }`
})
export class TransactionTextComponent {
  @Input({required: true}) transaction!: Transaction;
  @Input({required: true}) categories: Category[] = [];
  /** leaves the fee and the balance out */
  @Input() hidden = false;
  readonly pairLabel = pairLabel;

  get label(): string {
    const {move, shop, partner, kind} = this.transaction;
    return move ? t(MOVES[move]) : shop ?? partner ?? t(KIND_NAMES[kind]);
  }

  get details(): string {
    const shown = this.hidden ? {...this.transaction, fee: 0, balanceAfter: null} : this.transaction;
    return details(shown, this.transaction.currency);
  }

  get category(): Category | undefined {
    return this.categories.find(({id}) => id === this.transaction.categoryId);
  }

  categoryText(category: Category): string {
    return this.lacksPlace ? `${categoryName(category)} · ${t('categories.investedIn')}` : choiceName(category, this.transaction.investedIn);
  }

  /** An investment that was not asked where it went, for example one moved there from a deleted category. */
  get lacksPlace(): boolean {
    return !this.transaction.investedIn && this.category?.type === 'INVESTING';
  }

  get missingSide(): Key | null {
    const {missingSide, amount} = this.transaction;
    if (missingSide === 'OUTSIDE') {
      return amount < 0 ? 'transfers.movedOut' : 'transfers.movedIn';
    }
    return missingSide ? 'transfers.notUploaded' : null;
  }
}
