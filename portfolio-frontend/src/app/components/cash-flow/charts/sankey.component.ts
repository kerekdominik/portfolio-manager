import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, Input } from '@angular/core';
import { FigureComponent } from './figure.component';
import { Sankey } from './sankey';

/** The way of the money. The names and amounts are lists, so the drawing between them says nothing more. */
@Component({
  selector: 'app-sankey',
  standalone: true,
  imports: [FigureComponent, NgTemplateOutlet],
  template: `
    <ng-container *ngTemplateOutlet="side; context: {$implicit: sankey.sources, name: 'sources'}"></ng-container>
    <svg aria-hidden="true" preserveAspectRatio="none" [attr.viewBox]="'0 0 100 ' + sankey.height" [style.height.px]="sankey.height">
      @for (band of sankey.sources.concat(sankey.uses); track $index) {
        <path [attr.d]="band.path" [style.--hue]="band.hue ?? 0" [style.--saturation]="band.hue === null ? '0%' : '60%'"></path>
      }
      <rect x="49" width="2" [attr.y]="sankey.moneyTop" [attr.height]="sankey.moneyHeight"></rect>
    </svg>
    <ng-container *ngTemplateOutlet="side; context: {$implicit: sankey.uses, name: 'uses'}"></ng-container>

    <ng-template #side let-bands let-name="name">
      <ul [class]="name" [style.height.px]="sankey.height">
        @for (band of bands; track $index) {
          <li [style.top.px]="band.middle"><span>{{ band.name }}</span> <b><app-figure [value]="band.amount" [currency]="currency" [hidden]="hidden"></app-figure></b></li>
        }
      </ul>
    </ng-template>`,
  styles: `
    :host {
      display: grid;
      grid-template-columns: minmax(0, 150px) minmax(0, 1fr) minmax(0, 170px);
      gap: 8px;
      margin-top: 12px;
    }

    svg {
      width: 100%;
    }

    path {
      fill: hsl(var(--hue) var(--saturation) 50% / 45%);
    }

    rect {
      fill: var(--app-muted);
    }

    ul {
      position: relative;
      margin: 0;
      padding: 0;
      list-style: none;
      font-size: 13px;
    }

    li {
      position: absolute;
      width: 100%;
      transform: translateY(-50%);
    }

    li span {
      display: block;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    .sources {
      text-align: right;
    }`
})
export class SankeyComponent {
  @Input({required: true}) sankey!: Sankey;
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
}
