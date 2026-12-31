import './texts';
import { Component, Input } from '@angular/core';
import { TranslatePipe } from '../../core/i18n/i18n.pipes';
import { Key } from '../../core/i18n/i18n';
import { FigureComponent } from './figure.component';
import { monthName } from './period';

/** @param name left out if the page already says what the amounts are */
export interface Bar {
  name?: Key;
  amount: number;
  kind: 'in' | 'out' | 'cash' | 'portfolio';
}

export interface MonthBars {
  /** yyyy-MM */
  month: string;
  complete: boolean;
  /** how many transactions are in no amount */
  leftOut: number;
  bars: Bar[];
  /** of all bars, if the page shows it */
  total?: number;
}

/** Amounts per month, as bars of one scale. */
@Component({
  selector: 'app-months',
  standalone: true,
  imports: [FigureComponent, TranslatePipe],
  template: `
    <ul>
      @for (month of months; track month.month) {
        <li>
          <h4>{{ monthName(month.month) }}</h4>
          @if (month.total !== undefined) {
            <b class="total"><app-figure [value]="month.total" [currency]="currency" [hidden]="hidden"></app-figure></b>
          }
          @if (!month.complete) {
            <small class="not-complete"><span aria-hidden="true">⚠</span> {{ 'cashFlow.notComplete' | t }}</small>
          }
          @if (month.leftOut) {
            <small class="left-out"><span aria-hidden="true">⚠</span> {{ (month.leftOut === 1 ? 'cashFlow.oneLeftOut' : 'cashFlow.leftOut') | t:{count: month.leftOut} }}</small>
          }
          @for (bar of month.bars; track $index) {
            <div class="row" [class.nameless]="!bar.name">
              @if (bar.name) {
                <span>{{ bar.name | t }}</span>
              }
              <span class="track" aria-hidden="true"><span [class]="bar.kind" [style.width.%]="share(bar.amount)"></span></span>
              <b><app-figure [value]="bar.amount" [currency]="currency" [hidden]="hidden"></app-figure></b>
            </div>
          }
        </li>
      }
    </ul>`,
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

    .nameless {
      grid-template-columns: minmax(0, 1fr) 112px;
    }

    .row b {
      text-align: right;
    }

    .track span {
      display: block;
      height: 12px;
      border-radius: 3px;
    }

    .total {
      margin-right: 8px;
    }

    .in,
    .cash {
      background: var(--app-info);
    }

    .out {
      background: var(--app-spending);
    }

    .portfolio {
      background: color-mix(in srgb, var(--app-info) 50%, var(--app-surface));
    }`
})
export class MonthsComponent {
  @Input({required: true}) months: MonthBars[] = [];
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  readonly monthName = monthName;

  /** In percent of the largest amount of all months. More refunds than spending have no bar. */
  share(value: number): number {
    const largest = Math.max(...this.months.flatMap(({bars}) => bars.map(({amount}) => amount)));
    return largest > 0 ? Math.max(value, 0) / largest * 100 : 0;
  }
}
