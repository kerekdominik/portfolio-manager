import { Pipe, PipeTransform } from '@angular/core';
import { dollars, money, num, toShownCurrency } from '../../core/i18n/i18n.pipes';

/**
 * Writes a gain or loss (in US dollars or percent) with its sign, so it does not depend on colour: +$495, −37.5%.
 * 'money' converts it to the main currency, 'dollars' does not.
 */
@Pipe({name: 'signed', standalone: true, pure: false})
export class SignedPipe implements PipeTransform {
  transform(value: number, unit: 'money' | 'dollars' | 'percent' = 'money'): string {
    const size = Math.abs(value);
    switch (unit) {
      case 'money':
        return sign(Math.round(toShownCurrency(value))) + money(size, '1.0-0');
      case 'dollars':
        return sign(Math.round(value)) + dollars(size, '1.0-0');
      case 'percent':
        return `${sign(Math.round(value * 10))}${num(size, '1.1-1')}%`;
    }
  }
}

function sign(rounded: number): string {
  return rounded < 0 ? '−' : '+';
}
