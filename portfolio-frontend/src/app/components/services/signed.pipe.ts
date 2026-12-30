import { Pipe, PipeTransform } from '@angular/core';
import { money, num, toShownCurrency } from '../../core/i18n/i18n.pipes';

/** Writes a gain or loss (in US dollars or percent) with its sign, so it does not depend on colour: +$495, −37.5%. */
@Pipe({name: 'signed', standalone: true, pure: false})
export class SignedPipe implements PipeTransform {
  transform(value: number, unit: 'money' | 'percent' = 'money'): string {
    const rounded = unit === 'money' ? Math.round(toShownCurrency(value)) : Math.round(value * 10) / 10;
    const written = unit === 'money' ? money(Math.abs(value), '1.0-0') : `${num(Math.abs(rounded), '1.1-1')}%`;
    return `${rounded < 0 ? '−' : '+'}${written}`;
  }
}
