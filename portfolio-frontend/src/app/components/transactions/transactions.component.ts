import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { forkJoin, Subscription } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { t } from '../../core/i18n/i18n';
import { BankAccount, StatementService, Transaction, TransactionPage } from '../services/statement.service';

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

  label(transaction: Transaction): string {
    switch (transaction.kind) {
      case 'CARD':
        return transaction.shop || t('transactions.card');
      case 'EXCHANGE':
        return t('transactions.exchange');
      default:
        return t('transactions.transfer');
    }
  }

  /** An answer that is still on its way belongs to the previous choice. */
  private start(): void {
    this.request?.unsubscribe();
    this.state = 'loading';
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
