import '../texts';
import { Component, Input } from '@angular/core';
import { amount, TranslatePipe } from '../../../core/i18n/i18n.pipes';

/** An amount in whole units. A hidden one is not in the page at all, so nothing can read it out. */
@Component({
  selector: 'app-figure',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    @if (hidden) {
      <span class="hidden-amount"><span aria-hidden="true">•••</span><span class="cdk-visually-hidden">{{ 'cashFlow.hiddenAmount' | t }}</span></span>
    } @else {
      {{ text }}
    }`,
  styles: ':host { white-space: nowrap; }'
})
export class FigureComponent {
  @Input({required: true}) value = 0;
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  /** with a plus if it is more than zero */
  @Input() signed = false;

  /** Never minus zero. */
  get text(): string {
    const whole = Math.round(this.value) || 0;
    return (this.signed && whole > 0 ? '+' : '') + amount(whole, this.currency, '1.0-0');
  }
}
