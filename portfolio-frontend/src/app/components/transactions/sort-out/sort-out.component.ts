import '../texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, Observable } from 'rxjs';
import { t } from '../../../core/i18n/i18n';
import { amount, AmountPipe, day, DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { categoryName } from '../../../shared/category-name/category-name';
import { Category, CategoryService, InvestmentAccount } from '../../services/category.service';
import { toIsoDate } from '../../services/dates';
import { reason } from '../../services/reason';
import { Before, Choice, Line, LineTransaction, Scope, SortOutService, Uncategorised } from '../../services/sort-out.service';
import { BankAccount, StatementService } from '../../services/statement.service';
import { INVESTMENT_NAMES, sameName } from '../categories/category-labels';
import { CategorySelectComponent } from '../categories/category-select.component';

/** More at once would make the page slow, because each line has a list of all categories. */
const SHOWN = 50;
const EVERYTHING: Scope = {from: null, to: null, account: null};

/** What a category is being chosen for: a line, one of its transactions, or all lines that are ticked. */
type Target = Line | LineTransaction | 'ticked';

@Component({
  selector: 'app-sort-out',
  standalone: true,
  imports: [AmountPipe, CategorySelectComponent, DayPipe, MatProgressSpinner, RouterLink, TranslatePipe],
  templateUrl: './sort-out.component.html',
  styleUrls: ['../transactions.component.css', './sort-out.component.css']
})
export class SortOutComponent implements OnInit {
  readonly sameName = sameName;
  state: 'loading' | 'error' | 'ready' = 'loading';
  scope: Scope = EVERYTHING;
  /** opened with the period of the cash flow */
  fromCashFlow = false;
  categories: Category[] = [];
  accounts: BankAccount[] = [];
  lines: Line[] = [];
  others = 0;
  byAmount = false;
  limit = SHOWN;
  /** the lines that get a category together, by the transaction that stands for them */
  ticked = new Set<number>();
  /** the line whose transactions are shown */
  opened: Line | null = null;
  /** the category just chosen, which waits for the server or for the place of an investment */
  chosen: { target: Target; categoryId: number } | null = null;
  busy = false;
  errorMessage = '';
  /** what was chosen on this page, the last one at the end */
  done: { text: string; before: Before }[] = [];

  private readonly service = inject(SortOutService);
  private readonly categoryService = inject(CategoryService);
  private readonly statements = inject(StatementService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    const {queryParamMap} = this.route.snapshot;
    const from = queryParamMap.get('from');
    this.fromCashFlow = from !== null;
    this.scope = {from: from ?? aYearAgo(), to: queryParamMap.get('to'), account: Number(queryParamMap.get('account')) || null};
    this.load();
  }

  load(): void {
    this.state = 'loading';
    forkJoin([this.categoryService.list(), this.statements.accounts(), this.service.uncategorised(this.scope)])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: ([categories, accounts, found]) => {
          this.categories = categories;
          this.accounts = accounts;
          this.show(found);
        },
        error: err => this.fail(err)
      });
  }

  showEverything(): void {
    this.scope = EVERYTHING;
    this.load();
  }

  get isLimited(): boolean {
    return Object.values(this.scope).some(limit => limit !== null);
  }

  get scopeName(): string {
    const {from, to, account} = this.scope;
    const days = from && to ? `${day(from)} – ${day(to)}` : from ? t('sortOut.since', {day: day(from)}) : t('sortOut.everything');
    const name = this.accounts.find(({id}) => id === account)?.name;
    return name ? `${days} · ${name}` : days;
  }

  sort(byAmount: boolean): void {
    this.byAmount = byAmount;
  }

  get shown(): Line[] {
    const lines = this.byAmount ? [...this.lines].sort((one, other) => size(other) - size(one)) : this.lines;
    return lines.slice(0, this.limit);
  }

  get hasPartners(): boolean {
    return this.lines.some(({rememberedBy}) => rememberedBy === 'PARTNER_SENT' || rememberedBy === 'PARTNER_RECEIVED');
  }

  totals({totals}: Line): string {
    return totals.map(total => amount(total.amount, total.currency)).join(' · ');
  }

  tick({transactionId}: Line, ticked: boolean): void {
    if (ticked) {
      this.ticked.add(transactionId);
    } else {
      this.ticked.delete(transactionId);
    }
  }

  tickAll(ticked: boolean): void {
    this.ticked = new Set(ticked ? this.shown.map(({transactionId}) => transactionId) : []);
  }

  get allTicked(): boolean {
    return this.shown.every(({transactionId}) => this.ticked.has(transactionId));
  }

  /** What the bank does, such as fees, has no shop or partner that could mean different things. */
  canDecideEachTime(target: Line | 'ticked'): boolean {
    return this.linesOf(target).every(({rememberedBy}) => rememberedBy !== 'KIND');
  }

  chosenFor(target: Target): number | null {
    return this.chosen?.target === target ? this.chosen.categoryId : null;
  }

  /** An investment is saved once it is said where it went. */
  choose(target: Target, categoryId: number): void {
    this.chosen = {target, categoryId};
    if (this.categories.find(({id}) => id === categoryId)?.type !== 'INVESTING') {
      this.save(target, {categoryId, investedIn: null});
    }
  }

  invest(target: Target, investedIn: InvestmentAccount): void {
    const categoryId = this.chosenFor(target);
    if (categoryId !== null) {
      this.save(target, {categoryId, investedIn});
    }
  }

  decideEachTime(target: Line | 'ticked'): void {
    this.save(target, {decideEachTime: true});
  }

  private save(target: Target, choice: Choice): void {
    const single = target !== 'ticked' && !('transactions' in target);
    const ids = single ? [target.id] : this.linesOf(target).map(({transactionId}) => transactionId);
    const text = `${this.nameOf(target)}: ${this.describe(choice)}`;
    this.send(this.service.choose(ids, choice, single), before => this.done.push({text, before}));
  }

  undo(): void {
    const last = this.done.at(-1);
    if (last) {
      this.send(this.service.undo(last.before), () => this.done.pop());
    }
  }

  private linesOf(target: Line | 'ticked'): Line[] {
    return target === 'ticked' ? this.lines.filter(({transactionId}) => this.ticked.has(transactionId)) : [target];
  }

  private nameOf(target: Target): string {
    if (target !== 'ticked' && !('transactions' in target)) {
      return `${day(target.day)}, ${amount(target.amount, target.currency)}`;
    }
    const lines = this.linesOf(target);
    return lines.length === 1 ? sameName(lines[0]) : t('sortOut.lines', {count: lines.length});
  }

  private describe(choice: Choice): string {
    if ('decideEachTime' in choice) {
      return t('sortOut.decideEachTime');
    }
    const category = this.categories.find(({id}) => id === choice.categoryId);
    const name = category ? categoryName(category) : '';
    return choice.investedIn ? `${name} · ${t(INVESTMENT_NAMES[choice.investedIn])}` : name;
  }

  /** The list is loaded again after each change, because the server knows what is left. */
  private send<T>(request: Observable<T>, saved: (answer: T) => void): void {
    this.busy = true;
    this.errorMessage = '';
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: answer => {
        saved(answer);
        this.refresh();
      },
      error: err => {
        this.errorMessage = reason(err, t('transactions.correctFailed'));
        if (err.status === 409) {
          this.refresh();
        } else {
          this.finish();
        }
      }
    });
  }

  private refresh(): void {
    this.service.uncategorised(this.scope).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: found => {
        this.show(found);
        this.finish();
      },
      error: err => {
        this.fail(err);
        this.finish();
      }
    });
  }

  private finish(): void {
    this.busy = false;
    this.chosen = null;
  }

  private show({lines, others}: Uncategorised): void {
    this.lines = lines;
    this.others = others;
    this.ticked = new Set(lines.map(({transactionId}) => transactionId).filter(id => this.ticked.has(id)));
    // the line stays open when one of its transactions has left it
    const before = new Set(this.opened?.transactions.map(({id}) => id));
    this.opened = lines.find(({transactions}) => transactions.some(({id}) => before.has(id))) ?? null;
    this.state = 'ready';
  }

  private fail(err: unknown): void {
    console.error('Failed to load the transactions without a category', err);
    this.state = 'error';
  }
}

/** Without an exchange rate it comes last. */
function size({converted}: Line): number {
  return converted === null ? -1 : Math.abs(converted);
}

function aYearAgo(): string {
  const today = new Date();
  return toIsoDate(new Date(today.getFullYear() - 1, today.getMonth(), today.getDate()));
}
