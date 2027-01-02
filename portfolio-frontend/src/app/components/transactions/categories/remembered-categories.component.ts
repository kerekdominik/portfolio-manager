import '../texts';
import { Component, DestroyRef, EventEmitter, inject, Input, OnInit, Output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { Observable } from 'rxjs';
import { t } from '../../../core/i18n/i18n';
import { amount, day, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CategoryLabelComponent } from '../../../shared/category-name/category-label.component';
import { wholeOf } from '../../../shared/category-name/category-name';
import { Category, InvestmentAccount } from '../../services/category.service';
import { reason } from '../../services/reason';
import { Remembered, SortOutService } from '../../services/sort-out.service';
import { choiceName, sameName } from './category-labels';
import { CategorySelectComponent } from './category-select.component';

/** What is filled in for shops, partners and kinds, to change or forget it. */
@Component({
  selector: 'app-remembered-categories',
  standalone: true,
  imports: [CategoryLabelComponent, CategorySelectComponent, MatProgressSpinner, TranslatePipe],
  templateUrl: './remembered-categories.component.html',
  styleUrl: '../transactions.component.css'
})
export class RememberedCategoriesComponent implements OnInit {
  @Input({required: true}) categories: Category[] = [];
  /** the transactions of the categories can have changed */
  @Output() readonly changed = new EventEmitter<void>();
  readonly sameName = sameName;
  readonly choiceName = choiceName;
  readonly wholeOf = wholeOf;
  state: 'loading' | 'error' | 'ready' = 'loading';
  remembered: Remembered[] = [];
  edited: Remembered | null = null;
  category: number | null = null;
  investedIn: InvestmentAccount | null = null;
  busy = false;
  errorMessage = '';
  /** the one that could not be changed or forgotten */
  failed: Remembered | null = null;

  private readonly service = inject(SortOutService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.service.remembered().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: remembered => {
        this.remembered = remembered;
        this.edited = null;
        this.busy = false;
        this.state = 'ready';
      },
      error: err => {
        console.error('Failed to load what is remembered', err);
        this.busy = false;
        this.state = 'error';
      }
    });
  }

  /** Undefined if the user decides each time. */
  categoryOf({categoryId}: Remembered): Category | undefined {
    return this.categories.find(({id}) => id === categoryId);
  }

  /** The last transaction tells partners apart that have no name or the same one. */
  details({transactions, lastDay, lastAmount, lastCurrency}: Remembered): string {
    const count = t(transactions === 1 ? 'accounts.addedOne' : 'accounts.addedMany', {count: transactions});
    return lastDay && lastAmount !== null && lastCurrency
      ? `${count} · ${t('remembered.last', {day: day(lastDay), amount: amount(lastAmount, lastCurrency)})}` : count;
  }

  edit(remembered: Remembered): void {
    this.edited = remembered;
    this.category = remembered.categoryId;
    this.investedIn = remembered.investedIn;
    this.failed = null;
  }

  get investing(): boolean {
    return this.categories.some(({id, type}) => id === this.category && type === 'INVESTING');
  }

  save(remembered: Remembered): void {
    if (this.category !== null) {
      this.send(remembered, this.service.change(remembered.id, {categoryId: this.category, investedIn: this.investing ? this.investedIn : null}));
    }
  }

  decideEachTime(remembered: Remembered): void {
    this.send(remembered, this.service.change(remembered.id, {decideEachTime: true}));
  }

  forget(remembered: Remembered): void {
    this.send(remembered, this.service.forget(remembered.id));
  }

  private send(remembered: Remembered, request: Observable<void>): void {
    this.busy = true;
    this.failed = null;
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.load();
        this.changed.emit();
      },
      error: err => {
        this.busy = false;
        this.failed = remembered;
        this.errorMessage = reason(err, t('transactions.correctFailed'));
      }
    });
  }
}
