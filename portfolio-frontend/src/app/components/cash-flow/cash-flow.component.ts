import './texts';
import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { ActivatedRoute, ParamMap, Params, Router, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Key, locale } from '../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../core/i18n/i18n.pipes';
import { AccountData, CashFlow, CashFlowService, CategoryAmount, MonthFlow, NetWorth } from '../services/cash-flow.service';
import { toIsoDate } from '../services/dates';
import { categoryName } from '../../shared/category-name/category-name';
import { CategoryLinkComponent } from './category-link.component';
import { ChangesComponent } from './charts/changes.component';
import { FigureComponent } from '../../shared/cash-flow/figure.component';
import { Bar, MonthBars, MonthsComponent } from '../../shared/cash-flow/months.component';
import { JointFiguresComponent } from './joint/joint-figures.component';
import { TransactionLinksComponent } from './joint/transaction-links.component';
import { Sankey, sankeyOf } from './charts/sankey';
import { SankeyComponent } from './charts/sankey.component';
import { NetWorthComponent } from './net-worth/net-worth.component';
import { amountsHidden, rememberAmountsHidden } from '../../shared/cash-flow/hidden-amounts';
import {
  canMoveTo, isValid, monthNames, moved, Period, PERIOD_KINDS, PeriodKind, periodBetween, periodName, periodOf, switched
} from '../../shared/cash-flow/period';
import { KeepHeightDirective } from '../../shared/keep-height/keep-height.directive';
import { isJointView, viewParam } from '../../shared/cash-flow/view';

const KIND_NAMES: Record<PeriodKind, Key> = {
  month: 'cashFlow.month', quarter: 'cashFlow.quarter', year: 'cashFlow.year', custom: 'cashFlow.custom'
};

const ID = /^[1-9]\d*$/;

@Component({
  selector: 'app-cash-flow',
  standalone: true,
  imports: [CategoryLinkComponent, ChangesComponent, DayPipe, FigureComponent, JointFiguresComponent, KeepHeightDirective, MatProgressSpinner, MonthsComponent, NetWorthComponent, NgTemplateOutlet, RouterLink, SankeyComponent, TransactionLinksComponent, TranslatePipe],
  templateUrl: './cash-flow.component.html',
  styleUrls: ['../transactions/transactions.component.css', './cash-flow.component.css']
})
export class CashFlowComponent implements OnInit {
  readonly kinds = PERIOD_KINDS;
  readonly kindNames = KIND_NAMES;
  readonly periodName = periodName;
  readonly categoryName = categoryName;

  state: 'loading' | 'error' | 'ready' = 'loading';
  hidden = amountsHidden();
  /** null until the server has said which month has the newest data */
  period: Period | null = null;
  /** null for all accounts */
  account: number | null = null;
  /** those of the view that is shown */
  accounts: AccountData[] = [];
  /** the view of joint accounts instead of the personal one */
  joint = false;
  hasJointAccount = false;
  flow?: CashFlow;
  /** the ids of the categories whose subcategories are shown */
  readonly opened = new Set<number>();
  /** the Sankey shows subcategories, as long as the user stays on the screen */
  detailed = false;
  wrongDays = false;
  /** the days, the account or the view of the address could not be shown */
  linkRefused = false;

  /** the user picks the days, also if they are those of a month */
  private custom = false;
  private startingAgain = false;
  private request?: Subscription;
  private readonly cashFlow = inject(CashFlowService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(address => this.follow(address));
  }

  /** The address says which days, account and view are shown. The choices change it, and so do the menu and going back. */
  private follow(address: ParamMap): void {
    const from = address.get('from');
    const to = address.get('to');
    const account = address.get('account');
    const daysFit = (from === null && to === null) || isValid(from ?? '', to ?? '', this.today());
    if (!daysFit || !ID.test(account ?? '1') || (address.has('view') && !isJointView(address))) {
      this.startAgain();
      return;
    }
    this.linkRefused = this.startingAgain;
    this.startingAgain = false;
    this.wrongDays = false;
    this.account = account === null ? null : Number(account);
    this.changeView(isJointView(address));
    if (from && to) {
      this.period = this.custom ? {kind: 'custom', from, to} : periodBetween(from, to);
    } else {
      this.custom = false;
      this.period = null;
    }
    this.load();
  }

  private changeView(joint: boolean): void {
    if (this.joint !== joint) {
      this.joint = joint;
      this.accounts = [];
    }
  }

  /**
   * With the newest month of all accounts, because the address has something that cannot be shown. The view stays, unless
   * there is nothing else in the address that can be wrong.
   */
  private startAgain(): void {
    this.request?.unsubscribe();
    this.state = 'loading';
    this.startingAgain = true;
    const {queryParamMap} = this.route.snapshot;
    const staysJoint = isJointView(queryParamMap) && queryParamMap.keys.length > 1;
    void this.router.navigate([], {relativeTo: this.route, queryParams: {view: viewParam(staysJoint)}, replaceUrl: true});
  }

  load(): void {
    // an answer that is still on its way belongs to the previous choice
    this.request?.unsubscribe();
    this.state = 'loading';
    this.request = this.cashFlow.get(this.period, this.account, this.joint).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: flow => {
        this.flow = flow;
        this.opened.clear();
        this.accounts = flow.accounts;
        this.hasJointAccount = flow.hasJointAccount;
        this.period ??= periodOf('month', flow.from);
        this.state = 'ready';
      },
      error: (err: HttpErrorResponse) => {
        if ([400, 404].includes(err.status) && this.route.snapshot.queryParamMap.keys.length) {
          this.startAgain();
          return;
        }
        console.error('Failed to load the cash flow', err);
        this.state = 'error';
      }
    });
  }

  toggle({id}: CategoryAmount): void {
    if (!this.opened.delete(id)) {
      this.opened.add(id);
    }
  }

  toggleHidden(): void {
    this.hidden = !this.hidden;
    rememberAmountsHidden(this.hidden);
  }

  /** Of the same period, but the accounts are others. */
  chooseView(joint: boolean): void {
    if (joint !== this.joint) {
      this.goTo(this.period, null, joint);
    }
  }

  chooseAccount(account: string): void {
    this.goTo(this.period, account || null);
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
    this.custom = period.kind === 'custom';
    this.wrongDays = false;
    if (sameDays) {
      this.period = period;
    } else {
      this.goTo(period, this.account);
    }
  }

  /** The choices before are no pages of their own to go back to. */
  private goTo(period: Period | null, account: number | string | null, joint = this.joint): void {
    const queryParams = {from: period?.from, to: period?.to, account, view: viewParam(joint)};
    void this.router.navigate([], {relativeTo: this.route, queryParams, replaceUrl: true});
  }

  /** The same days, account and view for another screen. */
  paramsOf({from, to}: CashFlow): Params {
    return {from, to, account: this.account, view: viewParam(this.joint)};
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

  /** What is fixed or what is flexible. A category says it only for what is in the category itself, each subcategory for itself. The fees are neither. */
  spent(flow: CashFlow, fixed: boolean): number {
    return flow.spending.flatMap(category => [{fixed: category.fixed, amount: category.own}, ...category.subcategories])
      .filter(part => part.fixed === fixed).reduce((total, {amount}) => total + amount, 0);
  }

  /** Worked out each time, because its names follow the language. */
  get sankey(): Sankey | null {
    return this.flow ? sankeyOf(this.flow, this.detailed) : null;
  }

  bars(months: MonthFlow[]): MonthBars[] {
    return months.map(({month, complete, leftOut, moneyIn, moneyOut}) => ({
      month, complete, leftOut, bars: [{name: 'cashFlow.moneyIn', amount: moneyIn, kind: 'in'}, {name: 'cashFlow.moneyOut', amount: moneyOut, kind: 'out'}]
    }));
  }

  /** Only what is known. The portfolio is not, before it was saved for the first time. */
  worthBars(months: NetWorth['months']): MonthBars[] {
    return months.map(({month, complete, cash, portfolio, inTransit}) => {
      const bars: Bar[] = [];
      if (cash !== null) {
        bars.push({name: 'cashFlow.cash', amount: cash, kind: 'cash'});
      }
      if (portfolio !== null) {
        bars.push({name: 'cashFlow.portfolio', amount: portfolio, kind: 'portfolio'});
      }
      if (inTransit) {
        bars.push({name: 'cashFlow.inTransit', amount: inTransit, kind: 'portfolio'});
      }
      const isKnown = cash !== null && portfolio !== null && inTransit !== null;
      return {month, complete, leftOut: 0, bars, total: isKnown ? cash + portfolio + inTransit : undefined};
    });
  }

  runway(months: number): string {
    return months.toLocaleString(locale());
  }

  percent(rate: number): number {
    return Math.round(rate * 100) || 0;
  }

  private today(): string {
    return toIsoDate(new Date());
  }
}
