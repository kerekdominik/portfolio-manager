import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of, Subscription, switchMap } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key, t } from '../../core/i18n/i18n';
import { BankAccount, StatementService, Transaction, TransactionPage } from '../services/statement.service';
import { reason } from '../services/reason';

const MOVES: Record<NonNullable<Transaction['move']>, Key> = {
  TO_POCKET: 'transactions.toPocket', FROM_POCKET: 'transactions.fromPocket', BETWEEN_POCKETS: 'transactions.betweenPockets'
};

@Component({
  selector: 'app-transactions',
  standalone: true,
  imports: [AmountPipe, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink],
  templateUrl: './transactions.component.html',
  styleUrl: './transactions.component.css'
})
export class TransactionsComponent implements OnInit {
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  accounts: BankAccount[] = [];
  /** null for all accounts */
  account: number | null = null;
  transactions: Transaction[] = [];
  more = false;
  loadingMore = false;
  moreFailed = false;

  /** the id of the transaction whose pocket is being changed */
  edited: number | null = null;
  madeByOther = false;
  correcting = false;
  correctionError = '';

  private page = 0;
  private request?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.start();
    this.request = forkJoin([this.statements.accounts(), this.statements.transactions(0, this.account)])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: ([accounts, page]) => {
          this.accounts = accounts;
          this.show(page);
        },
        error: err => this.fail(err)
      });
  }

  choose(account: string): void {
    this.account = account ? Number(account) : null;
    this.start();
    this.request = this.statements.transactions(0, this.account).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: page => this.show(page),
      error: err => this.fail(err)
    });
  }

  loadMore(): void {
    this.loadingMore = true;
    this.moreFailed = false;
    this.request = this.statements.transactions(this.page + 1, this.account).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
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

  edit(transaction: Transaction): void {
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
