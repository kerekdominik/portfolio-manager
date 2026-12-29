import { Component, Input } from '@angular/core';

/** Why a form could not be saved; nothing while there is no message. */
@Component({
  selector: 'app-form-error',
  standalone: true,
  template: `@if (message) {<p role="alert">{{ message }}</p>}`,
  styles: `p { margin: 0 0 8px; color: var(--app-loss); }`
})
export class FormErrorComponent {
  @Input() message = '';
}
