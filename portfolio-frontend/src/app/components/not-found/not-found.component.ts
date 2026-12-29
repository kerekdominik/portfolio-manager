import {Component} from '@angular/core';
import {RouterLink} from '@angular/router';
import {TranslatePipe} from '../../core/i18n/i18n.pipes';

@Component({
  selector: 'app-not-found',
  standalone: true,
  imports: [RouterLink, TranslatePipe],
  template: `
    <main>
      <h1>{{ 'notFound.title' | t }}</h1>
      <p>{{ 'notFound.text' | t }}</p>
      <a routerLink="/">{{ 'notFound.home' | t }}</a>
    </main>
  `,
  styles: `
    main { padding: 48px 16px; text-align: center; }
    h1 { margin: 0 0 12px; font: 700 22px var(--app-heading-font); }
    p { margin: 0 0 16px; color: var(--app-muted); }
    a { color: var(--app-accent); }
  `
})
export class NotFoundComponent {}
