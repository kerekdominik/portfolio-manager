import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, forkJoin, of, Subscription, switchMap } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key, t } from '../../core/i18n/i18n';
import { BankAccount, StatementService, Transaction, TransactionPage } from '../services/statement.service';
import { Category, CategoryService } from '../services/category.service';
import { reason } from '../services/reason';
import { CategoryChoice, CategoryFormComponent } from './categories/category-form.component';
import { TransactionTextComponent } from './transaction-text.component';

@Component({
  selector: 'app-transactions',
  standalone: true,
  imports: [AmountPipe, CategoryFormComponent, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink, TransactionTextComponent],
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
  /** only those the user has excluded from the figures */
  onlyExcluded = false;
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
  /** the id of the transaction whose pair is being undone, or could not be */
  undoing: number | null = null;
  /** the id of the transaction the user says they paid in or not, if that is not saved yet */
  marking: number | null = null;

  /** the transaction that could not be excluded or included again, and why */
  exclusionError: { id: number; reason: string } | null = null;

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
    this.onlyExcluded = queryParamMap.get('excluded') === 'true';
    this.account = Number(queryParamMap.get('account')) || null;
    this.load();
  }

  load(): void {
    this.start();
    this.request = forkJoin([this.statements.accounts(), this.categoryService.list(), this.statements.transactions(0, this.account, this.withoutCategory, this.onlyExcluded)])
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

  filterExcluded(onlyExcluded: boolean): void {
    this.onlyExcluded = onlyExcluded;
    this.reload();
  }

  private reload(): void {
    this.start();
    this.request = this.statements.transactions(0, this.account, this.withoutCategory, this.onlyExcluded).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => this.show(page),
      error: err => this.fail(err)
    });
  }

  loadMore(): void {
    this.loadingMore = true;
    this.moreFailed = false;
    this.request = this.statements.transactions(this.page + 1, this.account, this.withoutCategory, this.onlyExcluded).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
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
        this.transactions = this.transactions.map(listed => listed.id === marked.id ? marked : listed);
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  exclude({id, excluded}: Transaction): void {
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.marking = null;
    this.correcting = true;
    this.exclusionError = null;
    this.statements.exclude(id, !excluded).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: changed => {
        this.correcting = false;
        if (this.withoutCategory || this.onlyExcluded) {
          // it may be no longer in this part of the list
          this.reload();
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
        this.reload();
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
        if (this.withoutCategory || category.type === 'TRANSFER' || this.transactions.some(({id, contribution}) => contribution && ids.has(id))) {
          // the pages have moved without the corrected ones, or the server knows about the other side or who paid it in
          this.reload();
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
      },
      error: err => {
        this.correcting = false;
        this.correctionError = reason(err, t('transactions.correctFailed'));
      }
    });
  }

  /** An answer that is still on its way belongs to the previous choice. */
  private start(): void {
    this.request?.unsubscribe();
    this.state = 'loading';
    this.edited = null;
    this.categorised = null;
    this.undoing = null;
    this.marking = null;
    this.exclusionError = null;
    this.loadingMore = false;
    this.moreFailed = false;
  }

  private show(page: TransactionPage): void {
    this.page = 0;
    this.transactions = page.transactions;
    this.more = page.more;
    this.state = page.transactions.length ? 'ready' : 'empty';
  }

  get emptyText(): Key {
    if (this.onlyExcluded || this.withoutCategory) {
      return 'transactions.noneFits';
    }
    return this.account === null ? 'transactions.empty' : 'transactions.emptyAccount';
  }

  private fail(err: unknown): void {
    console.error('Failed to load the transactions', err);
    this.state = 'error';
  }
}
