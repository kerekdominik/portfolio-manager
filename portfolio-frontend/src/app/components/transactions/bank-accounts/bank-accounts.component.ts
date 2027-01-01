import '../texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { filter, forkJoin, Observable } from 'rxjs';
import { ConfirmDialogComponent } from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { AmountPipe, day, DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Key, t } from '../../../core/i18n/i18n';
import { BankAccount, Pocket, StatementImport, StatementService } from '../../services/statement.service';
import { reason } from '../../services/reason';

/** The bank accounts with what was uploaded to them, to take back an import or a whole account. */
@Component({
  selector: 'app-bank-accounts',
  standalone: true,
  imports: [AmountPipe, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink],
  templateUrl: './bank-accounts.component.html',
  styleUrls: ['../transactions.component.css', './bank-accounts.component.css']
})
export class BankAccountsComponent implements OnInit {
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  accounts: { account: BankAccount; imports: StatementImport[] }[] = [];
  /** something is being removed */
  busy = false;
  errorMessage = '';

  private readonly dialog = inject(MatDialog);
  private readonly statements = inject(StatementService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  /** @param quietly keep the accounts on screen while they are loaded again */
  load(quietly = false): void {
    if (!quietly) {
      this.state = 'loading';
    }
    forkJoin([this.statements.accounts(), this.statements.imports()]).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ([accounts, imports]) => {
        this.accounts = accounts.map(account => ({account, imports: imports.filter(({accountId}) => accountId === account.id)}));
        this.state = accounts.length ? 'ready' : 'empty';
        this.busy = false;
      },
      error: err => {
        console.error('Failed to load the bank accounts', err);
        this.state = 'error';
        this.busy = false;
      }
    });
  }

  undo(statementImport: StatementImport): void {
    const message = t('accounts.confirmUndo', {
      count: statementImport.rowCount, from: day(statementImport.firstDay), to: day(statementImport.lastDay)
    });
    this.confirm(message, 'accounts.undo', this.statements.undo(statementImport.id), 'accounts.undoFailed');
  }

  delete(account: BankAccount): void {
    this.confirm(t('accounts.confirmDelete', {name: account.name}), 'common.delete',
      this.statements.deleteAccount(account.id), 'accounts.deleteFailed');
  }

  /** null if nothing is saved */
  total({available, inPockets}: BankAccount): number | null {
    return available === null && inPockets === null ? null : (available ?? 0) + (inPockets ?? 0);
  }

  share(pocket: Pocket, checkbox: HTMLInputElement): void {
    const shared = checkbox.checked;
    this.errorMessage = '';
    this.busy = true;
    this.statements.share(pocket.id, shared).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        pocket.shared = shared;
        this.busy = false;
      },
      error: err => {
        checkbox.checked = pocket.shared;
        this.busy = false;
        this.errorMessage = reason(err, t('accounts.shareFailed'));
      }
    });
  }

  private confirm(message: string, action: Key, request: Observable<void>, failure: Key): void {
    this.errorMessage = '';
    this.dialog.open(ConfirmDialogComponent, {data: {message, action}}).afterClosed().pipe(filter(Boolean)).subscribe(() => {
      this.busy = true;
      request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => this.load(true),
        error: (err: HttpErrorResponse) => {
          this.errorMessage = reason(err, t(failure));
          if (err.status === 404) {
            // already removed, for example in another tab
            this.load(true);
          } else {
            this.busy = false;
          }
        }
      });
    });
  }
}
