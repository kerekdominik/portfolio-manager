import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { MonthFlow } from '../../services/cash-flow.service';
import { monthName } from '../period';
import { FigureComponent } from './figure.component';

/** Money in and out per month, as bars of one scale. */
@Component({
  selector: 'app-months',
  standalone: true,
  imports: [FigureComponent, NgTemplateOutlet, TranslatePipe],
  template: `
    <ul>
      @for (month of months; track month.month) {
        <li>
          <h4>{{ monthName(month.month) }}</h4>
          @if (!month.complete) {
            <small class="not-complete"><span aria-hidden="true">⚠</span> {{ 'cashFlow.notComplete' | t }}</small>
          }
          @if (month.leftOut) {
            <small class="left-out"><span aria-hidden="true">⚠</span> {{ (month.leftOut === 1 ? 'cashFlow.oneLeftOut' : 'cashFlow.leftOut') | t:{count: month.leftOut} }}</small>
          }
          <ng-container *ngTemplateOutlet="bar; context: {$implicit: month.moneyIn, name: 'cashFlow.moneyIn', kind: 'in'}"></ng-container>
          <ng-container *ngTemplateOutlet="bar; context: {$implicit: month.moneyOut, name: 'cashFlow.moneyOut', kind: 'out'}"></ng-container>
        </li>
      }
    </ul>

    <ng-template #bar let-value let-name="name" let-kind="kind">
      <div class="row">
        <span>{{ $any(name) | t }}</span>
        <span class="track" aria-hidden="true"><span [class]="kind" [style.width.%]="share(value)"></span></span>
        <b><app-figure [value]="value" [currency]="currency" [hidden]="hidden"></app-figure></b>
      </div>
    </ng-template>`,
  styles: `
    ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }

    li {
      padding: 10px 0;
    }

    li + li {
      border-top: 1px solid var(--app-line);
    }

    h4 {
      display: inline;
      margin: 0 8px 0 0;
      font: inherit;
      font-weight: 700;
    }

    small {
      margin-right: 8px;
      font-size: 13px;
    }

    .row {
      display: grid;
      grid-template-columns: 72px minmax(0, 1fr) 112px;
      align-items: center;
      gap: 8px;
      margin-top: 4px;
      font-size: 13px;
    }

    .row b {
      text-align: right;
    }

    .track span {
      display: block;
      height: 12px;
      border-radius: 3px;
    }

    .in {
      background: var(--app-info);
    }

    .out {
      background: var(--app-spending);
    }`
})
export class MonthsComponent {
  @Input({required: true}) months: MonthFlow[] = [];
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  readonly monthName = monthName;

  /** In percent of the largest amount of all months. More refunds than spending have no bar. */
  share(value: number): number {
    const largest = Math.max(...this.months.flatMap(({moneyIn, moneyOut}) => [moneyIn, moneyOut]));
    return largest > 0 ? Math.max(value, 0) / largest * 100 : 0;
  }
}
