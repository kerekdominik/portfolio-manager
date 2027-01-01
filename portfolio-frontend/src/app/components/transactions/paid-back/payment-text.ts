import '../texts';
import { t } from '../../../core/i18n/i18n';
import { amount, day } from '../../../core/i18n/i18n.pipes';
import { BillPayment } from '../../services/statement.service';
import { KIND_NAMES } from '../categories/category-labels';

/** What tells a payment from the others. Its cost is shown without a sign. */
export function paymentText({shop, partner, kind, day: paidOn, amount: paid}: BillPayment, currency: string, hidden: boolean): string {
  return [shop ?? partner ?? t(KIND_NAMES[kind]), day(paidOn), ...(hidden ? [] : [amount(-paid, currency)])].join(' · ');
}
