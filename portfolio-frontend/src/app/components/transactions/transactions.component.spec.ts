import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, ActivatedRouteSnapshot, convertToParamMap, provideRouter } from '@angular/router';
import { Transaction } from '../services/statement.service';
import { TransactionsComponent } from './transactions.component';

describe('TransactionsComponent', () => {
  let fixture: ComponentFixture<TransactionsComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false, available: 100, inPockets: null, pockets: [{id: 5, name: 'Holiday', shared: false}]};
  const ours = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Ours', joint: true, available: 1, inPockets: null, pockets: []};
  const groceries = {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 0};
  const pets = {id: 22, name: 'Pets', standard: null, type: 'SPENDING', fixed: false, transactions: 0};
  const investing = {id: 23, name: null, standard: 'INVESTING', type: 'INVESTING', fixed: false, transactions: 0};
  const coffee = {id: 10, day: '2026-12-02', startedAt: '2026-12-02T08:14:00', balanceAfter: null as number | null, kind: 'CARD', shop: 'Bean Cafe', partner: null as string | null, amount: -900, fee: 0, currency: 'HUF', accountName: 'Everyday', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false, categoryId: null as number | null, rememberedBy: 'SHOP' as string | null, decideEachTime: false, investedIn: null as string | null,
    pair: null as object | null, missingSide: null as string | null};
  const rent = {id: 11, day: '2026-12-01', startedAt: '2026-11-30T21:05:00', balanceAfter: 40, kind: 'TRANSFER', shop: null, partner: null as string | null, amount: -500, fee: 2.5, currency: 'EUR', accountName: 'Ours', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false, categoryId: null as number | null, rememberedBy: 'SHOP' as string | null, investedIn: null as string | null,
    pair: null as object | null, missingSide: null as string | null};

  const withdrawal = {...coffee, id: 12, kind: 'TRANSFER', shop: null, partner: null as string | null, amount: 500, move: 'FROM_POCKET'};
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
    http.expectOne('/api/categories').flush([groceries, pets, investing]);
    http.expectOne('/api/transactions?page=0').flush({transactions, more});
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll('.transaction'), row => row.textContent!.replace(/\s+/g, ' ').trim());

  it('lists each transaction in the currency of its account', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond([coffee, rent]);

    expect(rows()[0]).toContain('Bean Cafe');
    expect(rows()[0]).toContain('-Ft 900.00');
    expect(rows()[0]).not.toContain('Fee');
    expect(rows()[1]).toContain('Transfer');
    expect(rows()[1]).toContain('-€500.00');
    expect(rows()[1]).toContain('Fee €2.50');
    expect(rows()[1]).toContain('Dec 1, 2026 · Ours');
    expect(rows()[0]).toContain('Card payment · At 8:14 AM');
    expect(rows()[1]).toContain('Made Nov 30, 2026, 9:05 PM · Fee €2.50 · Balance after €40.00');
  });

  it('opens with the part of the list that a link asks for', () => {
    respond([coffee, rent]);
    TestBed.inject(ActivatedRoute).snapshot = {queryParamMap: convertToParamMap({account: '2', withoutCategory: 'true'})} as ActivatedRouteSnapshot;

    fixture.componentInstance.ngOnInit();
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    http.expectOne('/api/categories').flush([groceries]);
    http.expectOne('/api/transactions?page=0&account=2&withoutCategory=true').flush({transactions: [rent], more: false});
    fixture.detectChanges();

    expect(page.querySelector<HTMLInputElement>('.without-category')!.checked).toBeTrue();
    expect(page.querySelector('select')!.value).toBe('2');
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
    expect(http.expectOne('/api/categories').cancelled).toBeTrue();
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    respond([coffee]);

    expect(rows()).toHaveSize(1);
  });

  const text = (selector: string) => page.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();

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

  function correctFirst(category: string) {
    click('.edit-category');
    const select = page.querySelector<HTMLSelectElement>('.category-form select')!;
    select.value = category;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it('corrects the category of all of the same shop', () => {
    respond([coffee, {...coffee, id: 14, categoryId: 21}, rent, withdrawal]);
    expect(rows()[0]).toContain('No category');
    expect(rows()[1]).toContain('Groceries');
    expect(rows()[3]).not.toContain('No category');

    correctFirst('22');
    expect(page.querySelector('.category-form')!.textContent).toContain('Also for all others of this shop, past and future');
    expect(page.querySelector<HTMLInputElement>('.all-same')!.checked).toBeTrue();
    click('.category-form .primary');
    const request = http.expectOne('/api/transactions/10/category');
    expect(request.request.body).toEqual({categoryId: 22, all: true, investedIn: null});
    request.flush({changed: [10, 14]});
    fixture.detectChanges();

    expect(rows()[0]).toContain('Pets');
    expect(page.querySelector('.category app-category-label')!.textContent).toBe('Pets');
    expect(rows()[1]).toContain('Pets');
    expect(rows()[2]).toContain('No category');
    expect(page.querySelector('.category-form')).toBeNull();
  });

  it('says when a category could not be saved, and does not offer others where there are none', () => {
    respond([{...coffee, rememberedBy: null}]);
    click('.edit-category');
    expect(page.querySelector('.all-same')).toBeNull();
    expect(page.querySelector<HTMLButtonElement>('.category-form .primary')!.disabled).toBeTrue();
    click('.category-form button[type=button]');

    correctFirst('22');
    click('.category-form .primary');
    http.expectOne('/api/transactions/10/category').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    expect(page.querySelector('[role=alert]')!.textContent).toContain('could not be saved');
  });

  it('can list only those that need a category, and starts over after each correction', () => {
    respond([coffee, rent]);
    click('.without-category');
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [coffee], more: true});
    fixture.detectChanges();
    expect(rows()).toHaveSize(1);

    correctFirst('21');
    click('.category-form .primary');
    http.expectOne('/api/transactions/10/category').flush({changed: [10]});
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [], more: false});
    fixture.detectChanges();
    expect(page.querySelector('.empty')!.textContent).toContain('No transaction fits your choices.');
  });

  it('shows both sides of transfers between own accounts, and lets the user undo one', () => {
    const pair = (type: string, accountName: string) => ({type, accountName, day: '2026-12-05', transactionId: 99, row: null});
    respond([
      {...rent, id: 20, pair: pair('OWN_TRANSFER', 'Salary')},
      {...rent, id: 21, amount: 500, pair: pair('JOINT_ACCOUNT', 'Ours')},
      {...rent, id: 22, amount: 500, pair: pair('CONTRIBUTION', 'Everyday')},
      {...rent, id: 23, missingSide: 'OUTSIDE'},
      {...rent, id: 24, missingSide: 'NOT_UPLOADED'},
      {...rent, id: 25, categoryId: 23}
    ]);
    expect(rows()[0]).toContain('Own transfer to Salary');
    expect(rows()[0]).not.toContain('No category');
    expect(rows()[1]).toContain('Back from the joint account Ours');
    expect(rows()[2]).toContain('Paid in by you from Everyday');
    expect(rows()[3]).toContain('Moved out of tracking');
    expect(rows()[4]).toContain('not uploaded yet');
    expect(rows()[5]).toContain('Investing · Where did it go?');
    expect(page.querySelectorAll('.undo-pair')).toHaveSize(3);

    click('.undo-pair');
    const request = http.expectOne('/api/transactions/20/pair');
    expect(request.request.method).toBe('DELETE');
    request.flush(null);
    http.expectOne('/api/transactions?page=0').flush({transactions: [rent], more: false});
    fixture.detectChanges();
    expect(rows()[0]).toContain('No category');
  });

  it('says when a transfer could not be undone', () => {
    respond([{...rent, pair: {type: 'OWN_TRANSFER', accountName: 'Salary', day: '2026-12-05', transactionId: 99, row: null}}]);
    click('.undo-pair');
    http.expectOne(request => request.url.endsWith('/pair')).flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    expect(page.querySelector('[role=alert]')!.textContent).toContain('could not be saved');
  });

  it('asks where an investment went', () => {
    respond([coffee]);
    correctFirst('23');
    expect(page.querySelector<HTMLButtonElement>('.category-form .primary')!.disabled).toBeTrue();
    const place = page.querySelector<HTMLSelectElement>('.category-form .invested-in')!;
    place.value = 'MANUAL';
    place.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    click('.category-form .primary');
    const request = http.expectOne('/api/transactions/10/category');
    expect(request.request.body).toEqual({categoryId: 23, all: true, investedIn: 'MANUAL'});
    request.flush({changed: [10]});
    fixture.detectChanges();
    expect(rows()[0]).toContain('Investing · Manual');
  });

  it('offers the category for all only for the first one of a shop', () => {
    const ticked = (transaction: object) => {
      fixture.componentInstance.transactions = [transaction as Transaction];
      fixture.detectChanges();
      page.querySelector<HTMLElement>('.edit-category')!.click();
      fixture.detectChanges();
      const checked = page.querySelector<HTMLInputElement>('.all-same')!.checked;
      fixture.componentInstance.categorised = null;
      return checked;
    };
    respond([coffee]);

    expect(ticked(coffee)).toBeTrue();
    expect(ticked({...coffee, categoryId: 21})).toBeFalse();
    expect(ticked({...coffee, decideEachTime: true})).toBeFalse();
    expect(ticked({...coffee, rememberedBy: 'PARTNER_SENT'})).toBeFalse();
  });

  it('shows the short name of a partner', () => {
    respond([{...rent, partner: 'O*** Zs***'}]);
    expect(rows()[0]).toContain('O*** Zs***');
    expect(rows()[0]).toContain('Transfer · Made');
  });

  const paidIn = {...rent, id: 20, amount: 300, contribution: 'BY_OTHERS'};

  it('says who paid money into the joint account and lets the user mark it as theirs', () => {
    respond([paidIn, {...paidIn, id: 21, contribution: 'BY_USER'}, {...paidIn, id: 22, categoryId: 21, contribution: 'NONE'}, rent]);
    expect(rows()[0]).toContain('Paid in by others');
    expect(rows()[0]).not.toContain('No category');
    expect(rows()[1]).toContain('Paid in by you');
    expect(rows()[2]).toContain('Groceries');
    const buttons = Array.from(page.querySelectorAll('.transaction'), row => Array.from(row.querySelectorAll('.mark'), button => button.textContent!.trim()));
    expect(buttons).toEqual([['I paid this in'], ['Someone else paid this in'], ['I paid this in', 'Someone else paid this in'], []]);
    // its category does not count
    expect(page.querySelectorAll('.edit-category')).toHaveSize(3);

    click('.mark');
    const request = http.expectOne('/api/transactions/20/contribution');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({byUser: true});
    expect(page.querySelector<HTMLButtonElement>('.mark')!.disabled).toBeTrue();
    request.flush({...paidIn, contribution: 'BY_USER'});
    fixture.detectChanges();
    expect(rows()[0]).toContain('Paid in by you');

    click('.mark');
    const back = http.expectOne('/api/transactions/20/contribution');
    expect(back.request.body).toEqual({byUser: false});
    back.flush(paidIn);
    fixture.detectChanges();
    expect(rows()[0]).toContain('Paid in by others');
  });

  it('makes a payment with a category a contribution of others again', () => {
    const income = {...paidIn, categoryId: 21, contribution: 'NONE'};
    respond([income]);
    click('.mark.others');
    const request = http.expectOne('/api/transactions/20/contribution');
    expect(request.request.body).toEqual({byUser: false});
    request.flush({...paidIn, categoryId: null});
    fixture.detectChanges();

    expect(rows()[0]).toContain('Paid in by others');
    expect(rows()[0]).not.toContain('Groceries');
  });

  it('keeps the payment as it was if the mark cannot be saved', () => {
    respond([rent, paidIn]);
    click('.mark');
    http.expectOne('/api/transactions/20/contribution').flush(null, {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(rows()[1]).toContain('Paid in by others');
    expect(page.querySelectorAll('.transaction')[1].querySelector('[role="alert"]')!.textContent).toContain('could not be saved');
    expect(page.querySelector<HTMLButtonElement>('.mark')!.disabled).toBeFalse();
  });

  it('asks the server again who paid money in after its category was changed', () => {
    respond([paidIn]);
    click('.edit-category');
    const select = page.querySelector<HTMLSelectElement>('.category-form select')!;
    select.value = '21';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    click('.category-form .primary');
    http.expectOne('/api/transactions/20/category').flush({changed: [20]});
    http.expectOne('/api/transactions?page=0').flush({transactions: [{...paidIn, categoryId: 21, contribution: 'NONE'}], more: false});
    fixture.detectChanges();

    expect(rows()[0]).toContain('Groceries');
  });

  it('excludes a transaction from the figures and includes it again', () => {
    respond([{...coffee, categoryId: 21}, rent]);
    expect(text('.exclude')).toBe('Exclude');
    expect(page.querySelector('.exclude')!.getAttribute('aria-label')).toBe('Exclude the transaction of Dec 2, 2026 from the figures');
    expect(page.querySelector('.excluded')).toBeNull();

    click('.exclude');
    const request = http.expectOne('/api/transactions/10/excluded');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({excluded: true});
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeTrue();
    request.flush({...coffee, categoryId: 21, excluded: true});
    fixture.detectChanges();

    expect(rows()[0]).toContain('Excluded from the figures');
    expect(rows()[0]).toContain('Groceries');
    expect(page.querySelectorAll('small.excluded')).toHaveSize(1);
    expect(page.querySelectorAll('.numbers.excluded')).toHaveSize(1);
    expect(text('.exclude')).toBe('Include');

    click('.exclude');
    const back = http.expectOne('/api/transactions/10/excluded');
    expect(back.request.body).toEqual({excluded: false});
    back.flush({...coffee, categoryId: 21});
    fixture.detectChanges();
    expect(page.querySelector('.excluded')).toBeNull();
  });

  it('needs no category for an excluded transaction, and offers to exclude own transfers too', () => {
    respond([{...coffee, excluded: true}, {...rent, pair: {type: 'OWN_TRANSFER', accountName: 'Salary', day: '2026-12-05', transactionId: 99, row: null}}, withdrawal]);

    expect(page.querySelector('.needs-category')).toBeNull();
    expect(rows()[0]).toContain('No category');
    expect(page.querySelectorAll('.exclude')).toHaveSize(3);
  });

  it('says at the transaction that it could not be excluded', () => {
    respond([rent, coffee]);
    page.querySelectorAll<HTMLButtonElement>('.exclude')[1].click();
    http.expectOne('/api/transactions/10/excluded').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();

    expect(page.querySelectorAll('.transaction')[1].querySelector('[role=alert]')!.textContent).toContain('could not be saved');
    expect(page.querySelectorAll('[role=alert]')).toHaveSize(1);
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeFalse();
  });

  it('can list only the excluded ones, also from a link, and starts over when one is included again', () => {
    respond([coffee, rent]);
    TestBed.inject(ActivatedRoute).snapshot = {queryParamMap: convertToParamMap({excluded: 'true'})} as ActivatedRouteSnapshot;
    fixture.componentInstance.ngOnInit();
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    http.expectOne('/api/categories').flush([groceries]);
    http.expectOne('/api/transactions?page=0&excluded=true').flush({transactions: [{...coffee, excluded: true}], more: false});
    fixture.detectChanges();
    expect(page.querySelector<HTMLInputElement>('.only-excluded')!.checked).toBeTrue();

    click('.exclude');
    http.expectOne('/api/transactions/10/excluded').flush(coffee);
    http.expectOne('/api/transactions?page=0&excluded=true').flush({transactions: [], more: false});
    fixture.detectChanges();
    expect(text('.empty')).toBe('No transaction fits your choices.');

    click('.only-excluded');
    http.expectOne('/api/transactions?page=0').flush({transactions: [coffee], more: false});
    fixture.detectChanges();
    expect(rows()).toHaveSize(1);
  });

  it('starts over after excluding one of those that need a category', () => {
    respond([coffee, rent]);
    click('.without-category');
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [coffee], more: false});
    fixture.detectChanges();

    click('.exclude');
    http.expectOne('/api/transactions/10/excluded').flush({...coffee, excluded: true});
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [], more: false});
    fixture.detectChanges();

    expect(text('.empty')).toBe('No transaction fits your choices.');
  });

  it('closes an open form when a transaction is excluded, and takes an old error away with the next action', () => {
    respond([{...coffee, contribution: 'BY_OTHERS'}, {...rent, pair: {type: 'OWN_TRANSFER', accountName: 'Salary', day: '2026-12-05', transactionId: 99, row: null}}, withdrawal]);
    const failToExclude = () => {
      click('.exclude');
      http.expectOne('/api/transactions/10/excluded').flush(null, {status: 500, statusText: 'x'});
      fixture.detectChanges();
      expect(page.querySelectorAll('[role=alert]')).toHaveSize(1);
      expect(page.querySelector('form')).toBeNull();
    };
    click('.edit-category');
    expect(page.querySelector('.category-form')).not.toBeNull();
    failToExclude();
    expect(page.querySelector('.category-form')).toBeNull();

    for (const action of ['.edit-category', '.edit', '.mark', '.undo-pair']) {
      click(action);
      expect(page.querySelector('[role=alert]')).withContext(action).toBeNull();
      http.match(request => request.method !== 'GET').forEach(request => request.flush(null, {status: 500, statusText: 'x'}));
      fixture.detectChanges();
      failToExclude();
    }
  });

  it('fits a phone of 360 px with an excluded transaction', () => {
    page.style.cssText = 'display: block; width: 360px';
    respond([{...coffee, shop: 'S'.repeat(100), amount: -12345678.55, excluded: true}]);

    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });
});
