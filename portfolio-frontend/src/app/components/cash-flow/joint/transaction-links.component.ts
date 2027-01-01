import '../texts';
import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Key } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { AccountData } from '../../services/cash-flow.service';

/** To the transactions of each of the accounts, because the list is of one account or of all, personal ones included. */
@Component({
  selector: 'app-transaction-links',
  standalone: true,
  imports: [RouterLink, TranslatePipe],
  template: `
    @for (account of accounts; track account.id) {
      <a class="button" routerLink="/transactions" [queryParams]="{withoutCategory: withoutCategory || null, excluded: excludedIn ? true : null, from: excludedIn?.from, to: excludedIn?.to, account: account.id}">
        {{ label | t:{account: account.name} }}</a>
    }`,
  styleUrls: ['../../transactions/transactions.component.css', '../cash-flow.component.css'],
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-top: 8px;
    }

    .button {
      overflow-wrap: anywhere;
    }`
})
export class TransactionLinksComponent {
  @Input({required: true}) accounts: AccountData[] = [];
  /** only those that need a category */
  @Input() withoutCategory = false;
  /** only those the user has excluded, of these days */
  @Input() excludedIn: { from: string; to: string } | null = null;

  /** With the name of the account only if there are several. */
  get label(): Key {
    if (this.accounts.length === 1) {
      return this.excludedIn ? 'cashFlow.showExcluded' : 'cashFlow.showTransactions';
    }
    return this.excludedIn ? 'cashFlow.showExcludedOf' : 'cashFlow.showTransactionsOf';
  }
}
