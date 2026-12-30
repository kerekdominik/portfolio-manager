import { Component, computed, inject } from '@angular/core';
import { DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CurrencyService } from '../../../core/services/currency.service';
import { fromIsoDate } from '../../../components/services/dates';

/** The ECB publishes on working days; around Easter five days pass between two rates. */
const LONGEST_GAP = 5;
const DAY = 24 * 60 * 60 * 1000;

/** Which exchange rate the amounts on the page were converted at, with a warning if it is an old one. */
@Component({
  selector: 'app-rate-note',
  standalone: true,
  imports: [DayPipe, TranslatePipe],
  template: `
    @if (current(); as main) {
      @if (main.usdRate === null) {
        <p class="old"><span aria-hidden="true">⚠</span> {{ 'rate.none' | t }}</p>
      } @else if (main.currency !== 'USD') {
        @if (age() > longestGap) {
          <p class="old"><span aria-hidden="true">⚠</span> {{ 'rate.old' | t:{date: (main.rateDay | day:'MMM d'), days: age()} }}</p>
        } @else {
          <p>{{ 'rate.day' | t:{date: (main.rateDay | day:'MMM d')} }}</p>
        }
        @if (missesPurchaseRate()) {
          <p class="old"><span aria-hidden="true">⚠</span> {{ 'rate.purchaseMissing' | t }}</p>
        }
      }
    }
  `,
  styles: `
    p { margin: 0 0 12px; color: var(--app-muted); font-size: 14px; }
    .old { color: var(--app-ink); }
  `
})
export class RateNoteComponent {
  readonly current = inject(CurrencyService).current;
  readonly longestGap = LONGEST_GAP;
  readonly missesPurchaseRate = computed(() => Object.values(this.current()?.purchaseRates ?? {}).includes(null));
  readonly age = computed(() => {
    const day = this.current()?.rateDay;
    return day ? Math.floor((Date.now() - fromIsoDate(day).getTime()) / DAY) : 0;
  });
}
