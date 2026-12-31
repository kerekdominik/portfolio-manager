import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { CashFlowComponent } from './cash-flow.component';
import { setLanguage } from '../../core/i18n/i18n';

describe('CashFlowComponent', () => {
  let fixture: ComponentFixture<CashFlowComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, name: 'Everyday', currency: 'HUF', dataFrom: '2026-01-05', dataUntil: '2026-12-14'};
  const euros = {id: 2, name: 'Euros', currency: 'EUR', dataFrom: null as string | null, dataUntil: null as string | null};
  const december = {
    from: '2026-12-01', to: '2026-12-31', currency: 'HUF', transactions: 8, moneyIn: 600000, moneyOut: 450000.4, saved: 149999.6,
    savingsRate: 0.25 as number | null, invested: 80000, fees: 120,
    spending: [{id: 21, name: null, standard: 'GROCERIES', amount: 300000}, {id: 30, name: 'Pets', standard: null, amount: -500}],
    withoutCategory: 0, uncategorisedIn: 0, uncategorisedOut: 0, withoutRate: 0, oldRateDay: null as string | null, accounts: [everyday, euros],
    incomplete: [] as { accountId: number; months: string[] }[]
  };

  beforeEach(async () => {
    localStorage.removeItem('amountsHidden');
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date(2026, 11, 20));
    await TestBed.configureTestingModule({
      imports: [CashFlowComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    open();
  });

  afterEach(() => {
    jasmine.clock().uninstall();
    setLanguage('en');
    localStorage.removeItem('language');
    localStorage.removeItem('amountsHidden');
    http.verify();
  });

  function open(): void {
    fixture = TestBed.createComponent(CashFlowComponent);
    page = fixture.nativeElement;
    fixture.detectChanges();
  }

  function respond(flow: Partial<typeof december> = {}, query = ''): void {
    http.expectOne(`/api/cashflow${query}`).flush({...december, ...flow});
    fixture.detectChanges();
  }

  const text = (selector: string) => page.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
  const all = (selector: string) => Array.from(page.querySelectorAll(selector), found => found.textContent!.replace(/\s+/g, ' ').trim());

  function press(selector: string): void {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  }

  function enter(selector: string, value: string): void {
    const input = page.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it('starts with the month the server chose and shows its figures', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond();

    expect(text('h2')).toBe('December 2026');
    expect(text('.figures .saved')).toBe('Ft 150,000');
    expect(text('.rate')).toBe('Savings rate: 25%');
    expect(all('dl div')).toEqual(['Money in Ft 600,000', 'Money out Ft 450,000', 'Invested Ft 80,000']);
    expect(all('.spending li')).toEqual(['Groceries Ft 300,000', 'Pets -Ft 500', 'Fees on transactions Ft 120']);
    expect(page.querySelector('.warning')).toBeNull();
  });

  it('shows no savings rate without income', () => {
    respond({moneyIn: 0, savingsRate: null});

    expect(page.querySelector('.rate')).toBeNull();
  });

  it('says until when each account has data and which months are not complete', () => {
    respond({incomplete: [{accountId: 1, months: ['2026-07', '2026-11', '2026-12']}]});

    expect(all('.data span')).toEqual(['Everyday Dec 14, 2026', 'Euros no statement']);
    expect(text('.incomplete')).toBe('⚠ July 2026, November 2026 – December 2026: not complete, data of Everyday is missing.');
    expect(page.querySelector('.later')).toBeNull();
  });

  it('says that an account has no data at the start of the period', () => {
    respond();
    enter('.kind', 'year');
    respond({from: '2026-01-01', accounts: [{...everyday, dataFrom: '2026-03-02'}]}, '?from=2026-01-01&to=2026-12-31');

    expect(text('.later')).toBe('There is no data of Everyday before Mar 2, 2026.');
  });

  it('says what is not in the figures and links to where categories are sorted out', () => {
    respond({withoutCategory: 3, uncategorisedIn: 300, uncategorisedOut: 5925.4, withoutRate: 1, oldRateDay: '2026-12-02'});

    expect(text('.without-category')).toContain('⚠ 3 transactions have no category, so they are not in the other figures.');
    expect(text('.uncategorised')).toBe('Money in Ft 300 · Money out Ft 5,925');
    expect(page.querySelector('.without-category a')!.getAttribute('href')).toBe('/transactions/sort-out?from=2026-12-01&to=2026-12-31');
    expect(text('.without-rate')).toContain('⚠ 1 transaction is not in the figures');
    expect(text('.without-rate')).toContain('It is added once the rates are loaded.');
    expect(text('.old-rate')).toContain('Dec 2, 2026');

    enter('.account', '1');
    respond({withoutCategory: 1}, '?from=2026-12-01&to=2026-12-31&account=1');
    expect(text('.without-category')).toContain('1 transaction has no category');
    expect(page.querySelector('.without-category a')!.getAttribute('href')).toBe('/transactions/sort-out?from=2026-12-01&to=2026-12-31&account=1');
    expect(all('.data span')).toEqual(['Everyday Dec 14, 2026']);
  });

  it('moves to the period before and after, but not into the future', () => {
    respond();
    expect(page.querySelector<HTMLButtonElement>('.next')!.disabled).toBeTrue();

    press('.previous');
    expect(text('h2')).toBe('November 2026');
    respond({}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector<HTMLButtonElement>('.next')!.disabled).toBeFalse();

    enter('.kind', 'quarter');
    respond({}, '?from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('Q4 2026');
    enter('.kind', 'year');
    respond({}, '?from=2026-01-01&to=2026-12-31');
    expect(text('h2')).toBe('2026');
  });

  it('shows only the answer for the period chosen last', () => {
    respond();
    press('.previous');
    const november = http.expectOne('/api/cashflow?from=2026-11-01&to=2026-11-30');
    press('.previous');

    expect(november.cancelled).toBeTrue();
    expect(page.querySelector('.figures')).toBeNull();
    respond({saved: 7}, '?from=2026-10-01&to=2026-10-31');
    expect(text('h2')).toBe('October 2026');
    expect(text('.figures .saved')).toBe('Ft 7');
  });

  it('takes days chosen by the user, unless they are in the wrong order', () => {
    respond();
    enter('.kind', 'custom');
    expect(page.querySelector('.previous')).toBeNull();
    expect(page.querySelector('.figures')).not.toBeNull();

    enter('.to', '2026-11-30');
    expect(text('.failure')).toContain('the first one not after the last one');
    enter('.from', '2026-11-10');
    expect(page.querySelector('.failure')).toBeNull();
    respond({}, '?from=2026-11-10&to=2026-11-30');
    expect(text('h2')).toBe('Nov 10, 2026 – Nov 30, 2026');
  });

  it('hides every amount, for screen readers too, and remembers it', () => {
    respond();
    press('.hide');

    expect(text('.hide')).toBe('Show amounts');
    const shown = page.querySelector('.figures')!.outerHTML + page.querySelector('.spending')!.outerHTML;
    // the hue of a category is a number too
    expect(shown.replace(/_ng\S+|style="[^"]*"/g, '')).not.toMatch(/Ft|%|\d{3}/);
    expect(Array.from(page.querySelectorAll('.hidden-amount'), hidden => hidden.textContent)).toEqual(Array(7).fill('•••Hidden'));

    open();
    respond();
    expect(text('.figures .saved')).toBe('•••Hidden');
    press('.hide');
    expect(text('.figures .saved')).toBe('Ft 150,000');
    expect(localStorage.getItem('amountsHidden')).toBe('false');
  });

  it('hides the amounts without a category as well', () => {
    respond({withoutCategory: 1, uncategorisedIn: 300, uncategorisedOut: 500});
    press('.hide');
    expect(text('.uncategorised')).toBe('Money in •••Hidden · Money out •••Hidden');
  });

  it('can hide amounts also if the browser keeps nothing', () => {
    respond();
    spyOn(console, 'warn');
    const set = spyOn(Storage.prototype, 'setItem').and.throwError('denied');
    const get = spyOn(Storage.prototype, 'getItem').and.throwError('denied');

    press('.hide');
    expect(text('.figures .saved')).toBe('•••Hidden');
    open();
    respond();
    expect(text('.figures .saved')).toBe('Ft 150,000');
    set.and.callThrough();
    get.and.callThrough();
  });

  it('leads to the upload without an account of your own', () => {
    respond({accounts: [], transactions: 0});

    expect(page.querySelector('.empty a')!.getAttribute('href')).toBe('/transactions/upload');
    expect(page.querySelector('.kind')).toBeNull();
  });

  it('says that a period has no transactions, with what is missing', () => {
    respond({transactions: 0, incomplete: [{accountId: 1, months: ['2026-12']}]});

    expect(text('.empty')).toBe('There are no transactions in this period.');
    expect(page.querySelector('.figures')).toBeNull();
    expect(page.querySelector('.incomplete')).not.toBeNull();
  });

  it('can try again after an error', () => {
    spyOn(console, 'error');
    http.expectOne('/api/cashflow').flush(null, {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();
    expect(text('.error')).toContain('could not be loaded');

    press('.error button');
    respond();
    expect(page.querySelector('.figures')).not.toBeNull();
  });

  it('speaks Hungarian', () => {
    setLanguage('hu');
    respond({withoutRate: 2});
    expect(text('.without-rate')).toContain('Az árfolyamok betöltése után bekerülnek.');
    expect(text('h1')).toBe('Pénzforgalom');
    expect(text('h2')).toBe('2026. december');
    expect(text('.figures h3')).toBe('Megtakarítás');
    enter('.kind', 'quarter');
    respond({}, '?from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('2026. 4. negyedév');
  });

  it('fits a phone of 360 px', () => {
    page.style.cssText = 'display: block; width: 360px';
    respond({
      moneyIn: 12345678, moneyOut: 12345678, invested: 12345678, saved: -12345678, withoutCategory: 100,
      accounts: [{...everyday, name: 'A'.repeat(100)}], incomplete: [{accountId: 1, months: ['2026-12']}]
    });
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
    enter('.kind', 'custom');
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });
});
