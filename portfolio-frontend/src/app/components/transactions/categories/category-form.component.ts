import '../texts';
import { Component, EventEmitter, Input, OnInit, Output } from '@angular/core';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Category, InvestmentAccount } from '../../services/category.service';
import { Transaction } from '../../services/statement.service';
import { SAME_LABELS } from './category-labels';
import { CategorySelectComponent } from './category-select.component';

export interface CategoryChoice {
  category: Category;
  /** also for all others of the same shop, partner or kind, past and future */
  all: boolean;
  /** for an investing category only */
  investedIn: InvestmentAccount | null;
}

/** Asks for the category of a transaction. Whoever shows it saves the choice. */
@Component({
  selector: 'app-category-form',
  standalone: true,
  imports: [CategorySelectComponent, TranslatePipe],
  templateUrl: './category-form.component.html',
  styleUrl: '../transactions.component.css'
})
export class CategoryFormComponent implements OnInit {
  @Input({required: true}) transaction!: Transaction;
  @Input({required: true}) categories: Category[] = [];
  @Input({required: true}) saving = false;
  /** why the choice could not be saved, empty if nothing went wrong */
  @Input({required: true}) error = '';
  @Output() readonly chosen = new EventEmitter<CategoryChoice>();
  @Output() readonly cancelled = new EventEmitter<void>();
  readonly sameLabels = SAME_LABELS;
  categoryId: number | null = null;
  investedIn: InvestmentAccount | null = null;
  all = false;

  ngOnInit(): void {
    const {categoryId, investedIn, rememberedBy, decideEachTime} = this.transaction;
    this.categoryId = categoryId;
    this.investedIn = investedIn;
    // a shop mostly has one category, unless the user said otherwise. As in the preview only for the first one
    this.all = rememberedBy === 'SHOP' && categoryId === null && !decideEachTime;
  }

  /** Null until it is complete: an investment needs the account it went to. */
  get choice(): CategoryChoice | null {
    const category = this.categories.find(({id}) => id === this.categoryId);
    if (!category) {
      return null;
    }
    const investing = category.type === 'INVESTING';
    return investing && !this.investedIn ? null : {category, all: this.all, investedIn: investing ? this.investedIn : null};
  }

  save(): void {
    if (this.choice) {
      this.chosen.emit(this.choice);
    }
  }
}
