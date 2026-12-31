import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, ActivatedRouteSnapshot, convertToParamMap, provideRouter, Router } from '@angular/router';
import { CashFlowComponent } from './cash-flow.component';
import { Changes } from '../services/cash-flow.service';
import { setLanguage } from '../../core/i18n/i18n';
import { routes } from '../../app-routing.module';

describe('CashFlowComponent', () => {
  let fixture: ComponentFixture<CashFlowComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, name: 'Everyday', currency: 'HUF', dataFrom: '2026-01-05', dataUntil: '2026-12-14'};
  const euros = {id: 2, name: 'Euros', currency: 'EUR', dataFrom: null as string | null, dataUntil: null as string | null};
  const december = {
    from: '2026-12-01', to: '2026-12-31', currency: 'HUF', transactions: 8, moneyIn: 600000, moneyOut: 450000.4, saved: 149999.6,
    savingsRate: 0.25 as number | null, invested: 80000, fees: 120,
    spending: [{id: 21, name: null, standard: 'GROCERIES', fixed: false, amount: 300000}, {id: 30, name: 'Pets', standard: null, fixed: true, amount: -500}],
    income: [{id: 20, name: null, standard: 'SALARY', fixed: false, amount: 600000}],
    withoutCategory: 0, uncategorisedIn: 0, uncategorisedOut: 0, withoutRate: 0, oldRateDay: null as string | null, accounts: [everyday, euros],
    incomplete: [] as { accountId: number; months: string[] }[],
    months: [{month: '2026-11', moneyIn: 500000, moneyOut: 1000000, complete: true, leftOut: 0}, {month: '2026-12', moneyIn: 600000, moneyOut: 450000.4, complete: false, leftOut: 2}],
    changes: {
      months: ['2026-09', '2026-11'], leftOut: 2, categories: [{id: 22, name: null, standard: 'HEALTH', amount: 0, usual: 40000}, {id: 21, name: null, standard: 'GROCERIES', amount: 300000, usual: 299000},
        {id: 30, name: 'Pets', standard: null, amount: -500, usual: -500.4}]
    } as Changes | null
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
    expect(all('.figures dl div')).toEqual(['Money in Ft 600,000', 'Money out Ft 450,000', 'Invested Ft 80,000']);
    expect(all('.spending li')).toEqual(['Groceries Ft 300,000', 'Pets -Ft 500', 'Fees on transactions Ft 120']);
    expect(all('.spending dl div')).toEqual(['Fixed -Ft 500', 'Flexible Ft 300,000']);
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
    const cards = Array.from(page.querySelectorAll('.card'), card => card.outerHTML).join('');
    // the drawing has numbers of its own, but only as shares of the whole
    expect(cards.replace(/_ng\S+|ng-reflect-\S+|style="[^"]*"|<svg.*?<\/svg>|20\d\d/gs, '')).not.toMatch(/Ft|%|\d{3}/);
    expect(['.figures', '.way', '.changes', '.spending', '.months'].map(card => page.querySelectorAll(`${card} .hidden-amount`).length)).toEqual([4, 6, 6, 5, 4]);
    expect(text('.hidden-amount')).toBe('•••Hidden');

    open();
    respond();
    expect(text('.figures .saved')).toBe('•••Hidden');
    press('.hide');
    expect(text('.figures .saved')).toBe('Ft 150,000');
    expect(localStorage.getItem('amountsHidden')).toBe('false');
  });

  it('shows the way of the money, but only if it moved', () => {
    respond();
    expect(all('.sources li')).toEqual(['Salary Ft 600,000', 'Pets Ft 500']);
    expect(all('.uses li')).toEqual(['Groceries Ft 300,000', 'Other and fees Ft 120', 'Invested Ft 80,000', 'Kept as cash Ft 70,000']);
    expect(page.querySelectorAll('.way path')).toHaveSize(6);

    press('.previous');
    respond({income: [], spending: [], fees: 0, saved: 0, invested: 0}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.way')).toBeNull();
  });

  it('shows what changed, with what is left out', () => {
    respond();
    expect(text('.changes')).toContain('Compared with the average of September 2026, November 2026.');
    expect(text('.changes .left-out')).toContain('2 transactions of these months are left out');
    // less than one forint is no change
    expect(all('.changes li')).toEqual(['Health Ft 0 · usually Ft 40,000 -Ft 40,000', 'Groceries Ft 300,000 · usually Ft 299,000 +Ft 1,000']);

    press('.previous');
    respond({changes: {months: ['2026-10'], leftOut: 0, categories: []}}, '?from=2026-11-01&to=2026-11-30');
    expect(text('.changes')).toBe('What changedCompared with October 2026.You spent as much as usual in every category.');
    press('.previous');
    respond({changes: {months: [], leftOut: 0, categories: []}}, '?from=2026-10-01&to=2026-10-31');
    expect(text('.changes')).toContain('nothing to compare with');
    enter('.kind', 'year');
    respond({changes: null}, '?from=2026-01-01&to=2026-12-31');
    expect(page.querySelector('.changes')).toBeNull();
  });

  it('shows the money in and out of the last months and marks those not complete', () => {
    respond();
    expect(all('.months li')).toEqual(['November 2026Money in Ft 500,000 Money out Ft 1,000,000',
      'December 2026⚠ not complete⚠ 2 transactions left outMoney in Ft 600,000 Money out Ft 450,000']);
    expect(Array.from(page.querySelectorAll<HTMLElement>('.months .track span'), bar => Math.round(parseFloat(bar.style.width)))).toEqual([50, 100, 60, 45]);

    press('.previous');
    respond({months: []}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.months')).toBeNull();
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
    // other months can have some
    expect(all('.months li')).toHaveSize(2);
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
    expect(text('.uses')).toContain('Számlán maradt');
    expect(text('.changes')).toContain('E hónapok átlagához képest: 2026. szeptember, 2026. november.');
    expect(text('.months h4')).toBe('2026. november');
    enter('.kind', 'quarter');
    respond({}, '?from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('2026. 4. negyedév');
  });

  const links = (selector: string) => Array.from(page.querySelectorAll(`${selector} a`), link => `${link.textContent!.replace(/\s+/g, ' ').trim()} ${link.getAttribute('href')}`);
  const DECEMBER = 'from=2026-12-01&to=2026-12-31';

  it('opens the payments of each category, for the period and account that are shown', () => {
    respond();
    enter('.account', '1');
    respond({}, `?${DECEMBER}&account=1`);

    const rest = `${DECEMBER}&account=1`;
    expect(links('.spending')).toEqual([`Groceries /cash-flow/category/21?${rest}`, `Pets /cash-flow/category/30?${rest}`]);
    expect(links('.changes')).toEqual([`Health /cash-flow/category/22?${rest}`, `Groceries /cash-flow/category/21?${rest}`]);
    // what is no category of its own stays plain
    expect(links('.sources')).toEqual([`Salary Ft 600,000 /cash-flow/category/20?${rest}`, `Pets Ft 500 /cash-flow/category/30?${rest}`]);
    expect(links('.uses')).toEqual([`Groceries Ft 300,000 /cash-flow/category/21?${rest}`]);
    for (const link of Array.from(page.querySelectorAll('.spending a, .changes a'))) {
      expect(link.getBoundingClientRect().height).toBeGreaterThanOrEqual(44);
    }
    expect(routes.some(({path}) => path === 'cash-flow/category/:id')).toBeTrue();
  });

  it('starts with the period and account of the address', () => {
    respond();
    const start = (params: Record<string, string>) => {
      TestBed.inject(ActivatedRoute).snapshot = {queryParamMap: convertToParamMap(params)} as ActivatedRouteSnapshot;
      open();
    };

    start({from: '2026-10-01', to: '2026-12-31', account: '1'});
    respond({}, '?from=2026-10-01&to=2026-12-31&account=1');
    expect(text('h2')).toBe('Q4 2026');
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('1');

    // days the server would refuse
    start({from: '2026-12-31', to: '2026-12-01'});
    respond();
    expect(text('h2')).toBe('December 2026');
  });

  it('keeps the period and account in the address, so that going back finds them', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    respond();
    expect(navigate).not.toHaveBeenCalled();

    press('.previous');
    respond({}, '?from=2026-11-01&to=2026-11-30');
    enter('.account', '1');
    respond({}, '?from=2026-11-01&to=2026-11-30&account=1');

    expect(navigate.calls.allArgs().map(([, extras]) => extras)).toEqual([null, 1].map(account => jasmine.objectContaining({
      queryParams: {from: '2026-11-01', to: '2026-11-30', account}, replaceUrl: true
    })));
  });

  it('fits a phone of 360 px', () => {
    page.style.cssText = 'display: block; width: 360px';
    respond({
      moneyIn: 12345678, moneyOut: 12345678, invested: 12345678, saved: -12345678, withoutCategory: 100,
      accounts: [{...everyday, name: 'A'.repeat(100)}], incomplete: [{accountId: 1, months: ['2026-12']}],
      months: [{month: '2026-09', moneyIn: 12345678, moneyOut: -12345678, complete: false, leftOut: 100}],
      changes: {months: ['2026-07', '2026-09', '2026-11'], leftOut: 100, categories: [{id: 30, name: 'P'.repeat(50), standard: null, amount: -12345678, usual: 12345678}]}
    });
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
    enter('.kind', 'custom');
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });
});
