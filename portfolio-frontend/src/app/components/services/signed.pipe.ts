import { Pipe, PipeTransform } from '@angular/core';
import { money, num } from '../../core/i18n/i18n.pipes';

/** Writes a gain or loss with its sign, so it does not depend on colour: +$495, −37.5%. */
@Pipe({name: 'signed', standalone: true, pure: false})
export class SignedPipe implements PipeTransform {
  transform(value: number, unit: 'money' | 'percent' = 'money'): string {
    const rounded = unit === 'money' ? Math.round(value) : Math.round(value * 10) / 10;
    const size = Math.abs(rounded);
    const written = unit === 'money' ? money(size, '1.0-0') : `${num(size, '1.1-1')}%`;
    return `${rounded < 0 ? '−' : '+'}${written}`;
  }
}
