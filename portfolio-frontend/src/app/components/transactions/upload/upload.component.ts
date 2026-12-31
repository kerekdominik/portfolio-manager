import '../texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { forkJoin, Subscription } from 'rxjs';
import { AmountPipe, DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { Key, t } from '../../../core/i18n/i18n';
import { AccountChoice, BankAccount, RowCategory, StatementPart, StatementRow, StatementSection, StatementService, TransferPair, UndonePair } from '../../services/statement.service';
import { Category, CategoryService, InvestmentAccount } from '../../services/category.service';
import { reason } from '../../services/reason';
import { pairLabel, SAME_LABELS } from '../categories/category-labels';
import { CategorySelectComponent } from '../categories/category-select.component';
import { details } from '../details';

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

type CategoryChoice = Omit<RowCategory, 'row'>;
type CategoryAndPlace = Omit<CategoryChoice, 'all'>;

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
  /** how many transactions saved earlier got a name */
  named = 0;
  /** how many would get one */
  withoutName = 0;
  readonly statusLabels: Record<StatementRow['status'], Key> = {
    NEW: 'upload.isNew', SAVED: 'upload.isSaved', SKIPPED: 'upload.isSkipped'
  };

  categories: Category[] = [];
  readonly sameLabels = SAME_LABELS;
  readonly details = details;
  /** what the user chose, by the number of the row */
  private readonly chosen = new Map<number, CategoryChoice>();
  /** the rows whose suggestion the user cleared, by their number */
  private readonly cleared = new Set<number>();
  /** the rows that have a suggestion the user left, by their number */
  private suggested = new Set<number>();
  /** the row whose choice counts for all of the same, by their number */
  private readonly lastForAll = new Map<number, number>();
  /** the category each row gets, by its number */
  private choiceByRow = new Map<number, CategoryAndPlace>();
  /** the pairs the user does not want */
  private undone: UndonePair[] = [];
  readonly pairLabel = pairLabel;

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
    this.cleared.clear();
    this.undone = [];
    this.confirmed = false;
    this.rowsMayBeMissing = false;
    this.withoutName = 0;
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
    this.request = this.statements.save(this.file, this.choices(), this.chosenCategories(), this.undone, this.broken && (this.confirmed || !this.hasNew)).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({saved, named}) => {
        this.busy = false;
        this.saving = false;
        this.saved = saved;
        this.named = named;
        this.state = 'done';
      },
      error: err => this.fail(err, 'upload.saveFailed')
    });
  }

  categoryOf(row: StatementRow): number | null {
    return this.choiceByRow.get(row.number)?.categoryId ?? null;
  }

  investedIn(row: StatementRow): InvestmentAccount | null {
    return this.choiceByRow.get(row.number)?.investedIn ?? null;
  }

  /** What the row is paired with depends on whether the account is joint. */
  setJoint(section: Section, joint: boolean): void {
    section.joint = joint;
    if (this.file) {
      this.compare(this.file);
    }
  }

  /** The rows are compared again, because each side can have another one. */
  undoPair(row: StatementRow, {transactionId, row: otherRow}: TransferPair): void {
    if (this.file) {
      const pair = transactionId === null ? {row: row.number, otherRow: otherRow!} : {row: row.number, transactionId};
      this.compare(this.file, [...this.undone, pair]);
    }
  }

  /** @returns whether the choice for the row counts for all of the same shop, partner or kind, null if it has no choice that counts */
  forAll(row: StatementRow): boolean | null {
    return this.effectiveChoice(row)?.all ?? null;
  }

  categorise(row: StatementRow, categoryId: number, all = this.forAll(row) ?? this.isFirstOfShopOrKind(row),
             investedIn: InvestmentAccount | null = null): void {
    if (all) {
      // the last choice counts for all of them. Earlier ones for all are kept, in case this one is taken back
      this.allRows().filter(({number, same}) => same === row.same && !this.chosen.get(number)?.all)
        .forEach(({number}) => this.chosen.delete(number));
    }
    // to the end, because the last one counts
    this.chosen.delete(row.number);
    this.chosen.set(row.number, {categoryId, all, investedIn});
    this.assignCategories();
  }

  /**
   * A first category of a shop is for all of its rows, also instead of a suggestion. One of a person is not, because they
   * can pay for different things, and neither is a change of a category that is known already.
   */
  private isFirstOfShopOrKind(row: StatementRow): boolean {
    const isShopOrKind = row.same !== null && (row.rememberedBy === 'SHOP' || row.rememberedBy === 'KIND');
    const isFirst = this.categoryOf(row) === null || this.isSuggested(row);
    return isShopOrKind && isFirst && !row.decideEachTime;
  }

  isSuggested(row: StatementRow): boolean {
    return this.suggested.has(row.number);
  }

  get suggestions(): number {
    return this.suggested.size;
  }

  /** For all rows of the shop, so that nothing is remembered for it. */
  clearSuggestion({same}: StatementRow): void {
    this.allRows().filter(row => row.same === same).forEach(({number}) => this.cleared.add(number));
    this.assignCategories();
  }

  get uncategorised(): number {
    return this.allRows().filter(row => row.categorisable && !row.paidIn && this.categoryOf(row) === null).length;
  }

  /** Into a joint account, where it counts as a contribution. */
  get hasPaidIn(): boolean {
    return this.allRows().some(({paidIn}) => paidIn);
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
    return !this.busy && (this.hasNew ? (!this.broken || this.confirmed) && !this.missing : this.withoutName > 0 && this.sections.every(({choice}) => choice));
  }

  /** what the user still has to fill in */
  get missing(): Key | null {
    if (this.sections.some(section => !section.choice)) {
      return 'upload.missingAccount';
    }
    if (this.sections.some(section => section.choice === 'new' && !section.newName.trim())) {
      return 'upload.missingName';
    }
    const investing = new Set(this.categories.filter(({type}) => type === 'INVESTING').map(({id}) => id));
    if ([...this.choiceByRow.values()].some(({categoryId, investedIn}) => investing.has(categoryId) && !investedIn)) {
      return 'upload.missingInvestment';
    }
    return this.sections.some(section => section.balanceDay && !isAmount(section.balance)) ? 'upload.missingBalance' : null;
  }

  private allRows(): StatementRow[] {
    return this.allParts().flatMap(part => part.rows);
  }

  private assignCategories(): void {
    const rows = this.allRows().filter(row => row.categorisable);
    const groups = new Map(rows.map(({number, same}) => [number, same]));
    this.lastForAll.clear();
    this.chosen.forEach(({all}, number) => {
      const same = groups.get(number) ?? null;
      if (all && same !== null) {
        this.lastForAll.set(same, number);
      }
    });
    this.choiceByRow = new Map();
    this.suggested = new Set();
    for (const row of rows) {
      const last = row.same === null ? undefined : this.lastForAll.get(row.same);
      const choice = this.effectiveChoice(row) ?? (last === undefined ? undefined : this.chosen.get(last));
      if (choice) {
        this.choiceByRow.set(row.number, choice);
      } else if (row.categoryId !== null) {
        this.choiceByRow.set(row.number, {categoryId: row.categoryId, investedIn: row.investedIn});
      } else if (row.suggestedCategoryId !== null && !this.cleared.has(row.number)) {
        this.choiceByRow.set(row.number, {categoryId: row.suggestedCategoryId, investedIn: null});
        this.suggested.add(row.number);
      }
    }
  }

  /** The choice made for the row, unless a later one for all of the same replaced it. */
  private effectiveChoice({number, same}: StatementRow): CategoryChoice | undefined {
    const choice = this.chosen.get(number);
    return choice?.all && same !== null && this.lastForAll.get(same) !== number ? undefined : choice;
  }

  /** Rows that are saved already by now get no category. */
  private chosenCategories(): RowCategory[] {
    const rows = this.allRows().filter(({categorisable}) => categorisable);
    return [...rows.flatMap(row => {
      const choice = this.effectiveChoice(row);
      return choice ? [{row: row.number, ...choice}] : [];
    }), ...this.confirmedSuggestions(rows)];
  }

  /** One row for each shop, because the category is remembered for all of its rows. */
  private confirmedSuggestions(rows: StatementRow[]): RowCategory[] {
    const byShop = new Map<number | null, RowCategory>();
    for (const {number, same, suggestedCategoryId} of rows.filter(row => this.isSuggested(row))) {
      if (suggestedCategoryId !== null && !byShop.has(same)) {
        byShop.set(same, {row: number, categoryId: suggestedCategoryId, all: true, investedIn: null, suggested: true});
      }
    }
    return [...byShop.values()];
  }

  private allParts(): StatementPart[] {
    return this.sections.flatMap(section => section.parts);
  }

  private compare(file: File, undone = this.undone): void {
    this.request?.unsubscribe();
    this.busy = true;
    this.errorMessage = '';
    this.request = this.statements.preview(file, this.choices(), undone).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({sections, rowsMayBeMissing, withoutName}) => {
        this.busy = false;
        this.rowsMayBeMissing = rowsMayBeMissing;
        this.withoutName = withoutName;
        this.undone = undone;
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
