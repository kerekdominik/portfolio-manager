import {Component} from '@angular/core';
import {RouterLink} from '@angular/router';

@Component({
  selector: 'app-not-found',
  standalone: true,
  imports: [RouterLink],
  template: `
    <main>
      <h1>Page not found</h1>
      <p>There is nothing at this address.</p>
      <a routerLink="/">Go to the start page</a>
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
