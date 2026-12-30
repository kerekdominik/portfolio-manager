import '../texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { forkJoin, Subscription } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Key, t } from '../../../core/i18n/i18n';
import { AccountChoice, BankAccount, RowCategory, StatementPart, StatementRow, StatementSection, StatementService } from '../../services/statement.service';
import { Category, CategoryService } from '../../services/category.service';
import { reason } from '../../services/reason';
import { SAME_LABELS } from '../categories/category-name';
import { CategorySelectComponent } from '../categories/category-select.component';

/** The server takes a little more, but the form around the file counts as well. */
const MAX_BYTES = 1_000_000;
/** A year of rows would make the page slow. */
const ROWS_AT_FIRST = 200;

/** The rows of one currency with the account the user chose for them. */
interface Section extends StatementSection {
  /** the id of an account, 'new', or empty while nothing is chosen */
  choice: string;
  /** the choice that the rows were last compared with */
  compared: string;
  newName: string;
  joint: boolean;
  /** as typed, for a statement without balances */
  balance: string;
}

@Component({
  selector: 'app-upload',
  standalone: true,
  imports: [AmountPipe, CategorySelectComponent, DayPipe, TranslatePipe, MatProgressSpinner, RouterLink],
  templateUrl: './upload.component.html',
  styleUrls: ['../transactions.component.css', './upload.component.css']
})
export class UploadComponent implements OnInit {
  state: 'loading' | 'error' | 'ready' | 'done' = 'loading';
  sections: Section[] = [];
  /** the parts of which every row is shown */
  readonly shownInFull = new Set<string>();
  /** a request is on its way */
  busy = false;
  /** it is the one that saves, so nothing may be changed until it is answered */
  saving = false;
  errorMessage = '';
  /** the file was filtered by more than its dates */
  rowsMayBeMissing = false;
  /** the user wants to save although the balances do not add up */
  confirmed = false;
  saved = 0;
  readonly statusLabels: Record<StatementRow['status'], Key> = {
    NEW: 'upload.isNew', SAVED: 'upload.isSaved', SKIPPED: 'upload.isSkipped'
  };

  categories: Category[] = [];
  readonly sameLabels = SAME_LABELS;
  /** what the user chose, by the number of the row */
  private readonly chosen = new Map<number, { categoryId: number; all: boolean }>();
  /** the category each row gets, by its number */
  private categoryByRow = new Map<number, number>();

  private accounts: BankAccount[] = [];
  private file?: File;
  private request?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly categoryService = inject(CategoryService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    forkJoin([this.statements.accounts(), this.categoryService.list()]).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ([accounts, categories]) => {
        this.accounts = accounts;
        this.categories = categories;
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
    this.sections = [];
    this.shownInFull.clear();
    this.chosen.clear();
    this.confirmed = false;
    this.rowsMayBeMissing = false;
    this.errorMessage = '';
    this.file = file;
    if (file.size > MAX_BYTES) {
      this.errorMessage = t('upload.tooLarge');
      return;
    }
    this.compare(file);
  }

  choose(section: Section, choice: string): void {
    section.choice = choice;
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
    this.request = this.statements.save(this.file, this.choices(), this.chosenCategories(), this.broken && this.confirmed).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: saved => {
        this.busy = false;
        this.saving = false;
        this.saved = saved;
        this.state = 'done';
      },
      error: err => this.fail(err, 'upload.saveFailed')
    });
  }

  categoryOf(row: StatementRow): number | null {
    return this.categoryByRow.get(row.number) ?? null;
  }

  /** @returns whether the choice for the row counts for all of the same shop, partner or kind, null if none was made */
  forAll(row: StatementRow): boolean | null {
    return this.chosen.get(row.number)?.all ?? null;
  }

  categorise(row: StatementRow, categoryId: number, all = row.same !== null): void {
    if (all) {
      // the last choice counts for all of them
      this.allRows().filter(({same}) => same === row.same).forEach(({number}) => this.chosen.delete(number));
    }
    this.chosen.set(row.number, {categoryId, all});
    this.assignCategories();
  }

  get uncategorised(): number {
    return this.allRows().filter(row => row.categorisable && this.categoryOf(row) === null).length;
  }

  accountsFor(section: Section): BankAccount[] {
    return this.accounts.filter(account => account.bank === section.bank && account.currency === section.currency
      && (section.bank !== 'OTP' || account.id === section.accountId));
  }

  /** An OTP statement names its account, so there is no other choice once it is known. */
  canBeNew(section: Section): boolean {
    return section.bank !== 'OTP' || section.accountId === null;
  }

  /** @returns what the account had before the first row of the statement, null while the balance is not typed in */
  startBalance(section: Section): number | null {
    const changes = section.parts.flatMap(part => part.rows).reduce((sum, row) => sum + row.amount - row.fee, 0);
    return isAmount(section.balance) ? cents(Number(section.balance) - changes) : null;
  }

  /** @returns how much the typed balance is above the expected one, null if they agree or cannot be compared */
  difference(section: Section): number | null {
    if (section.expectedBalance === null || !isAmount(section.balance)) {
      return null;
    }
    return cents(Number(section.balance) - section.expectedBalance) || null;
  }

  rowsOf(section: Section, part: StatementPart): StatementRow[] {
    return this.shownInFull.has(section.currency + part.product) ? part.rows : part.rows.slice(0, Math.max(ROWS_AT_FIRST, (part.brokenRow ?? 0) + 1));
  }

  accountName(section: Section): string {
    return this.accounts.find(account => account.id === section.accountId)?.name ?? '';
  }

  counts(part: StatementPart): { new: number; saved: number; skipped: number } {
    const count = (status: StatementRow['status']) => part.rows.filter(row => row.status === status).length;
    return {new: count('NEW'), saved: count('SAVED'), skipped: count('SKIPPED')};
  }

  productName(part: StatementPart): string {
    switch (part.product) {
      case 'Current':
        return t('upload.current');
      case 'Savings':
        return t('upload.pockets');
      default:
        return part.product;
    }
  }

  get hasNew(): boolean {
    return this.allParts().some(part => part.rows.some(row => row.status === 'NEW'));
  }

  get broken(): boolean {
    return this.allParts().some(part => part.brokenRow !== null);
  }

  get canSave(): boolean {
    return !this.busy && this.hasNew && (!this.broken || this.confirmed) && !this.missing;
  }

  /** what the user still has to fill in */
  get missing(): Key | null {
    if (this.sections.some(section => !section.choice)) {
      return 'upload.missingAccount';
    }
    if (this.sections.some(section => section.choice === 'new' && !section.newName.trim())) {
      return 'upload.missingName';
    }
    return this.sections.some(section => section.balanceDay && !isAmount(section.balance)) ? 'upload.missingBalance' : null;
  }

  private allRows(): StatementRow[] {
    return this.allParts().flatMap(part => part.rows);
  }

  private assignCategories(): void {
    const rows = this.allRows().filter(row => row.categorisable);
    const forAll = new Map<number, number>();
    for (const {number, same} of rows) {
      const choice = this.chosen.get(number);
      if (choice?.all && same !== null) {
        forAll.set(same, choice.categoryId);
      }
    }
    this.categoryByRow = new Map();
    for (const {number, same, categoryId} of rows) {
      const category = this.chosen.get(number)?.categoryId ?? (same === null ? undefined : forAll.get(same)) ?? categoryId;
      if (category !== null) {
        this.categoryByRow.set(number, category);
      }
    }
  }

  /** Of rows that are saved already by now, the server takes no category. */
  private chosenCategories(): RowCategory[] {
    return this.allRows().flatMap(({number, categorisable}) => {
      const choice = this.chosen.get(number);
      return categorisable && choice ? [{row: number, ...choice}] : [];
    });
  }

  private allParts(): StatementPart[] {
    return this.sections.flatMap(section => section.parts);
  }

  private compare(file: File): void {
    this.request?.unsubscribe();
    this.busy = true;
    this.errorMessage = '';
    this.request = this.statements.preview(file, this.choices()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({sections, rowsMayBeMissing}) => {
        this.busy = false;
        this.rowsMayBeMissing = rowsMayBeMissing;
        this.sections = sections.map(section => this.withChoice(section));
        this.assignCategories();
      },
      error: err => {
        this.forgetUncompared();
        this.fail(err, 'upload.readFailed');
      }
    });
  }

  private withChoice(section: StatementSection): Section {
    const before = this.sections.find(({currency}) => currency === section.currency);
    const choice = before?.choice || String(section.accountId ?? (section.bank === 'OTP' ? 'new' : ''));
    const balance = before?.balance || String(section.expectedBalance ?? '');
    return {newName: '', joint: false, ...before, ...section, choice, compared: choice, balance};
  }

  /** After a refusal: a request that was replaced by a later one can have left more than one of these. */
  private forgetUncompared(): void {
    for (const section of this.sections.filter(({choice, compared}) => choice !== compared)) {
      section.choice = '';
      section.compared = '';
      section.accountId = null;
      section.parts.forEach(part => part.continues = true);
    }
  }

  private choices(): AccountChoice[] {
    return this.sections.filter(section => section.choice).map(({currency, choice, newName, joint, balanceDay, balance}) => ({
      currency,
      ...(choice === 'new' ? {newName: newName.trim(), joint} : {accountId: Number(choice)}),
      ...(balanceDay && isAmount(balance) ? {balance: Number(balance)} : {})
    }));
  }

  private fail(err: HttpErrorResponse, fallback: Key): void {
    this.busy = false;
    this.saving = false;
    // a proxy in front of the server refuses a large file without a reason
    this.errorMessage = err.status === 413 ? t('upload.tooLarge') : reason(err, t(fallback));
  }
}

function isAmount(typed: string): boolean {
  return typed.trim() !== '' && Number.isFinite(Number(typed));
}

/** Without the tiny errors of adding decimals. */
function cents(amount: number): number {
  return Math.round(amount * 100) / 100;
}
