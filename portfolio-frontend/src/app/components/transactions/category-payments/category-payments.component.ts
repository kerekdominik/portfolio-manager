import '../texts';
import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, ActivatedRouteSnapshot, Params, RouterLink } from '@angular/router';
import { forkJoin, Observable, Subscription } from 'rxjs';
import { t } from '../../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { FigureComponent } from '../../../shared/cash-flow/figure.component';
import { amountsHidden, rememberAmountsHidden } from '../../../shared/cash-flow/hidden-amounts';
import { MonthBars, MonthsComponent } from '../../../shared/cash-flow/months.component';
import { monthNames, Period, periodBetween, periodName } from '../../../shared/cash-flow/period';
import { isJointView, viewParam } from '../../../shared/cash-flow/view';
import { CategoryLabelComponent } from '../../../shared/category-name/category-label.component';
import { categoryName, fullName, wholeOf } from '../../../shared/category-name/category-name';
import { CashFlowService, CategoryPayments, Days, Payment, SubcategoryAmount } from '../../services/cash-flow.service';
import { Category, CategoryService } from '../../services/category.service';
import { KeepHeightDirective } from '../../../shared/keep-height/keep-height.directive';
import { reason } from '../../services/reason';
import { StatementService, Transaction } from '../../services/statement.service';
import { CategoryChoice, CategoryFormComponent } from '../categories/category-form.component';
import { PaidBackComponent } from '../paid-back/paid-back.component';
import { TransactionTextComponent } from '../transaction-text.component';

/** What makes up the figure of a category, or of one of its subcategories, in the cash flow of a period. */
@Component({
  selector: 'app-category-payments',
  standalone: true,
  imports: [
    CategoryFormComponent, CategoryLabelComponent, DayPipe, FigureComponent, KeepHeightDirective, MatProgressSpinner, MonthsComponent, PaidBackComponent, RouterLink, TransactionTextComponent, TranslatePipe
  ],
  templateUrl: './category-payments.component.html',
  styleUrls: ['../transactions.component.css', './category-payments.component.css']
})
export class CategoryPaymentsComponent implements OnInit {
  readonly categoryName = categoryName;
  readonly fullName = fullName;
  readonly wholeOf = wholeOf;
  readonly monthNames = monthNames;
  readonly periodName = periodName;

  state: 'loading' | 'error' | 'ready' = 'loading';
  hidden = amountsHidden();
  /** the figures, with the first page. They stay for the links while those of another subcategory are loaded */
  found?: CategoryPayments;
  payments: Payment[] = [];
  more = false;
  loadingMore = false;
  moreFailed = false;
  categories: Category[] = [];
  /** the id of the transaction whose category is being changed */
  corrected: number | null = null;
  correcting = false;
  correctionError = '';
  /** the transaction that could not be excluded or included again, and why */
  exclusionError: { id: number; reason: string } | null = null;

  /** what the address asks for, which can be a subcategory */
  categoryId = 0;
  private days: Days = null;
  /** null for all accounts */
  private account: number | null = null;
  /** whether it is of joint accounts */
  joint = false;
  private pages = 1;
  private request?: Subscription;
  private readonly cashFlow = inject(CashFlowService);
  private readonly categoryService = inject(CategoryService);
  private readonly statements = inject(StatementService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    // the same screen stays when the user narrows the payments to a subcategory
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.follow(this.route.snapshot));
  }

  private follow({paramMap, queryParamMap}: ActivatedRouteSnapshot): void {
    const from = queryParamMap.get('from');
    const to = queryParamMap.get('to');
    this.categoryId = Number(paramMap.get('id'));
    this.days = from && to ? {from, to} : null;
    this.account = Number(queryParamMap.get('account')) || null;
    this.joint = isJointView(queryParamMap);
    this.exclusionError = null;
    if (this.found && !this.idsOf(this.found).includes(this.categoryId)) {
      this.found = undefined;
    }
    this.load();
  }

  load(): void {
    // an answer that is still on its way belongs to the previous choice
    this.request?.unsubscribe();
    this.loadingMore = false;
    this.state = 'loading';
    this.pages = 1;
    this.request = forkJoin([this.categoryService.list(), this.page(0)]).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ([categories, first]) => {
        this.categories = categories;
        this.show([first]);
      },
      error: err => this.fail(err)
    });
  }

  loadMore(): void {
    this.loadingMore = true;
    this.moreFailed = false;
    this.request = this.page(this.pages).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: next => {
        this.pages++;
        this.payments = [...this.payments, ...next.payments];
        this.more = next.more;
        this.loadingMore = false;
      },
      error: err => {
        console.error('Failed to load more payments', err);
        this.moreFailed = true;
        this.loadingMore = false;
      }
    });
  }

  edit({id}: Transaction): void {
    this.corrected = id;
    this.correctionError = '';
    this.exclusionError = null;
  }

  correct({id}: Transaction, {category, all, investedIn}: CategoryChoice): void {
    this.correcting = true;
    this.correctionError = '';
    this.categoryService.correct(id, category.id, all, investedIn).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.loadAgain(),
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  exclude({id, excluded}: Transaction): void {
    this.corrected = null;
    this.correcting = true;
    this.exclusionError = null;
    this.statements.exclude(id, !excluded).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.loadAgain(),
      error: err => {
        this.correcting = false;
        this.exclusionError = {id, reason: reason(err, t('transactions.correctFailed'))};
      }
    });
  }

  /** Money paid back was linked to its payment or is no longer, so it can have got into the category or out of it. */
  linked(): void {
    this.corrected = null;
    this.exclusionError = null;
    this.correcting = true;
    this.loadAgain();
  }

  /** As many pages as are shown, which stay until the new ones are there. */
  private loadAgain(): void {
    // a page that is still on its way is from before the correction
    this.request?.unsubscribe();
    this.loadingMore = false;
    this.request = forkJoin(Array.from({length: this.pages}, (_, page) => this.page(page))).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: pages => this.show(pages),
      error: err => this.fail(err)
    });
  }

  private page(page: number): Observable<CategoryPayments> {
    return this.cashFlow.payments(this.categoryId, this.days, this.account, this.joint, page);
  }

  private show(pages: CategoryPayments[]): void {
    this.found = pages[0];
    this.payments = pages.flatMap(({payments}) => payments);
    this.more = pages.at(-1)?.more ?? false;
    this.moreFailed = false;
    this.endCorrection();
    this.state = 'ready';
  }

  private fail(err: unknown): void {
    console.error('Failed to load the payments of a category', err);
    this.endCorrection();
    this.state = 'error';
  }

  private endCorrection(): void {
    this.correcting = false;
    this.corrected = null;
  }

  toggleHidden(): void {
    this.hidden = !this.hidden;
    rememberAmountsHidden(this.hidden);
  }

  /** What the links narrow the payments to. Those without a figure in the period come last, as their payments can be excluded. */
  subcategoriesOf({category: {id: categoryId, subcategories}}: CategoryPayments): SubcategoryAmount[] {
    const others = this.categories.filter(({id, parentId}) => parentId === categoryId && !subcategories.some(one => one.id === id));
    return [...subcategories, ...others.map(({id, name, fixed}) => ({id, name, fixed, amount: 0}))];
  }

  private idsOf(found: CategoryPayments): number[] {
    return [found.category, ...this.subcategoriesOf(found)].map(({id}) => id);
  }

  /** The category or subcategory the payments are of, undefined until the categories are loaded. */
  get category(): Category | undefined {
    return this.categories.find(({id}) => id === this.categoryId);
  }

  periodOf({from, to}: CategoryPayments): Period {
    return periodBetween(from, to);
  }

  /** The days, account and view that are shown, for the cash flow the user came from and for the other payments of the category. */
  get params(): Params {
    const {from, to} = this.found ?? this.days ?? {};
    return {from, to, account: this.account, view: viewParam(this.joint)};
  }

  get isIncome(): boolean {
    return this.category?.type === 'INCOME';
  }

  bars({months}: CategoryPayments): MonthBars[] {
    const kind = this.isIncome ? 'in' : 'out';
    return months.map(({amount, ...month}) => ({...month, bars: [{amount, kind}]}));
  }
}
