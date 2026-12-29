import { Component } from '@angular/core';
import { language, LANGUAGES, setLanguage } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';

/** English or Magyar; the choice takes effect at once. */
@Component({
  selector: 'app-language-switch',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    <div role="group" [attr.aria-label]="'language.label' | t">
      @for (option of options; track option.code) {
        <button type="button" [attr.lang]="option.code" [attr.aria-pressed]="language() === option.code"
                (click)="choose(option.code)">{{ option.name }}</button>
      }
    </div>
  `,
  styles: `
    div { display: flex; gap: 8px; }
    button {
      min-height: 44px;
      padding: 0 16px;
      border: 1px solid var(--app-line);
      border-radius: 8px;
      background: none;
      color: var(--app-ink);
      font: inherit;
      cursor: pointer;
    }
    button[aria-pressed='true'] {
      border-color: var(--app-accent);
      background: var(--app-accent);
      color: var(--app-on-accent);
    }
  `
})
export class LanguageSwitchComponent {
  readonly options = LANGUAGES;
  readonly language = language;
  readonly choose = setLanguage;
}
