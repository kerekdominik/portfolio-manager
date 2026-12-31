import './texts';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, Params, Router, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Key } from '../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { AccountData, CashFlow, CashFlowService, MonthFlow } from '../services/cash-flow.service';
import { toIsoDate } from '../services/dates';
import { CategoryLinkComponent } from './charts/category-link.component';
import { ChangesComponent } from './charts/changes.component';
import { FigureComponent } from '../../shared/cash-flow/figure.component';
import { MonthBars, MonthsComponent } from '../../shared/cash-flow/months.component';
import { Sankey, sankeyOf } from './charts/sankey';
import { SankeyComponent } from './charts/sankey.component';
import { amountsHidden, rememberAmountsHidden } from '../../shared/cash-flow/hidden-amounts';
import {
  canMoveTo, isValid, monthNames, moved, Period, PERIOD_KINDS, PeriodKind, periodBetween, periodName, periodOf, switched
} from '../../shared/cash-flow/period';

const KIND_NAMES: Record<PeriodKind, Key> = {
  month: 'cashFlow.month', quarter: 'cashFlow.quarter', year: 'cashFlow.year', custom: 'cashFlow.custom'
};

@Component({
  selector: 'app-cash-flow',
  standalone: true,
  imports: [CategoryLinkComponent, ChangesComponent, DayPipe, FigureComponent, MatProgressSpinner, MonthsComponent, RouterLink, SankeyComponent, TranslatePipe],
  templateUrl: './cash-flow.component.html',
  styleUrls: ['../transactions/transactions.component.css', './cash-flow.component.css']
})
export class CashFlowComponent implements OnInit {
  readonly kinds = PERIOD_KINDS;
  readonly kindNames = KIND_NAMES;
  readonly periodName = periodName;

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
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    // the payments of a category lead back to the same figures
    const {queryParamMap} = this.route.snapshot;
    const from = queryParamMap.get('from') ?? '';
    const to = queryParamMap.get('to') ?? '';
    if (isValid(from, to, this.today())) {
      this.period = periodBetween(from, to);
    }
    this.account = Number(queryParamMap.get('account')) || null;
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
    this.keepInAddress();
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
      this.keepInAddress();
      this.load();
    }
  }

  /** For going back to this screen. The other choices before are no pages of their own. */
  private keepInAddress(): void {
    void this.router.navigate([], {relativeTo: this.route, queryParams: {from: this.period?.from, to: this.period?.to, account: this.account}, replaceUrl: true});
  }

  /** The same days and account for another screen. */
  paramsOf({from, to}: CashFlow): Params {
    return {from, to, account: this.account};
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
      months: monthNames(months),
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

  bars(months: MonthFlow[]): MonthBars[] {
    return months.map(({month, complete, leftOut, moneyIn, moneyOut}) => ({
      month, complete, leftOut, bars: [{name: 'cashFlow.moneyIn', amount: moneyIn, kind: 'in'}, {name: 'cashFlow.moneyOut', amount: moneyOut, kind: 'out'}]
    }));
  }

  percent(rate: number): number {
    return Math.round(rate * 100) || 0;
  }

  private today(): string {
    return toIsoDate(new Date());
  }
}
