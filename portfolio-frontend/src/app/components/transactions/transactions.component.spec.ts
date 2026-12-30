import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { TransactionsComponent } from './transactions.component';

describe('TransactionsComponent', () => {
  let fixture: ComponentFixture<TransactionsComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false, available: 100, inPockets: null, pockets: [{id: 5, name: 'Holiday', shared: false}]};
  const ours = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Ours', joint: true, available: 1, inPockets: null, pockets: []};
  const coffee = {id: 10, day: '2026-12-02', kind: 'CARD', shop: 'Bean Cafe', amount: -900, fee: 0, currency: 'HUF', accountName: 'Everyday', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false};
  const rent = {id: 11, day: '2026-12-01', kind: 'TRANSFER', shop: null, amount: -500, fee: 2.5, currency: 'EUR', accountName: 'Ours', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false};

  const withdrawal = {...coffee, id: 12, kind: 'TRANSFER', shop: null, amount: 500, move: 'FROM_POCKET'};
  const added = {...withdrawal, id: 13, move: null, inPockets: true, pocket: 'Holiday', madeByOther: true};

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

  const click = (selector: string) => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  it('tells moves to and from pockets, and what someone else did, from other transfers', () => {
    respond([withdrawal, {...withdrawal, id: 14, move: 'TO_POCKET', pocket: 'Holiday'}, added, rent, {...added, id: 15, confirmed: true}]);

    expect(rows()[0]).toContain('Moved from a pocket');
    expect(rows()[0]).toContain('Pocket not named');
    expect(rows()[1]).toContain('Moved to a pocket');
    expect(rows()[1]).toContain('Pocket: Holiday');
    expect(rows()[1]).not.toContain('someone else');
    expect(rows()[2]).toContain('Probably made by someone else');
    expect(rows()[4]).toContain('Made by someone else');
    expect(rows()[3]).not.toContain('ocket');
    expect(page.querySelectorAll('.edit')).toHaveSize(4);
  });

  it('gives a pocket a name', () => {
    respond([withdrawal]);
    click('.edit');
    expect(page.querySelector<HTMLOptionElement>('datalist option')!.value).toBe('Holiday');
    expect(page.querySelector('.made-by-other')).toBeNull();

    page.querySelector<HTMLInputElement>('.pocket-name')!.value = ' Car   service ';
    click('.correction .primary');
    const request = http.expectOne({method: 'PUT', url: '/api/transactions/12/pocket'});
    expect(request.request.body).toEqual({name: 'Car service', madeByOther: false});
    request.flush(null);
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    fixture.detectChanges();

    expect(rows()[0]).toContain('Pocket: Car service');
    expect(page.querySelector('.correction')).toBeNull();
  });

  it('corrects who made a transaction, and keeps the form when that fails', () => {
    respond([added]);
    click('.edit');
    click('.made-by-other');
    click('.correction .primary');
    http.expectOne('/api/transactions/13/pocket').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();
    expect(page.querySelector('.correction [role="alert"]')!.textContent).toContain('could not be saved');

    click('.correction .primary');
    const request = http.expectOne('/api/transactions/13/pocket');
    expect(request.request.body).toEqual({name: 'Holiday', madeByOther: false});
    request.flush(null);
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    fixture.detectChanges();

    expect(rows()[0]).not.toContain('someone else');
  });

  it('keeps a saved correction when the pockets cannot be loaded again', () => {
    const logged = spyOn(console, 'error');
    respond([withdrawal]);
    click('.edit');
    page.querySelector<HTMLInputElement>('.pocket-name')!.value = 'Car';
    click('.correction .primary');
    http.expectOne('/api/transactions/12/pocket').flush(null);
    http.expectOne('/api/bank-accounts').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(rows()[0]).toContain('Pocket: Car');
    expect(logged).toHaveBeenCalled();
  });

  it('names cash, fees and interest', () => {
    respond([{...rent, id: 1, kind: 'CASH'}, {...rent, id: 2, kind: 'FEE'}, {...rent, id: 3, kind: 'INTEREST'}]);

    expect(Array.from(page.querySelectorAll('.transaction .who b'), name => name.textContent)).toEqual(['Cash', 'Bank fee', 'Interest']);
  });
});
