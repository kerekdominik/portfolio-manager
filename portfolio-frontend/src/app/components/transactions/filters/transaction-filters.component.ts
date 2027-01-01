import '../texts';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { Key } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Category } from '../../services/category.service';
import { toIsoDate } from '../../services/dates';
import { BankAccount, TRANSACTION_ORDERS, TransactionFilter, TransactionOrder } from '../../services/statement.service';
import { CategorySelectComponent } from '../categories/category-select.component';
import { amountsFit, daysFit, filtersInUse, numberOf } from './filter';

const ORDER_NAMES: Record<TransactionOrder, Key> = {
  NEWEST: 'transactions.newest', OLDEST: 'transactions.oldest', LARGEST: 'transactions.largestFirst', SMALLEST: 'transactions.smallestFirst'
};

/** What to search for, the filters and the order of the list of transactions. */
@Component({
  selector: 'app-transaction-filters',
  standalone: true,
  imports: [CategorySelectComponent, TranslatePipe],
  templateUrl: './transaction-filters.component.html',
  styleUrls: ['../transactions.component.css', './transaction-filters.component.css']
})
export class TransactionFiltersComponent {
  @Input({required: true}) accounts: BankAccount[] = [];
  @Input({required: true}) categories: Category[] = [];
  @Input({required: true}) text = '';
  @Output() readonly typed = new EventEmitter<string>();
  @Output() readonly changed = new EventEmitter<TransactionFilter>();
  @Output() readonly cleared = new EventEmitter<void>();

  readonly orders = TRANSACTION_ORDERS;
  readonly orderNames = ORDER_NAMES;
  /** on a phone, elsewhere they are always shown */
  open = false;
  chosen!: TransactionFilter;
  /** as they were typed, also if they do not fit */
  from = '';
  to = '';
  smallest = '';
  largest = '';
  wrongDays = false;
  wrongAmounts = false;

  @Input({required: true}) set filter(filter: TransactionFilter) {
    this.chosen = filter;
    this.from = filter.from ?? '';
    this.to = filter.to ?? '';
    this.smallest = filter.smallest?.toString() ?? '';
    this.largest = filter.largest?.toString() ?? '';
    this.wrongDays = false;
    this.wrongAmounts = false;
  }

  get inUse(): number {
    return filtersInUse(this.chosen).length;
  }

  get canClear(): boolean {
    return !!this.text || this.inUse > 0 || this.chosen.sort !== 'NEWEST' || this.wrongDays || this.wrongAmounts;
  }

  clear(): void {
    if (this.canClear) {
      this.cleared.emit();
    }
  }

  choose(choice: Partial<TransactionFilter>): void {
    // kept, because the next choice can come before the address has this one
    this.chosen = {...this.chosen, ...choice};
    this.changed.emit(this.chosen);
  }

  chooseAccount(account: string): void {
    this.choose({account: numberOf(account)});
  }

  chooseDirection(direction: string): void {
    this.choose({direction: direction ? direction as TransactionFilter['direction'] : null});
  }

  chooseOrder(order: string): void {
    this.choose({sort: order as TransactionOrder});
  }

  chooseDays(from: string, to: string): void {
    this.from = from;
    this.to = to;
    this.wrongDays = !daysFit(from || null, to || null, toIsoDate(new Date()));
    if (!this.wrongDays) {
      this.choose({from: from || null, to: to || null});
    }
  }

  chooseAmounts(smallest: string, largest: string): void {
    this.smallest = smallest;
    this.largest = largest;
    this.wrongAmounts = !amountsFit(smallest, largest);
    if (!this.wrongAmounts) {
      this.choose({smallest: numberOf(smallest), largest: numberOf(largest)});
    }
  }
}
