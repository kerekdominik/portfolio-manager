import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';

import { PortfolioComponent } from './portfolio.component';
import { DOLLARS, respondCurrency } from '../../core/services/currency.testing';
import { MainCurrency } from '../../core/services/currency.service';
import { StockDialogComponent } from './stock-table/stock-dialog/stock-dialog.component';
import { SoldOrMistakeData } from './sold-or-mistake/sold-or-mistake-data';
import { SoldOrMistakeComponent } from './sold-or-mistake/sold-or-mistake.component';

describe('PortfolioComponent', () => {
  let fixture: ComponentFixture<PortfolioComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;
  let open: jasmine.Spy;

  const apple = {id: 1, name: 'Apple', symbol: 'AAPL', quantity: 10, price: 100, currentPrice: 150,
    purchaseDate: '2025-03-14', groupName: 'Tech'};
  const moreApple = {...apple, id: 2, quantity: 5, price: 200, purchaseDate: '2026-01-20'};
  const bitcoin = {id: 3, coinId: 'bitcoin', name: 'Bitcoin', symbol: 'btc', quantity: 1, price: 3000,
    currentPrice: 4000, purchaseDate: '2025-02-05'};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PortfolioComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), provideNoopAnimations()]
    }).compileComponents();
    open = spyOn(TestBed.inject(MatDialog), 'open');
    answer(undefined);
    fixture = TestBed.createComponent(PortfolioComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  /** What the next dialogs are closed with. */
  function answer(result: unknown) {
    open.and.returnValue({afterClosed: () => of(result)} as MatDialogRef<unknown>);
  }

  function respond(stocks: object[] = [apple, moreApple], cryptos: object[] = [bitcoin],
                   currency: MainCurrency = DOLLARS) {
    respondCurrency(http, currency);
    http.expectOne('/api/stock').flush(stocks);
    http.expectOne('/api/crypto').flush(cryptos);
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll<HTMLButtonElement>('.asset-row'));
  const names = () => rows().map(row => row.querySelector('.name')!.textContent!.trim());

  function click(selector: string) {
    page.querySelector<HTMLButtonElement>(selector)!.click();
    fixture.detectChanges();
  }

  it('lists one row per asset, largest value first', () => {
    respond();

    expect(names()).toEqual(['Bitcoin', 'Apple']);
    expect(rows()[1].textContent).toContain('$2,250');
  });

  it('can show only coins or only stocks', () => {
    respond();

    click('.filter-crypto');
    expect(names()).toEqual(['Bitcoin']);
    click('.filter-stock');
    expect(names()).toEqual(['Apple']);
  });

  it('opens a row to show each purchase', () => {
    respond();
    expect(page.querySelector('.purchase')).toBeNull();

    rows()[1].click();
    fixture.detectChanges();

    expect(rows()[1].getAttribute('aria-expanded')).toBe('true');
    const purchases = Array.from(page.querySelectorAll('.purchase'), p => p.textContent!.replace(/\s+/g, ' '));
    expect(purchases).toHaveSize(2);
    expect(purchases[0]).toContain('Mar 14, 2025');
    expect(purchases[0]).toContain('10 at $100.00');
  });

  it('edits the chosen purchase in the existing form', () => {
    respond();
    rows()[1].click();
    fixture.detectChanges();

    click('.purchase .edit');

    expect(open).toHaveBeenCalledWith(StockDialogComponent,
      jasmine.objectContaining({data: jasmine.objectContaining({element: jasmine.objectContaining({id: 1})})}));
  });

  it('shows the main currency but edits the price in dollars, as it is stored', () => {
    respond([apple], [], {currency: 'HUF', usdRate: 300, rateDay: '2026-12-29', purchaseRates: {}});
    rows()[0].click();
    fixture.detectChanges();

    expect(rows()[0].textContent!.replace(/\s+/g, ' ')).toContain('Ft 450,000');
    expect(page.querySelector('.purchase')!.textContent!.replace(/\s+/g, ' ')).toContain('10 at Ft 30,000.00');
    expect(page.querySelector('app-rate-note')!.textContent).toContain('ECB rate of Dec 29');

    click('.purchase .edit');

    expect(open.calls.mostRecent().args[1].data.element).toEqual(jasmine.objectContaining({id: 1, price: 100}));
  });

  it('counts the exchange rate into the gain and shows the gain in dollars in an opened row', () => {
    respond([{...apple, quantity: 1, currentPrice: 110}], [],
      {currency: 'HUF', usdRate: 360, rateDay: '2026-12-29', purchaseRates: {'2025-03-14': 400}});
    const written = () => page.textContent!.replace(/\s+/g, ' ');

    expect(written()).toContain('−Ft 400 (−1.0%)');
    expect(written()).toContain('Avg. priceFt 40,000.00');
    expect(written()).not.toContain('US dollars');

    click('.asset-row');

    expect(written()).toContain('1 at Ft 40,000.00');
    expect(page.querySelector('.in-dollars')!.textContent).toContain('+$10 (+10.0%)');
  });

  it('does not repeat the gain when dollars are the main currency', () => {
    respond();
    click('.asset-row');

    expect(page.querySelector('.in-dollars')).toBeNull();
  });

  it('says so when a purchase day has no exchange rate', () => {
    respond([apple], [], {currency: 'HUF', usdRate: 360, rateDay: '2026-12-29', purchaseRates: {'2025-03-14': null}});

    expect(page.querySelector('app-rate-note')!.textContent).toContain('no exchange rate for the day');
  });

  /** Presses delete at the first purchase; the question is loaded only then. */
  async function pressDelete(row: number): Promise<SoldOrMistakeData> {
    rows()[row].click();
    fixture.detectChanges();
    click('.purchase .delete');
    await import('./sold-or-mistake/sold-or-mistake.component');
    await new Promise(resolve => setTimeout(resolve));
    expect(open).toHaveBeenCalledOnceWith(SoldOrMistakeComponent, jasmine.anything());
    return open.calls.mostRecent().args[1].data;
  }

  it('asks whether a deleted purchase was sold or a mistake, and keeps it when that is cancelled', async () => {
    respond();
    answer(undefined);

    const {lot, removed} = await pressDelete(1);

    expect([lot.symbol, lot.quantity, lot.purchaseDate, removed]).toEqual(['AAPL', 10, '2025-03-14', 10]);
    http.expectNone('/api/stock/1');
    http.expectNone('/api/stock');
  });

  it('sends the answer with the deletion and reloads', async () => {
    respond();
    answer(true);

    const {save} = await pressDelete(1);
    respond([moreApple], [bitcoin]);
    expect(page.querySelectorAll('.purchase')).toHaveSize(1);

    const change = {reason: 'MISTAKE' as const, previousQuantity: 10};
    save(change).subscribe();
    expect(http.expectOne({method: 'DELETE', url: '/api/stock/1'}).request.body).toEqual(change);
  });

  it('deletes a coin in the same way', async () => {
    respond();
    answer(undefined);
    const change = {reason: 'SOLD' as const, previousQuantity: 1, date: '2026-01-05', price: 4000};

    (await pressDelete(0)).save(change).subscribe();

    expect(http.expectOne({method: 'DELETE', url: '/api/crypto/3'}).request.body).toEqual(change);
  });

  it('says so when the question cannot be opened', async () => {
    spyOn(console, 'error');
    respond();
    open.and.throwError('not loaded');

    await pressDelete(0);
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')!.textContent).toContain('could not be deleted');
  });

  it('offers a retry when loading fails', () => {
    spyOn(console, 'error');
    http.expectOne('/api/stock').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();
    expect(http.expectOne('/api/crypto').cancelled).toBeTrue();

    click('.error button');
    respond();

    expect(names()).toHaveSize(2);
  });

  it('tells a new user how to begin', () => {
    respond([], []);

    expect(page.querySelector('.empty')!.textContent).toContain('Add');
  });
});
