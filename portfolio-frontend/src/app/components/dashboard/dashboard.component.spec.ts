import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { DashboardComponent } from './dashboard.component';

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

  function respond(stocks: object[], cryptos: object[]) {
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
});
