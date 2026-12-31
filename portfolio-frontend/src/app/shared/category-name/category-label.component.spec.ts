import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CategoryLabelComponent, hueOf } from './category-label.component';

@Component({
  standalone: true,
  imports: [CategoryLabelComponent],
  template: '<app-category-label [category]="category">Groceries</app-category-label>'
})
class HostComponent {
  category: { id: number; standard: 'GROCERIES' | 'OTHER' | null } = {id: 21, standard: 'GROCERIES'};
}

describe('CategoryLabelComponent', () => {
  it('shows the name in the colour of the category', () => {
    const fixture = TestBed.createComponent(HostComponent);
    fixture.detectChanges();
    const label: HTMLElement = fixture.nativeElement.querySelector('app-category-label');
    expect(label.textContent).toBe('Groceries');
    expect(label.style.getPropertyValue('--hue')).toBe('85');
    expect(label.style.getPropertyValue('--saturation')).toBe('70%');

    fixture.componentInstance.category = {id: 22, standard: 'OTHER'};
    fixture.detectChanges();
    expect(label.style.getPropertyValue('--saturation')).toBe('0%');
  });

  it('gives categories of the user different colours, always the same one', () => {
    const hues = [40, 41, 42, 43].map(id => hueOf({id, standard: null}));
    expect(new Set(hues).size).toBe(4);
    expect(hueOf({id: 40, standard: null})).toBe(hues[0]);
  });
});
