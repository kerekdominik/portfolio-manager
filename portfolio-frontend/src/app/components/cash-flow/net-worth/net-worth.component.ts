import '../texts';
import { Component, Input } from '@angular/core';
import { DayPipe, TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { FigureComponent } from '../../../shared/cash-flow/figure.component';
import { NetWorth } from '../../services/cash-flow.service';

/** What the user has at the bank and in the portfolio, how much of the change was gained, and what is not included. */
@Component({
  selector: 'app-net-worth',
  standalone: true,
  imports: [DayPipe, FigureComponent, TranslatePipe],
  templateUrl: './net-worth.component.html',
  styleUrls: ['../../transactions/transactions.component.css', '../cash-flow.component.css', './net-worth.component.css']
})
export class NetWorthComponent {
  @Input({required: true}) worth!: NetWorth;
  @Input({required: true}) currency = '';
  @Input({required: true}) hidden = false;

  /** The portfolio is not known before it was saved for the first time. Anything else unknown lacks a balance or a rate. */
  get isBeforeSavedDays(): boolean {
    const {portfolioSince, day} = this.worth;
    return portfolioSince === null || day < portfolioSince;
  }
}
