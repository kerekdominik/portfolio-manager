import '../texts';
import { Component, Input } from '@angular/core';
import { Params, RouterLink } from '@angular/router';
import { Key } from '../../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { FigureComponent } from '../../../shared/cash-flow/figure.component';
import { MonthBars, MonthsComponent } from '../../../shared/cash-flow/months.component';
import { AccountBalance, AccountData, Balance, Contributions, MonthFlow } from '../../services/cash-flow.service';

const BY_USER: Key = 'cashFlow.byUser';
const BY_OTHERS: Key = 'cashFlow.byOthers';

/** What only a joint account has: its balance, and how much the user and others paid in. Others never have a name. */
@Component({
  selector: 'app-joint-figures',
  standalone: true,
  imports: [DayPipe, FigureComponent, MonthsComponent, RouterLink, TranslatePipe],
  templateUrl: './joint-figures.component.html',
  styleUrls: ['../../transactions/transactions.component.css', '../cash-flow.component.css', './joint-figures.component.css']
})
export class JointFiguresComponent {
  @Input({required: true}) balance!: Balance;
  @Input({required: true}) contributions!: Contributions;
  @Input({required: true}) months: MonthFlow[] = [];
  @Input({required: true}) accounts: AccountData[] = [];
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  /** of the list of transactions, where a payment can be marked */
  @Input({required: true}) params: Params = {};

  readonly byUser = BY_USER;
  readonly byOthers = BY_OTHERS;

  accountOf({accountId}: AccountBalance): AccountData | undefined {
    return this.accounts.find(({id}) => id === accountId);
  }

  /** The sum says it all if it is of one account in the main currency. */
  get isDetailed(): boolean {
    return this.balance.amount === null || this.balance.accounts.length > 1
      || this.balance.accounts.some(one => this.accountOf(one)?.currency !== this.currency);
  }

  get isUnknown(): boolean {
    return this.balance.accounts.some(({day, amount}) => day !== null && amount === null);
  }

  get lacksRate(): boolean {
    return this.balance.accounts.some(({amount, converted}) => amount !== null && converted === null);
  }

  get bars(): MonthBars[] {
    return this.months.map(({month, complete, leftOut, contributions}) => ({
      month, complete, leftOut, bars: [
        {name: BY_USER, amount: contributions?.byUser ?? 0, kind: 'in'}, {name: BY_OTHERS, amount: contributions?.byOthers ?? 0, kind: 'in'}
      ]
    }));
  }
}
