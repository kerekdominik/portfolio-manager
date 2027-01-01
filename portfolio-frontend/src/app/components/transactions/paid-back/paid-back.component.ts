import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, DestroyRef, EventEmitter, inject, Input, OnChanges, Output, SimpleChanges } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subscription } from 'rxjs';
import { t } from '../../../core/i18n/i18n';
import { DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { reason } from '../../services/reason';
import { BillPayment, PaymentsToChoose, StatementService, Transaction } from '../../services/statement.service';
import { paymentText } from './payment-text';

/** Lets the user say which payment money received was paid back for. Shows nothing for any other transaction. */
@Component({
  selector: 'app-paid-back',
  standalone: true,
  imports: [DayPipe, NgTemplateOutlet, TranslatePipe],
  templateUrl: './paid-back.component.html',
  styleUrls: ['../transactions.component.css', './paid-back.component.css']
})
export class PaidBackComponent implements OnChanges {
  @Input({required: true}) transaction!: Transaction;
  /** the payments it was probably paid back for, the nearest first */
  @Input() suggested: BillPayment[] | undefined;
  @Input({required: true}) disabled = false;
  /** leaves the amounts out */
  @Input() hidden = false;
  /** the link was saved or undone, so both sides have to be loaded again */
  @Output() readonly changed = new EventEmitter<void>();
  /** the user said that it is no split bill, so there is nothing to suggest any more */
  @Output() readonly declined = new EventEmitter<void>();

  choosing = false;
  state: 'loading' | 'error' | 'empty' | 'ready' = 'loading';
  payments: PaymentsToChoose = {days: 0, likely: [], others: []};
  chosen: number | null = null;
  saving = false;
  error = '';

  private request?: Subscription;
  private readonly statements = inject(StatementService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnChanges({transaction}: SimpleChanges): void {
    if (transaction) {
      this.stop();
      this.saving = false;
    }
  }

  get canBeLinked(): boolean {
    const {kind, amount, pair, move, inPockets, contribution} = this.transaction;
    return kind === 'TRANSFER' && amount > 0 && !pair && !move && !inPockets && contribution !== 'BY_USER';
  }

  get suggestions(): BillPayment[] {
    return this.canBeLinked && !this.transaction.excluded ? this.suggested ?? [] : [];
  }

  textOf(bill: BillPayment): string {
    return paymentText(bill, this.transaction.currency, this.hidden);
  }

  choose(): void {
    this.choosing = true;
    this.state = 'loading';
    this.error = '';
    this.chosen = null;
    this.request = this.statements.paymentsFor(this.transaction.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: payments => {
        this.payments = payments;
        this.state = payments.likely.length || payments.others.length ? 'ready' : 'empty';
      },
      error: err => {
        console.error('Failed to load the payments to choose from', err);
        this.state = 'error';
      }
    });
  }

  stop(): void {
    this.request?.unsubscribe();
    this.choosing = false;
    this.error = '';
  }

  link(paymentId: number | null): void {
    if (paymentId) {
      this.save(this.statements.linkPayment(this.transaction.id, paymentId), this.changed);
    }
  }

  undo(): void {
    this.save(this.statements.unlinkPayment(this.transaction.id), this.changed);
  }

  decline(): void {
    this.save(this.statements.declineSplit(this.transaction.id), this.declined);
  }

  /** @param saved emits once it is. The buttons are off until the row is shown anew */
  private save(change: Observable<void>, saved: EventEmitter<void>): void {
    this.saving = true;
    this.error = '';
    change.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        // with a declined suggestion the row stays as it is
        this.saving = saved !== this.declined;
        saved.emit();
      },
      error: err => {
        this.saving = false;
        this.error = reason(err, t('transactions.correctFailed'));
      }
    });
  }
}
