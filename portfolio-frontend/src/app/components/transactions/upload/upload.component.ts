import '../texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Key, t } from '../../../core/i18n/i18n';
import { AccountChoice, BankAccount, StatementRow, StatementSection, StatementService } from '../../services/statement.service';
import { reason } from '../../services/reason';

/** The server takes a little more, but the form around the file counts as well. */
const MAX_BYTES = 1_000_000;
/** A year of rows would make the page slow. */
const ROWS_AT_FIRST = 200;

/** A part of the statement with what the user chose for it. */
interface Part extends StatementSection {
  /** the id of an account, 'new', or empty while nothing is chosen */
  choice: string;
  /** the choice that the rows were last compared with */
  compared: string;
  newName: string;
  joint: boolean;
  showAll: boolean;
}

@Component({
  selector: 'app-upload',
  standalone: true,
  imports: [AmountPipe, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink],
  templateUrl: './upload.component.html',
  styleUrls: ['../transactions.component.css', './upload.component.css']
})
export class UploadComponent implements OnInit {
  state: 'loading' | 'error' | 'ready' | 'done' = 'loading';
  parts: Part[] = [];
  /** a request is on its way */
  busy = false;
  /** it is the one that saves, so nothing may be changed until it is answered */
  saving = false;
  errorMessage = '';
  /** the user wants to save although the balances do not add up */
  confirmed = false;
  saved = 0;
  readonly statusLabels: Record<StatementRow['status'], Key> = {
    NEW: 'upload.isNew', SAVED: 'upload.isSaved', SKIPPED: 'upload.isSkipped'
  };

  private accounts: BankAccount[] = [];
  private file?: File;
  private request?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    this.statements.accounts().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: accounts => {
        this.accounts = accounts;
        this.state = 'ready';
      },
      error: err => {
        console.error('Failed to load the bank accounts', err);
        this.state = 'error';
      }
    });
  }

  open(input: HTMLInputElement): void {
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    this.request?.unsubscribe();
    this.busy = false;
    this.parts = [];
    this.confirmed = false;
    this.errorMessage = '';
    this.file = file;
    if (file.size > MAX_BYTES) {
      this.errorMessage = t('upload.tooLarge');
      return;
    }
    this.compare(file);
  }

  choose(part: Part, choice: string): void {
    part.choice = choice;
    if (this.file) {
      this.compare(this.file);
    }
  }

  save(): void {
    if (!this.file) {
      return;
    }
    this.busy = true;
    this.saving = true;
    this.errorMessage = '';
    this.request = this.statements.save(this.file, this.choices(), this.broken && this.confirmed).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: saved => {
        this.busy = false;
        this.saving = false;
        this.saved = saved;
        this.state = 'done';
      },
      error: err => this.fail(err, 'upload.saveFailed')
    });
  }

  accountsFor(part: Part): BankAccount[] {
    return this.accounts.filter(account => account.currency === part.currency);
  }

  rowsOf(part: Part): StatementRow[] {
    return part.showAll ? part.rows : part.rows.slice(0, Math.max(ROWS_AT_FIRST, (part.brokenRow ?? 0) + 1));
  }

  accountName(part: Part): string {
    return this.accounts.find(account => account.id === part.accountId)?.name ?? '';
  }

  counts(part: Part): { new: number; saved: number; skipped: number } {
    const count = (status: StatementRow['status']) => part.rows.filter(row => row.status === status).length;
    return {new: count('NEW'), saved: count('SAVED'), skipped: count('SKIPPED')};
  }

  productName(part: Part): string {
    switch (part.product) {
      case 'Current':
        return t('upload.current');
      case 'Savings':
        return t('upload.savings');
      default:
        return part.product;
    }
  }

  get sameAccountTwice(): boolean {
    const ids = this.parts.map(part => part.choice).filter(choice => choice && choice !== 'new');
    return new Set(ids).size < ids.length;
  }

  get hasNew(): boolean {
    return this.parts.some(part => part.rows.some(row => row.status === 'NEW'));
  }

  get broken(): boolean {
    return this.parts.some(part => part.brokenRow !== null);
  }

  get canSave(): boolean {
    return !this.busy && this.hasNew && (!this.broken || this.confirmed) && !this.sameAccountTwice
      && !this.missing;
  }

  /** what the user still has to fill in */
  get missing(): Key | null {
    if (this.parts.some(part => !part.choice)) {
      return 'upload.missingAccount';
    }
    return this.parts.some(part => part.choice === 'new' && !part.newName.trim()) ? 'upload.missingName' : null;
  }

  private compare(file: File): void {
    this.request?.unsubscribe();
    this.busy = true;
    this.errorMessage = '';
    this.request = this.statements.preview(file, this.choices()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: sections => {
        this.busy = false;
        this.parts = sections.map(section => this.toPart(section));
      },
      error: err => {
        this.forgetUncompared();
        this.fail(err, 'upload.readFailed');
      }
    });
  }

  private toPart(section: StatementSection): Part {
    const before = this.parts.find(part => part.product === section.product && part.currency === section.currency);
    const choice = before?.choice || String(section.accountId ?? '');
    return {newName: '', joint: false, showAll: false, ...before, ...section, choice, compared: choice};
  }

  /** After a refusal: a request that was replaced by a later one can have left more than one of these. */
  private forgetUncompared(): void {
    for (const part of this.parts.filter(({choice, compared}) => choice !== compared)) {
      part.choice = '';
      part.compared = '';
      part.accountId = null;
      part.continues = true;
    }
  }

  private choices(): AccountChoice[] {
    return this.parts.filter(part => part.choice).map(({product, currency, choice, newName, joint}) =>
      choice === 'new' ? {product, currency, newName: newName.trim(), joint} : {product, currency, accountId: Number(choice)});
  }

  private fail(err: HttpErrorResponse, fallback: Key): void {
    this.busy = false;
    this.saving = false;
    // a proxy in front of the server refuses a large file without a reason
    this.errorMessage = err.status === 413 ? t('upload.tooLarge') : reason(err, t(fallback));
  }
}
