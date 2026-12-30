import { HttpTestingController } from '@angular/common/http/testing';
import { MainCurrency } from './currency.service';

export const DOLLARS: MainCurrency = {currency: 'USD', usdRate: 1, rateDay: '2026-12-29', purchaseRates: {}};

/** Answers the pending request for the main currency, for which there is only one however many parts of a page ask. */
export function respondCurrency(http: HttpTestingController, current: MainCurrency = DOLLARS): void {
  const pending = http.match({method: 'GET', url: '/api/user/me/currency'}).filter(request => !request.cancelled);
  expect(pending.length).withContext('pending requests for the main currency').toBe(1);
  pending[0].flush(current);
}
