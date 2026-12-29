import { Pipe, PipeTransform } from '@angular/core';

/** Writes a gain or loss with its sign, so it does not depend on colour: +$495, −37.5%. */
@Pipe({name: 'signed', standalone: true})
export class SignedPipe implements PipeTransform {
  transform(value: number, unit: 'money' | 'percent' = 'money'): string {
    const rounded = unit === 'money' ? Math.round(value) : Math.round(value * 10) / 10;
    const size = Math.abs(rounded).toLocaleString('en-US', unit === 'money'
      ? {style: 'currency', currency: 'USD', maximumFractionDigits: 0}
      : {minimumFractionDigits: 1, maximumFractionDigits: 1});
    return `${rounded < 0 ? '−' : '+'}${size}${unit === 'percent' ? '%' : ''}`;
  }
}
