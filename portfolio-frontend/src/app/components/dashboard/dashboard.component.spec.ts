import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { DashboardComponent } from './dashboard.component';
import { DOLLARS, respondCurrency } from '../../core/services/currency.testing';
import { MainCurrency } from '../../core/services/currency.service';
import { toIsoDate } from '../services/dates';

describe('DashboardComponent', () => {
  let fixture: ComponentFixture<DashboardComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const apple = {id: 1, name: 'Apple', symbol: 'AAPL', quantity: 10, price: 100, currentPrice: 150, groupName: 'Tech'};
  const bitcoin = {id: 2, coinId: 'bitcoin', name: 'Bitcoin', symbol: 'btc', quantity: 1, price: 3000, currentPrice: 1000};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(DashboardComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  function respond(stocks: object[], cryptos: object[], currency: MainCurrency = DOLLARS) {
    respondCurrency(http, currency);
    http.expectOne('/api/stock').flush(stocks);
    http.expectOne('/api/crypto').flush(cryptos);
    fixture.detectChanges();
  }

  const text = (selector: string) => page.querySelector(selector)!.textContent!.replace(/\s+/g, ' ').trim();

  it('shows that it is loading', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
  });

  it('shows total value and gain or loss first', () => {
    respond([apple], [bitcoin]);

    expect(text('.total')).toContain('$2,500');
    expect(text('.total')).toContain('−$1,500 (−37.5%)');
    expect(text('.stocks')).toContain('+$500 (+50.0%)');
    expect(text('.crypto')).toContain('−$2,000 (−66.7%)');
  });

  it('shows losses as well as gains for each asset', () => {
    respond([apple], [bitcoin]);

    expect(text('.gains')).toContain('AAPL');
    expect(text('.gains')).toContain('+$500');
    expect(text('.gains')).toContain('BTC');
    expect(text('.gains')).toContain('−$2,000');
  });

  it('splits stocks and crypto by money value', () => {
    respond([apple], [bitcoin]);

    expect(text('.split')).toContain('Stocks 60%');
    expect(text('.split')).toContain('Crypto 40%');
  });

  it('invites a new user to add an asset', () => {
    respond([], []);

    expect(page.querySelector('.empty a')!.getAttribute('href')).toBe('/portfolio');
    expect(page.querySelector('.total')).toBeNull();
  });

  it('offers a retry when loading fails', () => {
    spyOn(console, 'error');
    http.expectOne('/api/stock').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();
    // the other request is cancelled along with the failed one
    expect(http.expectOne('/api/crypto').cancelled).toBeTrue();

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    respond([apple], []);

    expect(page.querySelector('.error')).toBeNull();
    expect(text('.total')).toContain('$1,500');
  });

  const daysAgo = (days: number) => toIsoDate(new Date(new Date().setDate(new Date().getDate() - days)));

  it('shows every amount in the main currency, and percentages as they are', () => {
    respond([apple], [bitcoin], {currency: 'HUF', usdRate: 300, rateDay: daysAgo(1), purchaseRates: {}});

    expect(text('.total')).toContain('Ft 750,000');
    expect(text('.total')).toContain('−Ft 450,000 (−37.5%)');
    expect(text('.gains')).toContain('+Ft 150,000');
    expect(text('.holdings')).toContain('Ft 30,000.00');
    expect(text('.holdings')).toContain('Ft 45,000.00');
    expect(page.textContent).not.toContain('$');
  });

  it('counts the exchange rate into every gain, also when it arrives later', () => {
    const bought = {...apple, quantity: 1, currentPrice: 110, purchaseDate: '2025-03-14'};
    http.expectOne('/api/watchlist').flush([{id: 1, type: 'STOCK', externalId: 'AAPL', name: 'Apple', symbol: 'AAPL',
      price: 110, priceDate: null, ytdPercent: null}]);
    respond([bought], [], {currency: 'HUF', usdRate: null, rateDay: null, purchaseRates: {'2025-03-14': null}});
    expect(text('.total')).toContain('+$10 (+10.0%)');

    page.querySelector<HTMLButtonElement>('app-watchlist .remove')!.click();
    http.expectOne({method: 'DELETE', url: '/api/watchlist/1'}).flush(null);
    http.expectOne('/api/watchlist').flush([]);
    respondCurrency(http, {currency: 'HUF', usdRate: 360, rateDay: daysAgo(1), purchaseRates: {'2025-03-14': 400}});
    fixture.detectChanges();

    for (const part of ['.total', '.stocks', '.groups', '.holdings']) {
      expect(text(part)).withContext(part).toContain('−Ft 400');
      expect(text(part)).withContext(part).toContain('−1.0%');
    }
    expect(text('.gains')).toContain('−Ft 400');
  });

  it('names the day of the exchange rate', () => {
    respond([apple], [], {currency: 'HUF', usdRate: 300, rateDay: daysAgo(3), purchaseRates: {}});

    expect(text('app-rate-note')).toContain('ECB rate of');
    expect(page.querySelector('app-rate-note .old')).toBeNull();
  });

  it('warns when the exchange rate is older than any weekend or holiday explains', () => {
    respond([apple], [], {currency: 'HUF', usdRate: 300, rateDay: daysAgo(8), purchaseRates: {}});

    expect(text('app-rate-note .old')).toContain('8 days old');
  });

  it('stays in dollars and says so while there is no exchange rate', () => {
    respond([apple], [], {currency: 'HUF', usdRate: null, rateDay: null, purchaseRates: {}});

    expect(text('.total')).toContain('$1,500');
    expect(text('app-rate-note .old')).toContain('US dollars');
  });

  it('converts what is already on the page when only the watchlist brings in the first exchange rate', () => {
    const watched = [{id: 1, type: 'STOCK', externalId: 'AAPL', name: 'Apple', symbol: 'AAPL', price: 150,
      priceDate: null, ytdPercent: null}];
    http.expectOne('/api/watchlist').flush(watched);
    respond([apple], [], {currency: 'HUF', usdRate: null, rateDay: null, purchaseRates: {}});
    expect(text('.total')).toContain('$1,500');

    page.querySelector<HTMLButtonElement>('app-watchlist .remove')!.click();
    http.expectOne({method: 'DELETE', url: '/api/watchlist/1'}).flush(null);
    http.expectOne('/api/watchlist').flush([]);
    respondCurrency(http, {currency: 'HUF', usdRate: 300, rateDay: daysAgo(1), purchaseRates: {}});
    fixture.detectChanges();

    expect(text('.total')).toContain('Ft 450,000');
    expect(text('.total')).toContain('+Ft 150,000');
  });

  it('needs no exchange rate for dollars', () => {
    respond([apple], []);

    expect(text('app-rate-note')).toBe('');
  });

  it('offers a retry when the main currency cannot be loaded', () => {
    spyOn(console, 'error');
    http.expectOne('/api/user/me/currency').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(page.querySelector('.error button')).not.toBeNull();
    expect(page.querySelector('.total')).toBeNull();
  });
});
