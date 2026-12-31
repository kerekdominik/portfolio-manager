import { Component, inject } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatNativeDateModule } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MAT_DIALOG_DATA, MatDialogActions, MatDialogClose, MatDialogContent, MatDialogRef, MatDialogTitle } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { CALENDAR_PROVIDERS } from '../../../core/i18n/calendar';
import { t } from '../../../core/i18n/i18n';
import { NumPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { FormErrorComponent } from '../../../shared/components/form-error/form-error.component';
import { fromIsoDate, toIsoDate } from '../../services/dates';
import { reason } from '../../services/reason';
import { QuantityChange } from '../../services/quantity-change';
import { SoldOrMistakeData } from './sold-or-mistake-data';
import './texts';

/** Asks why there is less of a holding and saves the answer; closes with true once it is saved. */
@Component({
  selector: 'app-sold-or-mistake',
  standalone: true,
  imports: [TranslatePipe, NumPipe, ReactiveFormsModule, MatButtonModule, MatDatepickerModule, MatNativeDateModule,
    MatDialogTitle, MatDialogContent, MatDialogActions, MatDialogClose, MatFormFieldModule, MatInputModule, FormErrorComponent],
  providers: [CALENDAR_PROVIDERS],
  templateUrl: './sold-or-mistake.component.html',
  styleUrl: './sold-or-mistake.component.css'
})
export class SoldOrMistakeComponent {
  readonly data = inject<SoldOrMistakeData>(MAT_DIALOG_DATA);
  readonly today = new Date();
  readonly bought = this.data.lot.purchaseDate ? fromIsoDate(this.data.lot.purchaseDate) : null;
  /** The date and the price count only for a sale. */
  readonly form = new FormGroup({
    reason: new FormControl<QuantityChange['reason'] | null>(null, Validators.required),
    date: new FormControl<Date | null>({value: this.today, disabled: true}, Validators.required),
    price: new FormControl<number | null>({value: null, disabled: true}, [Validators.required, Validators.min(0)])
  });
  saving = false;
  errorMessage = '';

  private readonly ref = inject<MatDialogRef<SoldOrMistakeComponent, boolean>>(MatDialogRef);

  constructor() {
    const {date, price, reason: chosen} = this.form.controls;
    chosen.valueChanges.pipe(takeUntilDestroyed()).subscribe(value => {
      for (const control of [date, price]) {
        if (value === 'SOLD') {
          control.enable();
        } else {
          control.disable();
        }
      }
    });
  }

  get sold(): boolean {
    return this.form.value.reason === 'SOLD';
  }

  save(): void {
    if (this.form.invalid || this.saving) {
      return;
    }
    this.setSaving(true);
    this.errorMessage = '';
    this.data.save(this.answer()).subscribe({
      next: () => this.ref.close(true),
      error: (error: HttpErrorResponse) => {
        console.error('Saving failed:', error);
        this.errorMessage = reason(error, t('form.saveFailed'));
        this.setSaving(false);
      }
    });
  }

  private answer(): QuantityChange {
    const previousQuantity = this.data.lot.quantity;
    const {date, price} = this.form.value;
    return this.sold
      ? {reason: 'SOLD', previousQuantity, date: toIsoDate(date!), price: price!}
      : {reason: 'MISTAKE', previousQuantity};
  }

  /** It stays open meanwhile, so that the outcome is seen. */
  private setSaving(saving: boolean): void {
    this.saving = saving;
    this.ref.disableClose = saving;
  }
}
