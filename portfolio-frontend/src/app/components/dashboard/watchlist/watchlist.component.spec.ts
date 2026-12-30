import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';

import { WatchlistComponent } from './watchlist.component';
import { toIsoDate } from '../../services/dates';
import { DOLLARS, respondCurrency } from '../../../core/services/currency.testing';
import { MainCurrency } from '../../../core/services/currency.service';

describe('WatchlistComponent', () => {
  let fixture: ComponentFixture<WatchlistComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const bitcoin = {id: 1, type: 'CRYPTOCURRENCY', externalId: 'bitcoin', name: 'Bitcoin', symbol: 'btc',
    price: 48500, priceDate: toIsoDate(new Date()), ytdPercent: -44.6};
  const apple = {id: 2, type: 'STOCK', externalId: 'AAPL', name: 'Apple', symbol: 'AAPL',
    price: 200, priceDate: '2025-03-14', ytdPercent: 8.64};
  const unknown = {id: 3, type: 'STOCK', externalId: 'NEW', name: 'Newco', symbol: 'NEW',
    price: null, priceDate: null, ytdPercent: null};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [WatchlistComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();
    fixture = TestBed.createComponent(WatchlistComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  function respond(items: object[] = [bitcoin, apple, unknown], currency: MainCurrency = DOLLARS) {
    respondCurrency(http, currency);
    http.expectOne('/api/watchlist').flush(items);
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll('.watched'), row => row.textContent!.replace(/\s+/g, ' ').trim());

  function click(selector: string) {
    page.querySelector<HTMLButtonElement>(selector)!.click();
    fixture.detectChanges();
  }

  it('shows each asset with its price and year-to-date change', () => {
    respond();

    expect(rows()[0]).toContain('BTC');
    expect(rows()[0]).toContain('$48,500.00');
    expect(rows()[0]).toContain('YTD −44.6%');
    expect(rows()[1]).toContain('YTD +8.6%');
  });

  it('shows prices in the main currency without digits that only come from converting', () => {
    const cheap = {...bitcoin, id: 4, price: 0.00001};
    const small = {...bitcoin, id: 5, price: 0.0036};
    respond([{...bitcoin, price: 100.01}, cheap, unknown, small], {currency: 'HUF', usdRate: 342.6655, rateDay: '2026-12-29', purchaseRates: {}});

    expect(rows()[0].replace(/\s/g, ' ')).toContain('Ft 34,269.98');
    expect(rows()[1].replace(/\s/g, ' ')).toContain('Ft 0.003427');
    expect(rows()[2]).toContain('Price not available');
    expect(rows()[3].replace(/\s/g, ' ')).toContain('Ft 1.234YTD');
  });

  it('dates an old price and admits to a missing one', () => {
    respond();

    expect(rows()[0]).not.toContain('as of');
    expect(rows()[1]).toContain('as of Mar 14');
    expect(rows()[2]).toContain('Price not available');
    expect(rows()[2]).not.toContain('YTD');
  });

  it('removes an asset and reloads', () => {
    respond();

    click('.remove');
    http.expectOne({method: 'DELETE', url: '/api/watchlist/1'}).flush(null);
    respond([apple]);

    expect(rows()).toHaveSize(1);
  });

  it('says so when removing fails', () => {
    spyOn(console, 'error');
    respond();

    click('.remove');
    http.expectOne('/api/watchlist/1').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')!.textContent).toContain('Bitcoin could not be removed');
    expect(rows()).toHaveSize(3);
  });

  it('reloads after something was added', () => {
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({afterClosed: () => of(true)} as MatDialogRef<unknown>);
    respond([]);
    expect(page.textContent).toContain('Nothing watched yet');

    click('.watch');
    respond([bitcoin]);

    expect(rows()).toHaveSize(1);
  });

  it('offers a retry when loading fails', () => {
    spyOn(console, 'error');
    http.expectOne('/api/watchlist').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    click('.retry');
    respond([bitcoin]);

    expect(rows()).toHaveSize(1);
  });
});
