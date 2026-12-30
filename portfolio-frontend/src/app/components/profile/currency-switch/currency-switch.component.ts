import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Key } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CURRENCIES, Currency, CurrencyService } from '../../../core/services/currency.service';

/** The main currency; the choice is kept with the account, so it is the same on every device. */
@Component({
  selector: 'app-currency-switch',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    @switch (state) {
      @case ('loading') {
        <p>{{ 'currency.loading' | t }}</p>
      }
      @case ('error') {
        <p role="alert">{{ 'currency.loadFailed' | t }}</p>
        <button type="button" class="retry" (click)="load()">{{ 'common.tryAgain' | t }}</button>
      }
      @case ('ready') {
        <div role="group" [attr.aria-label]="'currency.label' | t">
          @for (option of options; track option) {
            <button type="button" class="choice" [disabled]="saving" [attr.aria-pressed]="current()?.currency === option"
                    (click)="choose(option)">{{ option }}</button>
          }
        </div>
        <p>{{ 'currency.hint' | t }}</p>
        @if (failure) {
          <p role="alert">{{ failure | t }}</p>
        }
      }
    }
  `,
  styles: `
    div { display: flex; flex-wrap: wrap; gap: 8px; }
    p { margin: 8px 0 0; color: var(--app-muted); }
    p[role='alert'] { color: var(--app-loss); }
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
export class CurrencySwitchComponent implements OnInit {
  readonly options = CURRENCIES;
  state: 'loading' | 'error' | 'ready' = 'loading';
  saving = false;
  failure?: Key;

  private readonly currencies = inject(CurrencyService);
  private readonly destroyRef = inject(DestroyRef);
  readonly current = this.currencies.current;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    this.currencies.load().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.state = 'ready',
      error: err => {
        console.error('Failed to load the main currency', err);
        this.state = 'error';
      }
    });
  }

  choose(currency: Currency): void {
    this.failure = undefined;
    this.saving = true;
    // not cancelled when the page is left: the choice was made
    this.currencies.change(currency).subscribe({
      next: () => this.saving = false,
      error: err => {
        console.error('Failed to save the main currency', err);
        this.saving = false;
        this.failure = 'currency.saveFailed';
      }
    });
  }
}
