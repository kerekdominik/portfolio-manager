import './texts';
import { Component, Input } from '@angular/core';
import { Key, t } from '../../core/i18n/i18n';
import { amount, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { CategoryLabelComponent } from '../../shared/category-name/category-label.component';
import { fullName, wholeOf } from '../../shared/category-name/category-name';
import { Category } from '../services/category.service';
import { Transaction } from '../services/statement.service';
import { choiceName, KIND_NAMES, pairLabel } from './categories/category-labels';
import { details } from './details';
import { paymentText } from './paid-back/payment-text';

const MOVES: Record<NonNullable<Transaction['move']>, Key> = {
  TO_POCKET: 'transactions.toPocket', FROM_POCKET: 'transactions.fromPocket', BETWEEN_POCKETS: 'transactions.betweenPockets'
};

/** Everything a list says about a transaction next to its amount. */
@Component({
  selector: 'app-transaction-text',
  standalone: true,
  imports: [CategoryLabelComponent, DayPipe, TranslatePipe],
  templateUrl: './transaction-text.component.html',
  styleUrl: './transactions.component.css'
})
export class TransactionTextComponent {
  @Input({required: true}) transaction!: Transaction;
  @Input({required: true}) categories: Category[] = [];
  /** leaves the fee and the balance out */
  @Input() hidden = false;
  readonly pairLabel = pairLabel;
  readonly paymentText = paymentText;
  readonly wholeOf = wholeOf;

  get label(): string {
    const {move, shop, partner, kind} = this.transaction;
    return move ? t(MOVES[move]) : shop ?? partner ?? t(KIND_NAMES[kind]);
  }

  get details(): string {
    const shown = this.hidden ? {...this.transaction, fee: 0, balanceAfter: null} : this.transaction;
    return details(shown, this.transaction.currency);
  }

  /** What was paid back for this payment and what is left for the user, null if nothing was. */
  get paidBack(): string | null {
    const {paidBack, amount: paid, currency} = this.transaction;
    if (!paidBack) {
      return null;
    }
    return this.hidden ? t('paidBack.partly') : t('paidBack.ownPart', {amount: amount(paidBack, currency), own: amount(-paid - paidBack, currency)});
  }

  get category(): Category | undefined {
    return this.categories.find(({id}) => id === this.transaction.categoryId);
  }

  categoryText(category: Category): string {
    return this.lacksPlace ? `${fullName(category, this.categories)} · ${t('categories.investedIn')}` : choiceName(category, this.categories, this.transaction.investedIn);
  }

  /** The place of an investment matters for the net worth, so it is needed for an excluded one too. */
  get needsCategory(): boolean {
    return (!this.category && !this.transaction.excluded) || this.lacksPlace;
  }

  /** An investment that was not asked where it went, for example one moved there from a deleted category. */
  get lacksPlace(): boolean {
    return !this.transaction.investedIn && this.category?.type === 'INVESTING';
  }

  /** Null if it is none, so its category says what it is. */
  get contribution(): Key | null {
    switch (this.transaction.contribution) {
      case 'BY_USER':
        return 'transactions.paidInByUser';
      case 'BY_OTHERS':
        return 'transactions.paidInByOthers';
      default:
        return null;
    }
  }

  get missingSide(): Key | null {
    const {missingSide, amount} = this.transaction;
    if (missingSide === 'OUTSIDE') {
      return amount < 0 ? 'transfers.movedOut' : 'transfers.movedIn';
    }
    return missingSide ? 'transfers.notUploaded' : null;
  }
}
