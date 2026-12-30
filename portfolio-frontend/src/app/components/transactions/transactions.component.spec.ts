import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { TransactionsComponent } from './transactions.component';

describe('TransactionsComponent', () => {
  let fixture: ComponentFixture<TransactionsComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false};
  const ours = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Ours', joint: true};
  const coffee = {id: 10, day: '2026-12-02', kind: 'CARD', shop: 'Bean Cafe', amount: -900, fee: 0, currency: 'HUF', accountName: 'Everyday'};
  const rent = {id: 11, day: '2026-12-01', kind: 'TRANSFER', shop: null, amount: -500, fee: 2.5, currency: 'EUR', accountName: 'Ours'};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TransactionsComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(TransactionsComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function respond(transactions: object[], more = false) {
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    http.expectOne('/api/transactions?page=0').flush({transactions, more});
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll('.transaction'), row => row.textContent!.replace(/\s+/g, ' ').trim());

  it('lists each transaction in the currency of its account, without a name for transfers', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond([coffee, rent]);

    expect(rows()[0]).toContain('Bean Cafe');
    expect(rows()[0]).toContain('-Ft 900.00');
    expect(rows()[0]).not.toContain('Fee');
    expect(rows()[1]).toContain('Transfer');
    expect(rows()[1]).toContain('-€500.00');
    expect(rows()[1]).toContain('Fee €2.50');
    expect(rows()[1]).toContain('Dec 1, 2026 · Ours');
  });

  it('can show one account', () => {
    respond([coffee, rent]);

    const select = page.querySelector('select')!;
    select.value = '2';
    select.dispatchEvent(new Event('change'));
    http.expectOne('/api/transactions?page=0&account=2').flush({transactions: [rent], more: false});
    fixture.detectChanges();

    expect(rows()).toHaveSize(1);
  });

  it('adds the next page on request', () => {
    respond([coffee], true);

    page.querySelector<HTMLButtonElement>('.more')!.click();
    http.expectOne('/api/transactions?page=1').flush({transactions: [rent], more: false});
    fixture.detectChanges();

    expect(rows()).toHaveSize(2);
    expect(page.querySelector('.more')).toBeNull();
  });

  it('keeps the list when the next page fails', () => {
    spyOn(console, 'error');
    respond([coffee], true);

    page.querySelector<HTMLButtonElement>('.more')!.click();
    http.expectOne('/api/transactions?page=1').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(rows()).toHaveSize(1);
    expect(page.querySelector('[role="alert"]')).not.toBeNull();
    expect(page.querySelector('.more')).not.toBeNull();
  });

  it('tells a new user how to begin', () => {
    respond([]);

    expect(page.querySelector('.empty')!.textContent).toContain('Upload');
    expect(page.querySelector('a[href="/transactions/upload"]')).not.toBeNull();
  });

  it('offers a retry when loading fails', () => {
    spyOn(console, 'error');
    http.expectOne('/api/transactions?page=0').flush('', {status: 500, statusText: 'Server Error'});
    expect(http.expectOne('/api/bank-accounts').cancelled).toBeTrue();
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    respond([coffee]);

    expect(rows()).toHaveSize(1);
  });
});
