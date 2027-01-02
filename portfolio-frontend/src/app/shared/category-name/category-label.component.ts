import { Component, HostBinding, Input } from '@angular/core';
import { Category, StandardCategory } from '../../components/services/category.service';

/** The hue of each default category, apart from its neighbours in a list. Without one it is grey. */
const HUES: Record<StandardCategory, number | null> = {
  SALARY: 140, OTHER_INCOME: 170, HOUSING: 215, GROCERIES: 85, EATING_OUT: 25, TRANSPORT: 195, SHOPPING: 325, SUBSCRIPTIONS: 260,
  HEALTH: 0, OTHER: null, JOINT_ACCOUNT: 290, INVESTING: 48, OWN_TRANSFER: null
};
/** Turns the hue by this much for each category, so that those added one after the other differ clearly. */
const GOLDEN_ANGLE = 137.5;

type Coloured = Pick<Category, 'id'> & Partial<Pick<Category, 'standard'>>;

/** The hue in degrees, always the same for a category, or null for grey. A subcategory has the one of its category, see wholeOf. */
export function hueOf({id, standard}: Coloured): number | null {
  return standard ? HUES[standard] : Math.round(id * GOLDEN_ANGLE) % 360;
}

/** A coloured label around the name of a category. The name says it too, so nothing depends on seeing the colour. */
@Component({
  selector: 'app-category-label',
  standalone: true,
  template: '<ng-content></ng-content>',
  styles: `
    :host {
      display: inline-block;
      padding: 2px 10px;
      border-radius: 10px;
      background: hsl(var(--hue) var(--saturation) var(--app-label-ground));
      color: hsl(var(--hue) var(--saturation) var(--app-label-ink));
      font-size: 13px;
      font-weight: 600;
      overflow-wrap: anywhere;
    }`
})
export class CategoryLabelComponent {
  /** for a subcategory the one it belongs to, which gives it its colour */
  @Input({required: true}) category!: Coloured;

  @HostBinding('style.--hue') get hue(): number {
    return hueOf(this.category) ?? 0;
  }

  @HostBinding('style.--saturation') get saturation(): string {
    return hueOf(this.category) === null ? '0%' : '70%';
  }
}
