import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Key, t } from '../../core/i18n/i18n';
import { day, DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { AccountData, CashFlow, CashFlowService } from '../services/cash-flow.service';
import { toIsoDate } from '../services/dates';
import { CategoryLabelComponent } from '../../shared/category-name/category-label.component';
import { categoryName } from '../../shared/category-name/category-name';
import { ChangesComponent } from './charts/changes.component';
import { FigureComponent } from './charts/figure.component';
import { MonthsComponent } from './charts/months.component';
import { Sankey, sankeyOf } from './charts/sankey';
import { SankeyComponent } from './charts/sankey.component';
import { amountsHidden, rememberAmountsHidden } from './hidden-amounts';
import { canMoveTo, isValid, monthName, monthRanges, moved, Period, PERIOD_KINDS, PeriodKind, periodOf, switched } from './period';

const KIND_NAMES: Record<PeriodKind, Key> = {
  month: 'cashFlow.month', quarter: 'cashFlow.quarter', year: 'cashFlow.year', custom: 'cashFlow.custom'
};

@Component({
  selector: 'app-cash-flow',
  standalone: true,
  imports: [CategoryLabelComponent, ChangesComponent, DayPipe, FigureComponent, MatProgressSpinner, MonthsComponent, RouterLink, SankeyComponent, TranslatePipe],
  templateUrl: './cash-flow.component.html',
  styleUrls: ['../transactions/transactions.component.css', './cash-flow.component.css']
})
export class CashFlowComponent implements OnInit {
  readonly kinds = PERIOD_KINDS;
  readonly kindNames = KIND_NAMES;
  readonly categoryName = categoryName;

  state: 'loading' | 'error' | 'ready' = 'loading';
  hidden = amountsHidden();
  /** null until the server has said which month has the newest data */
  period: Period | null = null;
  /** null for all accounts */
  account: number | null = null;
  accounts: AccountData[] = [];
  flow?: CashFlow;
  wrongDays = false;

  private request?: Subscription;
  private readonly cashFlow = inject(CashFlowService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    // an answer that is still on its way belongs to the previous choice
    this.request?.unsubscribe();
    this.state = 'loading';
    this.request = this.cashFlow.get(this.period, this.account).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: flow => {
        this.flow = flow;
        this.accounts = flow.accounts;
        this.period ??= periodOf('month', flow.from);
        this.state = 'ready';
      },
      error: err => {
        console.error('Failed to load the cash flow', err);
        this.state = 'error';
      }
    });
  }

  toggleHidden(): void {
    this.hidden = !this.hidden;
    rememberAmountsHidden(this.hidden);
  }

  chooseAccount(account: string): void {
    this.account = account ? Number(account) : null;
    this.load();
  }

  chooseKind(kind: string): void {
    const chosen = PERIOD_KINDS.find(one => one === kind);
    if (this.period && chosen) {
      this.show(switched(this.period, chosen, this.today()));
    }
  }

  chooseDays(from: string, to: string): void {
    this.wrongDays = !isValid(from, to, this.today());
    if (!this.wrongDays) {
      this.show({kind: 'custom', from, to});
    }
  }

  canMove(period: Period, by: 1 | -1): boolean {
    return canMoveTo(moved(period, by), this.today());
  }

  move(period: Period, by: 1 | -1): void {
    this.show(moved(period, by));
  }

  /** Custom days start as those of the period before, so nothing has to be loaded. */
  private show(period: Period): void {
    const sameDays = this.period?.from === period.from && this.period.to === period.to;
    this.period = period;
    this.wrongDays = false;
    if (!sameDays) {
      this.load();
    }
  }

  periodName({kind, from, to}: Period): string {
    const year = from.slice(0, 4);
    switch (kind) {
      case 'month':
        return monthName(from.slice(0, 7));
      case 'quarter':
        return t('cashFlow.quarterOf', {year, quarter: Math.ceil(Number(from.slice(5, 7)) / 3)});
      case 'year':
        return year;
      default:
        return `${day(from)} – ${day(to)}`;
    }
  }

  /** The accounts the figures are of. */
  get shownAccounts(): AccountData[] {
    return this.accounts.filter(({id}) => this.account === null || this.account === id);
  }

  /** Those whose first statement begins in a later month than the period. */
  startingLater({from}: CashFlow): AccountData[] {
    return this.shownAccounts.filter(({dataFrom}) => dataFrom !== null && dataFrom.slice(0, 7) > from.slice(0, 7));
  }

  incomplete(flow: CashFlow): { months: string; account: string }[] {
    return flow.incomplete.map(({accountId, months}) => ({
      months: monthRanges(months).map(([first, last]) => first === last ? monthName(first) : `${monthName(first)} – ${monthName(last)}`).join(', '),
      account: this.accounts.find(({id}) => id === accountId)?.name ?? ''
    }));
  }

  /** On fixed or on flexible categories. The fees are neither. */
  spent(flow: CashFlow, fixed: boolean): number {
    return flow.spending.filter(category => category.fixed === fixed).reduce((total, {amount}) => total + amount, 0);
  }

  /** Worked out each time, because its names follow the language. */
  get sankey(): Sankey | null {
    return this.flow ? sankeyOf(this.flow) : null;
  }

  percent(rate: number): number {
    return Math.round(rate * 100) || 0;
  }

  private today(): string {
    return toIsoDate(new Date());
  }
}
