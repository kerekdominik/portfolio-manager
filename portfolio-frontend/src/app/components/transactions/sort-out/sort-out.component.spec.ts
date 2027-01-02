import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, ActivatedRouteSnapshot, convertToParamMap, provideRouter } from '@angular/router';
import { setLanguage } from '../../../core/i18n/i18n';
import { SortOutComponent } from './sort-out.component';

describe('SortOutComponent', () => {
  let fixture: ComponentFixture<SortOutComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const LAST_YEAR = '/api/uncategorised?from=2025-12-20';
  const groceries = {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const investing = {id: 23, name: null, standard: 'INVESTING', type: 'INVESTING', fixed: false, transactions: 0, parentId: null};
  const transport = {id: 24, name: null, standard: 'TRANSPORT', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const tickets = {id: 25, name: 'Tickets', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: 24};
  const everyday = {id: 1, name: 'Everyday', currency: 'HUF'};
  const one = (id: number, amount: number) => ({id, day: '2026-12-02', startedAt: '2026-12-02T08:14:00', balanceAfter: null as number | null, fee: 0, pocket: null as string | null, amount, currency: 'HUF', accountName: 'Everyday'});
  const cafe = {
    transactionId: 10, rememberedBy: 'SHOP', shop: 'Bean Cafe', partner: null, kind: 'CARD', lastDay: '2026-12-02', converted: -1000 as number | null,
    totals: [{currency: 'EUR', amount: -2}, {currency: 'HUF', amount: -200}], transactions: [one(10, -900), one(9, -100)], suggestedCategoryId: null as number | null
  };
  const lidl = {...cafe, transactionId: 20, shop: 'LIDL 0123', transactions: [one(20, -700)], suggestedCategoryId: 21};
  const mol = {...cafe, transactionId: 30, shop: 'MOL 7', transactions: [one(30, -800)], suggestedCategoryId: 24};
  const person = {
    transactionId: 8, rememberedBy: 'PARTNER_SENT', shop: null, partner: null as string | null, kind: 'TRANSFER', lastDay: '2026-12-01', converted: -5000,
    totals: [{currency: 'HUF', amount: -5000}], transactions: [one(8, -5000)], suggestedCategoryId: null as number | null
  };
  const fees = {...person, transactionId: 7, rememberedBy: 'KIND', kind: 'FEE', converted: null, transactions: [one(7, -5)]};
  const before = {transactionIds: [10], remembered: []};

  beforeEach(async () => {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date(2026, 11, 20));
    await TestBed.configureTestingModule({
      imports: [SortOutComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    setLanguage('en');
    jasmine.clock().uninstall();
    http.verify();
  });

  function open(lines: object[], {others = 0, params = {}, url = LAST_YEAR} = {}) {
    TestBed.inject(ActivatedRoute).snapshot = {queryParamMap: convertToParamMap(params)} as ActivatedRouteSnapshot;
    fixture = TestBed.createComponent(SortOutComponent);
    page = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/categories').flush([groceries, investing, transport, tickets]);
    http.expectOne('/api/bank-accounts').flush([everyday]);
    list(lines, url, others);
  }

  function list(lines: object[], url = LAST_YEAR, others = 0) {
    http.expectOne(url).flush({lines, others});
    fixture.detectChanges();
  }

  const text = (selector: string) => page.querySelector(selector)?.textContent!.replace(/\s+/g, ' ').trim();
  const names = () => Array.from(page.querySelectorAll('.line > .who b'), name => name.textContent);
  const press = (selector: string) => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  function choose(selector: string, value: string) {
    const select = page.querySelector<HTMLSelectElement>(selector)!;
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function saved(body: object, answer: object = before) {
    const request = http.expectOne('/api/uncategorised');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(body);
    request.flush(answer);
  }

  it('says a subcategory with its category', () => {
    open([cafe]);
    expect(Array.from(page.querySelectorAll('.line option'), option => option.textContent)).toContain('Transport › Tickets');
    choose('.line select', '25');
    saved({transactionIds: [10], categoryId: 25, investedIn: null, onlyThese: false});
    list([]);
    expect(text('.undo-bar')).toContain('Bean Cafe: Transport › Tickets');
  });

  it('shows the last 12 months, and everything on request', () => {
    open([cafe, person, fees], {others: 2});

    expect(names()).toEqual(['Bean Cafe', 'Sent to a person or company', 'Bank fee']);
    expect(text('.line .who')).toContain('2 transactions · Dec 2, 2026');
    expect(text('.line .totals')).toBe('-€2.00 · -Ft 200.00');
    expect(text('.scope')).toContain('Since Dec 20, 2025');
    expect(page.querySelector('.partners a')!.getAttribute('href')).toBe('/transactions/upload');
    expect(text('.others')).toContain('2 more transactions');
    expect(page.querySelector('.others a')!.getAttribute('href')).toBe('/transactions?withoutCategory=true');

    press('.everything');
    http.expectOne('/api/categories').flush([groceries]);
    http.expectOne('/api/bank-accounts').flush([everyday]);
    list([cafe], '/api/uncategorised');
    expect(text('.scope')).toBe('All transactions');
    expect(page.querySelector('.partners')).toBeNull();
  });

  it('shows only the period and account of the cash flow', () => {
    open([], {params: {from: '2026-11-01', to: '2026-11-30', account: '1'}, url: '/api/uncategorised?from=2026-11-01&to=2026-11-30&account=1'});

    expect(text('.scope')).toContain('Nov 1, 2026 – Nov 30, 2026 · Everyday');
    expect(page.querySelector('.heading a')!.getAttribute('href')).toBe('/cash-flow');
    expect(text('.empty')).toBe('Nothing is left to sort out in this part.');
  });

  it('can be sorted by amount, where one without an exchange rate comes last', () => {
    open([fees, cafe, person]);
    choose('.order', 'amount');
    expect(names()).toEqual(['Sent to a person or company', 'Bean Cafe', 'Bank fee']);
    choose('.order', 'count');
    expect(names()[0]).toBe('Bank fee');
  });

  it('shows the latest transactions of a partner without opening the line', () => {
    open([cafe, {...person, transactions: [one(8, -5000), one(6, -1), one(5, -2), one(4, -3)]}]);

    expect(page.querySelectorAll('.latest')).toHaveSize(3);
    expect(text('.latest')).toBe('Dec 2, 2026 · -Ft 5,000.00 · Everyday');
  });

  it('names the partners, and says how to get the names that are missing', () => {
    const received = {...person, transactionId: 6, rememberedBy: 'PARTNER_RECEIVED', partner: 'Minta Kft.'};
    open([{...person, partner: 'O*** Zs***'}, received]);
    expect(names()).toEqual(['Sent: O*** Zs***', 'Received: Minta Kft.']);
    expect(page.querySelector('.partners')).toBeNull();
  });

  it('saves a choice at once and can undo it', () => {
    open([cafe, person]);
    choose('.line select', '21');
    saved({transactionIds: [10], categoryId: 21, investedIn: null, onlyThese: false});
    list([person]);

    expect(names()).toEqual(['Sent to a person or company']);
    expect(text('.undo-bar')).toContain('Bean Cafe: Groceries');

    press('.undo');
    const undone = http.expectOne('/api/uncategorised/undo');
    expect(undone.request.body).toEqual(before);
    undone.flush(null);
    list([cafe, person]);
    expect(names()).toHaveSize(2);
    expect(page.querySelector('.undo')).toBeNull();
  });

  it('undoes one choice after the other, the last one first', () => {
    open([cafe, person]);
    choose('.line select', '21');
    saved({transactionIds: [10], categoryId: 21, investedIn: null, onlyThese: false});
    list([person]);
    press('.line .each-time');
    saved({transactionIds: [8], decideEachTime: true, onlyThese: false}, {transactionIds: [], remembered: []});
    list([]);
    expect(text('.undo-bar')).toContain('Sent to a person or company: Decide each time');

    press('.undo');
    http.expectOne('/api/uncategorised/undo').flush(null);
    list([person]);
    expect(text('.undo-bar')).toContain('Bean Cafe: Groceries');
  });

  it('asks where an investment went before it is saved', () => {
    open([person]);
    choose('.line select', '23');
    http.expectNone('/api/uncategorised');
    choose('.line .invested-in', 'IBKR');
    saved({transactionIds: [8], categoryId: 23, investedIn: 'IBKR', onlyThese: false});
    list([]);
    expect(text('.undo-bar')).toContain('Investing · IBKR');
  });

  it('gives several lines one category together', () => {
    open([cafe, person, fees]);
    expect(page.querySelector('.together')).toBeNull();
    press('.tick-all');
    expect(text('.together')).toContain('3 ticked');
    // fees are not decided each time
    expect(page.querySelector('.together .each-time')).toBeNull();
    expect(page.querySelectorAll('.line .each-time')).toHaveSize(2);
    page.querySelectorAll<HTMLElement>('.tick input')[2].click();
    fixture.detectChanges();
    expect(page.querySelector('.together .each-time')).not.toBeNull();

    choose('.together select', '21');
    saved({transactionIds: [10, 8], categoryId: 21, investedIn: null, onlyThese: false});
    list([fees]);
    expect(text('.undo-bar')).toContain('2 together: Groceries');
    expect(page.querySelector('.together')).toBeNull();
  });

  it('gives a single transaction another category and keeps the line open', () => {
    open([cafe]);
    press('.open');
    expect(page.querySelectorAll('.single li')).toHaveSize(2);
    expect(text('.single .details')).toBe('At 8:14 AM');

    choose('.single select', '21');
    saved({transactionIds: [10], categoryId: 21, investedIn: null, onlyThese: true});
    list([{...cafe, transactionId: 9, transactions: [one(9, -100)]}]);

    expect(page.querySelectorAll('.single li')).toHaveSize(1);
    expect(text('.undo-bar')).toContain('Dec 2, 2026, -Ft 900.00: Groceries');
  });

  it('says why a choice was not saved, and loads the list again if it has changed', () => {
    open([cafe]);
    choose('.line select', '21');
    http.expectOne('/api/uncategorised').flush({}, {status: 500, statusText: 'Error'});
    fixture.detectChanges();
    expect(text('.failure')).toBe('The change could not be saved. Please try again.');
    expect(page.querySelector<HTMLSelectElement>('.line select')!.value).toBe('');

    choose('.line select', '21');
    http.expectOne('/api/uncategorised').flush({error: 'Some of these transactions have a category by now'}, {status: 409, statusText: 'Conflict'});
    list([]);
    expect(text('.failure')).toBe('Some of these transactions have a category by now');
    expect(page.querySelector('.undo')).toBeNull();
  });

  it('can be loaded again after a failure, and can still undo then', () => {
    open([cafe]);
    choose('.line select', '21');
    saved({transactionIds: [10], categoryId: 21, investedIn: null, onlyThese: false});
    http.expectOne(LAST_YEAR).flush(null, {status: 500, statusText: 'Error'});
    fixture.detectChanges();
    expect(page.querySelector('.undo')).not.toBeNull();

    press('.error button');
    http.expectOne('/api/categories').flush([groceries]);
    http.expectOne('/api/bank-accounts').flush([everyday]);
    list([]);
    expect(page.querySelector('.empty')).not.toBeNull();
  });

  it('shows 50 lines at first', () => {
    open(Array.from({length: 60}, (_, i) => ({...cafe, transactionId: 100 + i, transactions: [one(100 + i, -1)]})));
    expect(names()).toHaveSize(50);
    press('.more');
    expect(names()).toHaveSize(60);
    expect(page.querySelector('.more')).toBeNull();
  });

  it('leaves no line ticked that is not shown any more', () => {
    const lines = Array.from({length: 60}, (_, i) => ({...cafe, transactionId: 100 + i, converted: -i, transactions: [one(100 + i, -1)]}));
    open(lines);
    press('.tick-all');
    expect(text('.together')).toContain('50 ticked');
    choose('.order', 'amount');
    // the 10 smallest are not shown now
    expect(text('.together')).toContain('40 ticked');
  });

  const selected = () => Array.from(page.querySelectorAll<HTMLSelectElement>('.line select'), select => select.value);

  function confirmed(transactionIds: number[], answer: object = before) {
    const request = http.expectOne('/api/uncategorised/suggested');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({transactionIds});
    request.flush(answer);
  }

  it('leaves out a line for which something else is being chosen when all are confirmed', () => {
    open([lidl, mol]);
    choose('.line select', '23');
    expect(text('.confirm-all')).toBe('Confirm all suggestions shown (1)');

    press('.confirm-all');
    confirmed([30]);
    list([lidl]);
    expect(text('.undo-bar')).toContain('MOL 7: Transport');
  });

  it('fills in a suggestion, marks it and saves it only when it is confirmed', () => {
    open([cafe, lidl]);
    expect(selected()).toEqual(['', '21']);
    expect(page.querySelectorAll('.suggested')).toHaveSize(1);
    expect(text('.suggested')).toBe('Suggested');

    expect(page.querySelector('.confirm')!.getAttribute('aria-label')).toBe('Confirm the suggestion: LIDL 0123');
    press('.confirm');
    confirmed([20]);
    list([cafe]);

    expect(page.querySelector('.suggested')).toBeNull();
    expect(page.querySelector('.confirm-all')).toBeNull();
    expect(text('.undo-bar')).toContain('LIDL 0123: Groceries');
  });

  it('confirms all suggestions that are shown with one request, and can undo it', () => {
    const others = Array.from({length: 48}, (_, i) => ({...cafe, transactionId: 100 + i, transactions: [one(100 + i, -1)]}));
    open([lidl, ...others, mol, {...lidl, transactionId: 40}]);
    expect(text('.confirm-all')).toBe('Confirm all suggestions shown (2)');

    press('.confirm-all');
    confirmed([20, 30], {transactionIds: [20, 30], remembered: []});
    list([]);
    expect(text('.undo-bar')).toContain('2 suggestions confirmed');

    press('.undo');
    const undone = http.expectOne('/api/uncategorised/undo');
    expect(undone.request.body).toEqual({transactionIds: [20, 30], remembered: []});
    undone.flush(null);
    list([lidl, mol]);
    expect(selected()).toEqual(['21', '24']);
  });

  it('takes another category instead of the suggestion, and shows the suggestion again if that fails', () => {
    open([lidl]);
    choose('.line select', '23');
    expect(page.querySelector('.suggested')).toBeNull();
    choose('.line .invested-in', 'IBKR');
    http.expectOne('/api/uncategorised').flush({}, {status: 500, statusText: 'Error'});
    fixture.detectChanges();

    expect(selected()).toEqual(['21']);
    expect(page.querySelector('.suggested')).not.toBeNull();
  });

  it('loads the list again if a suggestion is gone by now', () => {
    open([lidl, mol]);
    setLanguage('hu');
    fixture.detectChanges();
    expect(text('.suggested')).toBe('Javasolt');
    press('.confirm-all');
    http.expectOne('/api/uncategorised/suggested').flush({error: 'Some of these transactions have no suggestion any more'}, {status: 409, statusText: 'Conflict'});
    list([cafe]);

    expect(text('.failure')).toBe('Némelyik tranzakcióhoz már nincs javaslat');
    expect(page.querySelector('.undo')).toBeNull();
  });

  it('fits a phone of 360 px', () => {
    open([{...cafe, shop: 'A'.repeat(100)}, {...lidl, shop: 'LIDL ' + 'A'.repeat(100)}, person, fees], {others: 1});
    page.style.cssText = 'display: block; width: 360px';
    press('.open');
    press('.tick-all');
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });
});
