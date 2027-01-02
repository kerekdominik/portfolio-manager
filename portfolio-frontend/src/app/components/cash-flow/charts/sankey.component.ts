import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, HostBinding, Input } from '@angular/core';
import { Params, RouterLink } from '@angular/router';
import { FigureComponent } from '../../../shared/cash-flow/figure.component';
import { paymentsPath } from '../category-link.component';
import { Sankey } from './sankey';

/** The way of the money. The names and amounts are lists, so the drawing between them says nothing more. */
@Component({
  selector: 'app-sankey',
  standalone: true,
  imports: [FigureComponent, NgTemplateOutlet, RouterLink],
  template: `
    <ng-container *ngTemplateOutlet="side; context: {$implicit: sankey.sources, name: 'sources'}"></ng-container>
    @if (detailed) {
      <svg class="on" aria-hidden="true" preserveAspectRatio="none" [attr.viewBox]="'0 0 100 ' + sankey.height" [style.height.px]="sankey.height">
        @for (band of sankey.uses; track $index) {
          @if (band.goesOn) {
            <rect width="100" [class.thin]="band.thickness < thin" [attr.y]="band.top" [attr.height]="band.thickness" [style.--hue]="band.hue ?? 0" [style.--saturation]="band.hue === null ? '0%' : '60%'"></rect>
          }
        }
      </svg>
    }
    <ng-container *ngTemplateOutlet="drawing; context: {$implicit: sankey.sources.concat(sankey.uses), money: true}"></ng-container>
    <ng-container *ngTemplateOutlet="side; context: {$implicit: sankey.uses, name: 'uses'}"></ng-container>
    @if (detailed) {
      <ng-container *ngTemplateOutlet="drawing; context: {$implicit: sankey.parts, money: false}"></ng-container>
      <ng-container *ngTemplateOutlet="side; context: {$implicit: sankey.parts, name: 'parts'}"></ng-container>
    }

    <ng-template #drawing let-bands let-money="money">
      <svg aria-hidden="true" preserveAspectRatio="none" [attr.viewBox]="'0 0 100 ' + sankey.height" [style.height.px]="sankey.height">
        @for (band of bands; track $index) {
          <path [attr.d]="band.path" [class.thin]="band.thickness < thin" [style.--hue]="band.hue ?? 0" [style.--saturation]="band.hue === null ? '0%' : '60%'"></path>
          @if (detailed) {
            <line [attr.x1]="band.outerX" [attr.x2]="band.outerX" [attr.y1]="band.top" [attr.y2]="band.top + Math.max(band.thickness, 2)"
                  [style.--hue]="band.hue ?? 0" [style.--saturation]="band.hue === null ? '0%' : '60%'"></line>
          }
        }
        @if (money) {
          <rect x="49" width="2" [attr.y]="sankey.moneyTop" [attr.height]="sankey.moneyHeight"></rect>
        }
      </svg>
    </ng-template>

    <ng-template #side let-bands let-name="name">
      <ul [class]="name" [style.height.px]="sankey.height">
        @for (band of bands; track $index) {
          <li [style.top.px]="band.middle">
            @if (band.categoryId === undefined) {
              <ng-container *ngTemplateOutlet="text; context: {$implicit: band}"></ng-container>
            } @else {
              <a [routerLink]="paymentsPath(band.categoryId)" [queryParams]="params"><ng-container *ngTemplateOutlet="text; context: {$implicit: band}"></ng-container></a>
            }
          </li>
        }
      </ul>
    </ng-template>

    <ng-template #text let-band>
      <span class="name" [title]="band.whole ? band.whole + ' › ' + band.name : band.name">
        @if (band.whole) {<span class="cdk-visually-hidden">{{ band.whole }} › </span>}{{ band.name }}</span> <b><app-figure [value]="band.amount" [currency]="currency" [hidden]="hidden"></app-figure></b>
    </ng-template>`,
  styles: `
    :host {
      display: grid;
      grid-template-columns: minmax(0, 150px) minmax(0, 1fr) minmax(0, 170px);
      gap: 8px;
      margin-top: 12px;
    }

    /* sources, bands, uses, bands, parts */
    :host(.detailed) {
      grid-template-columns: minmax(0, 150px) minmax(60px, 3fr) minmax(0, 150px) minmax(60px, 2fr) minmax(0, 200px);
    }

    svg {
      width: 100%;
    }

    path {
      fill: hsl(var(--hue) var(--saturation) 50% / 45%);
    }

    /* the same colour without letting anything through, so that the drawings can overlap where a band goes on */
    :host(.detailed) path,
    .on rect {
      fill: color-mix(in srgb, hsl(var(--hue) var(--saturation) 50%) 45%, var(--app-surface));
    }

    /* pale ones could hardly be seen */
    path.thin,
    :host(.detailed) path.thin,
    .on .thin {
      fill: color-mix(in srgb, hsl(var(--hue) var(--saturation) 50%) 70%, var(--app-surface));
    }

    /* the end of a band, where its label is */
    line {
      stroke: hsl(var(--hue) var(--saturation) 50%);
      stroke-width: 4px;
      vector-effect: non-scaling-stroke;
    }

    :host(.detailed) svg {
      overflow: visible;
    }

    /* behind the labels of the uses, over the gaps on both sides and one pixel more, or a line could show there */
    .on,
    :host(.detailed) .uses {
      grid-area: 1 / 3;
    }

    .on {
      width: calc(100% + 18px);
      margin: 0 -9px;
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

    a {
      display: flex;
      min-height: 44px;
      flex-direction: column;
      justify-content: center;
      color: inherit;
      text-decoration: none;
    }

    a .name {
      color: var(--app-accent);
    }

    .name {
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
  readonly paymentsPath = paymentsPath;
  readonly Math = Math;
  /** in pixels */
  readonly thin = 4;
  @Input({required: true}) sankey!: Sankey;
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;
  /** what the payments of a category are opened with */
  @Input({required: true}) params: Params = {};

  /** with the parts of the uses in a column of their own */
  @HostBinding('class.detailed') get detailed(): boolean {
    return this.sankey.parts.length > 0;
  }
}
