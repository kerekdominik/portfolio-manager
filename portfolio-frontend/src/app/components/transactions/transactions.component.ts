import './texts';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { catchError, forkJoin, of, Subscription, switchMap, timer } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key, locale, t } from '../../core/i18n/i18n';
import {
  ALL_TRANSACTIONS, BankAccount, BillPayment, paramsOf, SearchText, StatementService, Transaction, TransactionFilter, TransactionPage
} from '../services/statement.service';
import { Category, CategoryService } from '../services/category.service';
import { toIsoDate } from '../services/dates';
import { reason } from '../services/reason';
import { CategoryChoice, CategoryFormComponent } from './categories/category-form.component';
import { filtersInUse, filterOf, searchOf } from './filters/filter';
import { TransactionFiltersComponent } from './filters/transaction-filters.component';
import { KeepHeightDirective } from '../../shared/keep-height/keep-height.directive';
import { PaidBackComponent } from './paid-back/paid-back.component';
import { TransactionTextComponent } from './transaction-text.component';

/** Milliseconds without a key before the search starts. */
const TYPING_PAUSE = 300;

@Component({
  selector: 'app-transactions',
  standalone: true,
  imports: [AmountPipe, CategoryFormComponent, DayPipe, TranslatePipe, KeepHeightDirective, MatProgressSpinner, PaidBackComponent, RouterLink, TransactionFiltersComponent, TransactionTextComponent],
  templateUrl: './transactions.component.html',
  styleUrl: './transactions.component.css'
})
export class TransactionsComponent implements OnInit {
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  accounts: BankAccount[] = [];
  categories: Category[] = [];
  filter: TransactionFilter = ALL_TRANSACTIONS;
  /** as it is typed, the list can still be that of an earlier one */
  text = '';
  /** the address has something that could not be shown */
  linkRefused = false;
  transactions: Transaction[] = [];
  /** the payments that money received was probably paid back for, by its id */
  suggestedPayments: Record<number, BillPayment[]> = {};
  found = 0;
  more = false;
  loadingMore = false;
  moreFailed = false;

  /** the id of the transaction whose pocket is being changed */
  edited: number | null = null;
  madeByOther = false;
  correcting = false;
  /** the list is loaded again after a correction, and stays as it is until then */
  refreshing = false;
  correctionError = '';

  /** the id of the transaction whose category is being changed */
  categorised: number | null = null;
  /** the id of the transaction whose pair is being undone, or could not be */
  undoing: number | null = null;
  /** the id of the transaction the user says they paid in or not, if that is not saved yet */
  marking: number | null = null;

  /** the transaction that could not be excluded or included again, and why */
  exclusionError: { id: number; reason: string } | null = null;

  private page = 0;
  /** what the list is of, null for no text */
  private search: SearchText | null = null;
  private startingAgain = false;
  private request?: Subscription;
  private typing?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly categoryService = inject(CategoryService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(address => this.follow(address));
  }

  /** The address says which transactions are shown, but not the text, which can be a name. The choices change it, and so do links and going back. */
  private follow(address: ParamMap): void {
    const filter = filterOf(address, toIsoDate(new Date()));
    if (!filter) {
      this.startAgain();
      return;
    }
    this.linkRefused = this.startingAgain;
    this.startingAgain = false;
    this.filter = filter;
    if (this.categories.length) {
      this.reload();
    } else {
      this.load();
    }
  }

  /** With all transactions, because the address has something that cannot be shown. */
  private startAgain(): void {
    this.text = '';
    this.start();
    this.startingAgain = true;
    this.goTo(ALL_TRANSACTIONS);
  }

  /** The choices before are no pages of their own to go back to. */
  goTo(filter: TransactionFilter): void {
    void this.router.navigate([], {relativeTo: this.route, queryParams: paramsOf(filter), replaceUrl: true});
  }

  load(): void {
    this.start();
    this.request = forkJoin([this.statements.accounts(), this.categoryService.list(), this.statements.transactions(0, this.filter, this.search)])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: ([accounts, categories, page]) => {
          this.accounts = accounts;
          this.categories = categories;
          this.show([page]);
        },
        error: err => this.fail(err)
      });
  }

  type(text: string): void {
    this.text = text;
    this.typing?.unsubscribe();
    this.typing = timer(TYPING_PAUSE).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.reload());
  }

  clear(): void {
    this.text = '';
    // also if the address has no choice, because one can be on its way there
    this.goTo(ALL_TRANSACTIONS);
    if (!this.addressHasChoices) {
      this.filter = {...ALL_TRANSACTIONS};
      this.reload();
    }
  }

  get foundText(): string {
    return t('transactions.found', {count: this.found.toLocaleString(locale())});
  }

  get emptyText(): Key {
    return this.search || filtersInUse(this.filter).length ? 'transactions.noneFits' : 'transactions.empty';
  }

  /** After a correction: as many pages as are shown, which stay until the new ones are there. */
  refresh(): void {
    // a page that is still on its way is from before the correction
    this.request?.unsubscribe();
    this.loadingMore = false;
    this.refreshing = true;
    const pages = Array.from({length: this.page + 1}, (_, page) => this.statements.transactions(page, this.filter, this.search));
    this.request = forkJoin(pages).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: loaded => this.show(loaded),
      error: err => this.fail(err)
    });
  }

  /** For another choice, from the first page on. */
  reload(): void {
    this.start();
    this.request = this.statements.transactions(0, this.filter, this.search).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => this.show([page]),
      error: err => this.fail(err)
    });
  }

  loadMore(): void {
    this.loadingMore = true;
    this.moreFailed = false;
    this.request = this.statements.transactions(this.page + 1, this.filter, this.search).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => {
        this.page++;
        this.transactions = [...this.transactions, ...page.transactions];
        this.suggestedPayments = {...this.suggestedPayments, ...page.suggestedPayments};
        this.more = page.more;
        this.found = page.found;
        this.loadingMore = false;
      },
      error: err => {
        console.error('Failed to load more transactions', err);
        this.moreFailed = true;
        this.loadingMore = false;
      }
    });
  }

  /** the names to pick from; those of accounts with the same name are not told apart */
  pocketNames(transaction: Transaction): string[] {
    return this.accounts.filter(({name, currency}) => name === transaction.accountName && currency === transaction.currency)
      .flatMap(({pockets}) => pockets.map(({name}) => name));
  }

  editCategory(transaction: Transaction): void {
    this.edited = null;
    this.undoing = null;
    this.marking = null;
    this.categorised = transaction.id;
    this.correctionError = '';
    this.exclusionError = null;
  }

  mark(transaction: Transaction, byUser: boolean): void {
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.correcting = true;
    this.correctionError = '';
    this.marking = transaction.id;
    this.exclusionError = null;
    this.statements.markContribution(transaction.id, byUser).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: marked => {
        this.correcting = false;
        this.marking = null;
        if (this.correctedMayNotFit) {
          this.refresh();
          return;
        }
        this.transactions = this.transactions.map(listed => listed.id === marked.id ? marked : listed);
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  exclude({id, excluded, paidBack, paidBackFor}: Transaction): void {
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.marking = null;
    this.correcting = true;
    this.exclusionError = null;
    this.statements.exclude(id, !excluded).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: changed => {
        this.correcting = false;
        if (this.filter.withoutCategory || this.filter.excluded || paidBack || paidBackFor) {
          // it may be no longer in this part of the list, and the rest of a split bill changes with it
          this.refresh();
          return;
        }
        this.transactions = this.transactions.map(listed => listed.id === id ? changed : listed);
      },
      error: err => {
        this.correcting = false;
        this.exclusionError = {id, reason: reason(err, t('transactions.correctFailed'))};
      }
    });
  }

  /** The two sides can be on different pages and can have found others, so the list is loaded again. */
  undoPair(transaction: Transaction): void {
    this.edited = null;
    this.categorised = null;
    this.correcting = true;
    this.correctionError = '';
    this.marking = null;
    this.undoing = transaction.id;
    this.exclusionError = null;
    this.statements.undoPair(transaction.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.correcting = false;
        this.undoing = null;
        this.refresh();
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  correctCategory(transaction: Transaction, {category, all, investedIn}: CategoryChoice): void {
    this.correcting = true;
    this.correctionError = '';
    this.categoryService.correct(transaction.id, category.id, all, investedIn).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: changed => {
        this.correcting = false;
        this.categorised = null;
        const ids = new Set(changed);
        if (!all || category.type === 'INVESTING') {
          // a category remembered for a person does not say what this money is, any other does
          this.dropSuggestions(changed);
        }
        if (this.correctedMayNotFit || category.type === 'TRANSFER'
          || this.transactions.some(({id, contribution, paidBackFor}) => contribution && ids.has(id) || paidBackFor && ids.has(paidBackFor.transactionId))) {
          // the pages have moved without the corrected ones, or the server knows about the other side or who paid it in, or the money paid back follows its payment
          this.refresh();
          return;
        }
        this.transactions = this.transactions.map(listed => ids.has(listed.id) ? {...listed, categoryId: category.id, investedIn, missingSide: null} : listed);
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  /** The user has said what this money is. */
  dropSuggestions(ids: number[]): void {
    this.suggestedPayments = Object.fromEntries(Object.entries(this.suggestedPayments).filter(([id]) => !ids.includes(Number(id))));
  }

  edit(transaction: Transaction): void {
    this.categorised = null;
    this.marking = null;
    this.edited = transaction.id;
    this.madeByOther = transaction.madeByOther;
    this.correctionError = '';
    this.exclusionError = null;
  }

  correct(transaction: Transaction, typed: string): void {
    const name = typed.replace(/\s+/g, ' ').trim() || null;
    this.correcting = true;
    this.correctionError = '';
    this.statements.correct(transaction.id, name, this.madeByOther).pipe(
      // the list of pockets can have changed with it
      switchMap(() => this.statements.accounts().pipe(catchError(err => {
        // the correction is saved, only the suggested names stay as they were
        console.error('Failed to load the pockets again', err);
        return of(this.accounts);
      }))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: accounts => {
        const corrected = {...transaction, pocket: name, madeByOther: this.madeByOther, confirmed: true};
        this.transactions = this.transactions.map(listed => listed.id === transaction.id ? corrected : listed);
        this.accounts = accounts;
        this.correcting = false;
        this.edited = null;
        if (this.correctedMayNotFit) {
          this.refresh();
        }
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  /** Nothing can be pressed until the last correction is saved and shown. */
  get busy(): boolean {
    return this.correcting || this.refreshing;
  }

  /** A corrected transaction may not belong to the list any more. */
  private get correctedMayNotFit(): boolean {
    return this.search !== null || this.filter.category !== null || this.filter.withoutCategory;
  }

  /** An answer that is still on its way belongs to the previous choice. */
  private start(): void {
    this.request?.unsubscribe();
    this.typing?.unsubscribe();
    this.search = searchOf(this.text, this.categories);
    this.state = 'loading';
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.marking = null;
    this.exclusionError = null;
    this.loadingMore = false;
    this.moreFailed = false;
    this.refreshing = false;
  }

  private show(pages: TransactionPage[]): void {
    const last = pages.at(-1);
    this.page = pages.length - 1;
    this.transactions = pages.flatMap(({transactions}) => transactions);
    this.suggestedPayments = Object.assign({}, ...pages.map(({suggestedPayments}) => suggestedPayments));
    this.more = last?.more ?? false;
    this.found = last?.found ?? 0;
    this.moreFailed = false;
    this.refreshing = false;
    this.state = this.transactions.length ? 'ready' : 'empty';
  }

  private get addressHasChoices(): boolean {
    return this.route.snapshot.queryParamMap.keys.length > 0;
  }

  private fail(err: unknown): void {
    this.refreshing = false;
    console.error('Failed to load the transactions', err);
    if (err instanceof HttpErrorResponse && [400, 404].includes(err.status) && this.addressHasChoices) {
      this.startAgain();
      return;
    }
    this.state = 'error';
  }
}
