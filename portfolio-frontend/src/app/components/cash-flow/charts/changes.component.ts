import '../texts';
import { Component, Input } from '@angular/core';
import { Params } from '@angular/router';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CategoryChange, Changes } from '../../services/cash-flow.service';
import { monthNames } from '../../../shared/cash-flow/period';
import { FigureComponent } from '../../../shared/cash-flow/figure.component';
import { CategoryLinkComponent } from '../category-link.component';

/** What was spent more or less on than usual, the largest difference first. */
@Component({
  selector: 'app-changes',
  standalone: true,
  imports: [CategoryLinkComponent, FigureComponent, TranslatePipe],
  template: `
    @if (!changes.months.length) {
      <p>{{ 'cashFlow.nothingToCompare' | t }}</p>
    } @else {
      <p>{{ (changes.months.length === 1 ? 'cashFlow.comparedWithOne' : 'cashFlow.comparedWith') | t:{months: monthNames(changes.months)} }}</p>
      @if (changes.leftOut) {
        <p class="left-out"><span aria-hidden="true">⚠</span> {{ (changes.leftOut === 1 ? 'cashFlow.oneLeftOutOfChanges' : 'cashFlow.leftOutOfChanges') | t:{count: changes.leftOut} }}</p>
      }
      <ul>
        @for (change of visible; track change.id) {
          <li>
            <span>
              <app-category-link [category]="change" [params]="params"></app-category-link>
              <small><app-figure [value]="change.amount" [currency]="currency" [hidden]="hidden"></app-figure> ·
                {{ 'cashFlow.usually' | t }} <app-figure [value]="change.usual" [currency]="currency" [hidden]="hidden"></app-figure></small>
            </span>
            <b><app-figure [value]="change.amount - change.usual" [currency]="currency" [hidden]="hidden" [signed]="true"></app-figure></b>
          </li>
        } @empty {
          <li>{{ 'cashFlow.nothingChanged' | t }}</li>
        }
      </ul>
    }`,
  styles: `
    p {
      margin: 4px 0 0;
      color: var(--app-muted);
      font-size: 13px;
    }

    .left-out {
      color: inherit;
    }

    ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }

    li {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 16px;
      padding: 10px 0;
    }

    li + li {
      border-top: 1px solid var(--app-line);
    }

    /* the room above the text is part of the link */
    app-category-link {
      display: block;
      margin: -10px 0;
    }

    small {
      position: relative;
      display: block;
      margin-top: 2px;
      color: var(--app-muted);
      font-size: 13px;
    }`
})
export class ChangesComponent {
  @Input({required: true}) changes!: Changes;
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  /** what the payments of a category are opened with */
  @Input({required: true}) params: Params = {};
  readonly monthNames = monthNames;

  /** Less than one unit would be shown as zero. */
  get visible(): CategoryChange[] {
    return this.changes.categories.filter(({amount, usual}) => Math.round(amount - usual));
  }
}
