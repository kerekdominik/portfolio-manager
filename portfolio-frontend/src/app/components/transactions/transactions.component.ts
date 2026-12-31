import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, forkJoin, of, Subscription, switchMap } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key, t } from '../../core/i18n/i18n';
import { BankAccount, StatementService, Transaction, TransactionPage } from '../services/statement.service';
import { Category, CategoryService, InvestmentAccount } from '../services/category.service';
import { reason } from '../services/reason';
import { categoryName } from '../../shared/category-name/category-name';
import { INVESTMENT_NAMES, pairLabel, SAME_LABELS } from './categories/category-labels';
import { CategorySelectComponent } from './categories/category-select.component';

const MOVES: Record<NonNullable<Transaction['move']>, Key> = {
  TO_POCKET: 'transactions.toPocket', FROM_POCKET: 'transactions.fromPocket', BETWEEN_POCKETS: 'transactions.betweenPockets'
};

@Component({
  selector: 'app-transactions',
  standalone: true,
  imports: [AmountPipe, CategorySelectComponent, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink],
  templateUrl: './transactions.component.html',
  styleUrl: './transactions.component.css'
})
export class TransactionsComponent implements OnInit {
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  accounts: BankAccount[] = [];
  categories: Category[] = [];
  /** null for all accounts */
  account: number | null = null;
  /** only those that need a category */
  withoutCategory = false;
  transactions: Transaction[] = [];
  more = false;
  loadingMore = false;
  moreFailed = false;

  /** the id of the transaction whose pocket is being changed */
  edited: number | null = null;
  madeByOther = false;
  correcting = false;
  correctionError = '';

  /** the id of the transaction whose category is being changed */
  categorised: number | null = null;
  category: number | null = null;
  all = false;
  investedIn: InvestmentAccount | null = null;
  readonly sameLabels = SAME_LABELS;
  readonly pairLabel = pairLabel;
  /** the id of the transaction whose pair is being undone, or could not be */
  undoing: number | null = null;

  private page = 0;
  private request?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly categoryService = inject(CategoryService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    // another screen can link to a part of the list
    const {queryParamMap} = this.route.snapshot;
    this.withoutCategory = queryParamMap.get('withoutCategory') === 'true';
    this.account = Number(queryParamMap.get('account')) || null;
    this.load();
  }

  load(): void {
    this.start();
    this.request = forkJoin([this.statements.accounts(), this.categoryService.list(), this.statements.transactions(0, this.account, this.withoutCategory)])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: ([accounts, categories, page]) => {
          this.accounts = accounts;
          this.categories = categories;
          this.show(page);
        },
        error: err => this.fail(err)
      });
  }

  choose(account: string): void {
    this.account = account ? Number(account) : null;
    this.reload();
  }

  filter(withoutCategory: boolean): void {
    this.withoutCategory = withoutCategory;
    this.reload();
  }

  private reload(): void {
    this.start();
    this.request = this.statements.transactions(0, this.account, this.withoutCategory).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => this.show(page),
      error: err => this.fail(err)
    });
  }

  loadMore(): void {
    this.loadingMore = true;
    this.moreFailed = false;
    this.request = this.statements.transactions(this.page + 1, this.account, this.withoutCategory).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => {
        this.page++;
        this.transactions = [...this.transactions, ...page.transactions];
        this.more = page.more;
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

  categoryOf(transaction: Transaction): string | null {
    const category = this.categories.find(({id}) => id === transaction.categoryId);
    if (!category) {
      return null;
    }
    if (this.lacksPlace(transaction)) {
      return `${categoryName(category)} · ${t('categories.investedIn')}`;
    }
    return transaction.investedIn ? `${categoryName(category)} · ${t(INVESTMENT_NAMES[transaction.investedIn])}` : categoryName(category);
  }

  /** An investment that was not asked where it went, for example one moved there from a deleted category. */
  lacksPlace({categoryId, investedIn}: Transaction): boolean {
    return categoryId !== null && !investedIn && this.isInvesting(categoryId);
  }

  missingSide({missingSide, amount}: Transaction): Key | null {
    if (missingSide === 'OUTSIDE') {
      return amount < 0 ? 'transfers.movedOut' : 'transfers.movedIn';
    }
    return missingSide ? 'transfers.notUploaded' : null;
  }

  editCategory(transaction: Transaction): void {
    this.edited = null;
    this.categorised = transaction.id;
    this.category = transaction.categoryId;
    this.investedIn = transaction.investedIn;
    this.all = false;
    this.correctionError = '';
  }

  /** An investment is only complete with the account it went to. */
  get complete(): boolean {
    return this.category !== null && (this.investedIn !== null || !this.isInvesting(this.category));
  }

  /** The two sides can be on different pages and can have found others, so the list is loaded again. */
  undoPair(transaction: Transaction): void {
    this.edited = null;
    this.categorised = null;
    this.correcting = true;
    this.correctionError = '';
    this.undoing = transaction.id;
    this.statements.undoPair(transaction.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.correcting = false;
        this.undoing = null;
        this.reload();
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  private isTransfer(categoryId: number): boolean {
    return this.categories.some(({id, type}) => id === categoryId && type === 'TRANSFER');
  }

  private isInvesting(categoryId: number): boolean {
    return this.categories.some(({id, type}) => id === categoryId && type === 'INVESTING');
  }

  correctCategory(transaction: Transaction, categoryId: number): void {
    this.correcting = true;
    this.correctionError = '';
    const investedIn = this.isInvesting(categoryId) ? this.investedIn : null;
    this.categoryService.correct(transaction.id, categoryId, this.all, investedIn).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: changed => {
        this.correcting = false;
        this.categorised = null;
        if (this.withoutCategory || this.isTransfer(categoryId)) {
          // the pages have moved without the corrected ones, or the server knows about the other side
          this.reload();
          return;
        }
        const ids = new Set(changed);
        this.transactions = this.transactions.map(listed => ids.has(listed.id) ? {...listed, categoryId, investedIn, missingSide: null} : listed);
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  edit(transaction: Transaction): void {
    this.categorised = null;
    this.edited = transaction.id;
    this.madeByOther = transaction.madeByOther;
    this.correctionError = '';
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
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  label(transaction: Transaction): string {
    if (transaction.move) {
      return t(MOVES[transaction.move]);
    }
    switch (transaction.kind) {
      case 'CARD':
        return transaction.shop || t('transactions.card');
      case 'EXCHANGE':
        return t('transactions.exchange');
      case 'CASH':
        return t('transactions.cash');
      case 'FEE':
        return t('transactions.bankFee');
      case 'INTEREST':
        return t('transactions.interest');
      default:
        return t('transactions.transfer');
    }
  }

  /** An answer that is still on its way belongs to the previous choice. */
  private start(): void {
    this.request?.unsubscribe();
    this.state = 'loading';
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.loadingMore = false;
    this.moreFailed = false;
  }

  private show(page: TransactionPage): void {
    this.page = 0;
    this.transactions = page.transactions;
    this.more = page.more;
    this.state = page.transactions.length ? 'ready' : 'empty';
  }

  private fail(err: unknown): void {
    console.error('Failed to load the transactions', err);
    this.state = 'error';
  }
}
