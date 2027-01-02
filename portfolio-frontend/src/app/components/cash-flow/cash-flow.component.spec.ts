import { Location } from '@angular/common';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NavigationCancel, NavigationEnd, NavigationError, provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { filter, firstValueFrom } from 'rxjs';
import { Changes, NetWorth, SubcategoryAmount } from '../services/cash-flow.service';
import { setLanguage } from '../../core/i18n/i18n';
import { routes } from '../../app-routing.module';

@Component({standalone: true, template: ''})
class ElsewhereComponent {}

describe('CashFlowComponent', () => {
  let harness: RouterTestingHarness;
  let router: Router;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, name: 'Everyday', currency: 'HUF', dataFrom: '2026-01-05', dataUntil: '2026-12-14'};
  const euros = {id: 2, name: 'Euros', currency: 'EUR', dataFrom: null as string | null, dataUntil: null as string | null};
  const december = {
    from: '2026-12-01', to: '2026-12-31', currency: 'HUF', transactions: 8, moneyIn: 600000, moneyOut: 450000.4, saved: 149999.6,
    savingsRate: 0.25 as number | null, invested: 80000, fees: 120,
    spending: [{id: 21, name: null, standard: 'GROCERIES', fixed: false, amount: 300000, own: 300000, subcategories: [] as SubcategoryAmount[]}, {id: 30, name: 'Pets', standard: null, fixed: true, amount: -500, own: -500, subcategories: [] as SubcategoryAmount[]}],
    income: [{id: 20, name: null, standard: 'SALARY', fixed: false, amount: 600000, own: 600000, subcategories: [] as SubcategoryAmount[]}],
    withoutCategory: 0, uncategorisedIn: 0, uncategorisedOut: 0, withoutRate: 0, excluded: 0, oldRateDay: null as string | null, accounts: [everyday, euros],
    incomplete: [] as { accountId: number; months: string[] }[],
    months: [{month: '2026-11', moneyIn: 500000, moneyOut: 1000000, complete: true, leftOut: 0}, {month: '2026-12', moneyIn: 600000, moneyOut: 450000.4, complete: false, leftOut: 2}],
    changes: {
      months: ['2026-09', '2026-11'], leftOut: 2, categories: [{id: 22, name: null, standard: 'HEALTH', amount: 0, usual: 40000}, {id: 21, name: null, standard: 'GROCERIES', amount: 300000, usual: 299000},
        {id: 30, name: 'Pets', standard: null, amount: -500, usual: -500.4}]
    } as Changes | null,
    netWorth: null as NetWorth | null
  };
  const worth: NetWorth = {
    day: '2026-12-20', total: 4800000.4, cash: 1500000, portfolio: 3300000.4, brokerCash: 0, onTheWay: 0, notInBank: 0, gain: 170000, marketGainsMissing: false, portfolioSince: '2026-11-10',
    newlyTracked: 0, movedOut: 0, betweenAccounts: 0, withoutPrice: 0, oldRateDay: null, runway: {months: 3.4, fullMonths: 6},
    months: [{month: '2026-10', cash: 1000000, portfolio: null, inTransit: null, complete: true}, {month: '2026-11', cash: 1450000, portfolio: 3000000, inTransit: 0, complete: false}]
  };

  beforeEach(async () => {
    localStorage.removeItem('amountsHidden');
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date(2026, 11, 20));
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([
        {path: 'elsewhere', component: ElsewhereComponent},
        // the real ones, without having to sign in
        ...routes.filter(({path}) => path?.startsWith('cash-flow')).map(({path, loadComponent}) => ({path, loadComponent}))
      ])]
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    router.setUpLocationChangeListener();
    harness = await RouterTestingHarness.create();
    await open();
  });

  afterEach(() => {
    jasmine.clock().uninstall();
    setLanguage('en');
    localStorage.removeItem('language');
    localStorage.removeItem('amountsHidden');
    http.verify();
  });

  /** A new screen, also if it is open already. */
  async function open(query = ''): Promise<void> {
    await harness.navigateByUrl('/elsewhere');
    await harness.navigateByUrl(`/cash-flow${query}`);
    page = harness.routeNativeElement!;
  }

  /** Until the address and the screen agree again. */
  async function settle(): Promise<void> {
    if (router.getCurrentNavigation()) {
      await firstValueFrom(router.events.pipe(filter(event => event instanceof NavigationEnd || event instanceof NavigationCancel || event instanceof NavigationError)));
    }
    harness.detectChanges();
    page = harness.routeNativeElement!;
  }

  function respond(flow: Partial<typeof december> = {}, query = ''): void {
    http.expectOne(`/api/cashflow${query}`).flush({...december, ...flow});
    harness.detectChanges();
  }

  const text = (selector: string) => page.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
  const all = (selector: string) => Array.from(page.querySelectorAll(selector), found => found.textContent!.replace(/\s+/g, ' ').trim());

  async function press(selector: string): Promise<void> {
    page.querySelector<HTMLElement>(selector)!.click();
    await settle();
  }

  async function enter(selector: string, value: string): Promise<void> {
    const input = page.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('change'));
    await settle();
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

  it('says that an account has no data at the start of the period', async () => {
    respond();
    await enter('.kind', 'year');
    respond({from: '2026-01-01', accounts: [{...everyday, dataFrom: '2026-03-02'}]}, '?from=2026-01-01&to=2026-12-31');

    expect(text('.later')).toBe('There is no data of Everyday before Mar 2, 2026.');
  });

  it('says what is not in the figures and links to where categories are sorted out', async () => {
    respond({withoutCategory: 3, uncategorisedIn: 300, uncategorisedOut: 5925.4, withoutRate: 1, oldRateDay: '2026-12-02'});

    expect(text('.without-category')).toContain('⚠ 3 transactions have no category, so they are not in the other figures.');
    expect(text('.uncategorised')).toBe('Money in Ft 300 · Money out Ft 5,925');
    expect(page.querySelector('.without-category a')!.getAttribute('href')).toBe('/transactions/sort-out?from=2026-12-01&to=2026-12-31');
    expect(text('.without-rate')).toContain('⚠ 1 transaction is not in the figures');
    expect(text('.without-rate')).toContain('It is added once the rates are loaded.');
    expect(text('.old-rate')).toContain('Dec 2, 2026');

    await enter('.account', '1');
    respond({withoutCategory: 1}, '?from=2026-12-01&to=2026-12-31&account=1');
    expect(text('.without-category')).toContain('1 transaction has no category');
    expect(page.querySelector('.without-category a')!.getAttribute('href')).toBe('/transactions/sort-out?from=2026-12-01&to=2026-12-31&account=1');
    expect(all('.data span')).toEqual(['Everyday Dec 14, 2026']);
  });

  it('says how many are excluded, that the net worth has them, and links to them', async () => {
    respond({excluded: 2});
    expect(text('.excluded')).toBe('2 transactions of this period are excluded, so they are not in the other figures. Excluded transactions still count in the tracked net worth, because the money really came or went. Show those of this period');
    expect(page.querySelector('.excluded a')!.getAttribute('href')).toBe('/transactions?excluded=true&from=2026-12-01&to=2026-12-31');

    await enter('.account', '1');
    respond({excluded: 1}, '?from=2026-12-01&to=2026-12-31&account=1');
    expect(text('.excluded')).toContain('1 transaction of this period is excluded, so it is not in the other figures.');
    expect(page.querySelector('.excluded a')!.getAttribute('href')).toBe('/transactions?excluded=true&from=2026-12-01&to=2026-12-31&account=1');

    await open();
    respond();
    expect(page.querySelector('.excluded')).toBeNull();
  });

  it('links to the excluded ones of each personal account if there is a joint one, whose own are not counted', async () => {
    respond({excluded: 2, hasJointAccount: true} as Partial<typeof december>);

    expect(Array.from(page.querySelectorAll('.excluded a'), link => `${link.textContent!.trim()} ${link.getAttribute('href')}`)).toEqual([
      'Show those of this period: Everyday /transactions?excluded=true&from=2026-12-01&to=2026-12-31&account=1',
      'Show those of this period: Euros /transactions?excluded=true&from=2026-12-01&to=2026-12-31&account=2'
    ]);
  });

  it('moves to the period before and after, but not into the future', async () => {
    respond();
    expect(page.querySelector<HTMLButtonElement>('.next')!.disabled).toBeTrue();

    await press('.previous');
    expect(text('h2')).toBe('November 2026');
    respond({}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector<HTMLButtonElement>('.next')!.disabled).toBeFalse();

    await enter('.kind', 'quarter');
    respond({}, '?from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('Q4 2026');
    await enter('.kind', 'year');
    respond({}, '?from=2026-01-01&to=2026-12-31');
    expect(text('h2')).toBe('2026');
  });

  it('shows only the answer for the period chosen last', async () => {
    respond();
    await press('.previous');
    const november = http.expectOne('/api/cashflow?from=2026-11-01&to=2026-11-30');
    await press('.previous');

    expect(november.cancelled).toBeTrue();
    expect(page.querySelector('.figures')).toBeNull();
    respond({saved: 7}, '?from=2026-10-01&to=2026-10-31');
    expect(text('h2')).toBe('October 2026');
    expect(text('.figures .saved')).toBe('Ft 7');
  });

  it('keeps its height while another period is loaded, so that the page does not jump', async () => {
    respond();
    const main = page.querySelector('main')!;
    const before = main.offsetHeight;

    await press('.previous');
    expect(page.querySelector('.figures')).toBeNull();
    expect(main.offsetHeight).toBe(before);

    respond({accounts: []}, '?from=2026-11-01&to=2026-11-30');
    expect(main.offsetHeight).toBeLessThan(before);
  });

  it('takes days chosen by the user, unless they are in the wrong order', async () => {
    respond();
    await enter('.kind', 'custom');
    expect(page.querySelector('.previous')).toBeNull();
    expect(page.querySelector('.figures')).not.toBeNull();

    await enter('.to', '2026-11-30');
    expect(text('.failure')).toContain('the first one not after the last one');
    await enter('.from', '2026-11-10');
    expect(page.querySelector('.failure')).toBeNull();
    respond({}, '?from=2026-11-10&to=2026-11-30');
    expect(text('h2')).toBe('Nov 10, 2026 – Nov 30, 2026');
  });

  it('hides every amount, for screen readers too, and remembers it', async () => {
    respond();
    await press('.hide');

    expect(text('.hide')).toBe('Show amounts');
    const cards = Array.from(page.querySelectorAll('.card'), card => card.outerHTML).join('');
    // the drawing has numbers of its own, but only as shares of the whole
    expect(cards.replace(/_ng\S+|ng-reflect-\S+|style="[^"]*"|<svg.*?<\/svg>|20\d\d/gs, '')).not.toMatch(/Ft|%|\d{3}/);
    expect(['.figures', '.way', '.changes', '.spending', '.months'].map(card => page.querySelectorAll(`${card} .hidden-amount`).length)).toEqual([4, 6, 6, 5, 4]);
    expect(text('.hidden-amount')).toBe('•••Hidden');

    await open();
    respond();
    expect(text('.figures .saved')).toBe('•••Hidden');
    await press('.hide');
    expect(text('.figures .saved')).toBe('Ft 150,000');
    expect(localStorage.getItem('amountsHidden')).toBe('false');
  });

  it('shows the way of the money, but only if it moved', async () => {
    respond();
    expect(all('.sources li')).toEqual(['Salary Ft 600,000', 'Pets Ft 500']);
    expect(all('.uses li')).toEqual(['Groceries Ft 300,000', 'Other and fees Ft 120', 'Invested Ft 80,000', 'Kept as cash Ft 70,000']);
    expect(page.querySelectorAll('.way path')).toHaveSize(6);

    await press('.previous');
    respond({income: [], spending: [], fees: 0, saved: 0, invested: 0}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.way')).toBeNull();
  });

  it('shows what changed, with what is left out', async () => {
    respond();
    expect(text('.changes')).toContain('Compared with the average of September 2026, November 2026.');
    expect(text('.changes .left-out')).toContain('2 transactions of these months are left out');
    // less than one forint is no change
    expect(all('.changes li')).toEqual(['Health Ft 0 · usually Ft 40,000 -Ft 40,000', 'Groceries Ft 300,000 · usually Ft 299,000 +Ft 1,000']);

    await press('.previous');
    respond({changes: {months: ['2026-10'], leftOut: 0, categories: []}}, '?from=2026-11-01&to=2026-11-30');
    expect(text('.changes')).toBe('What changedCompared with October 2026.You spent as much as usual in every category.');
    await press('.previous');
    respond({changes: {months: [], leftOut: 0, categories: []}}, '?from=2026-10-01&to=2026-10-31');
    expect(text('.changes')).toContain('nothing to compare with');
    await enter('.kind', 'year');
    respond({changes: null}, '?from=2026-01-01&to=2026-12-31');
    expect(page.querySelector('.changes')).toBeNull();
  });

  it('shows the money in and out of the last months and marks those not complete', async () => {
    respond();
    expect(all('.months li')).toEqual(['November 2026Money in Ft 500,000 Money out Ft 1,000,000',
      'December 2026⚠ not complete⚠ 2 transactions left outMoney in Ft 600,000 Money out Ft 450,000']);
    expect(Array.from(page.querySelectorAll<HTMLElement>('.months .track span'), bar => Math.round(parseFloat(bar.style.width)))).toEqual([50, 100, 60, 45]);

    await press('.previous');
    respond({months: []}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.months')).toBeNull();
  });

  it('hides the amounts without a category as well', async () => {
    respond({withoutCategory: 1, uncategorisedIn: 300, uncategorisedOut: 500});
    await press('.hide');
    expect(text('.uncategorised')).toBe('Money in •••Hidden · Money out •••Hidden');
  });

  it('can hide amounts also if the browser keeps nothing', async () => {
    respond();
    spyOn(console, 'warn');
    const set = spyOn(Storage.prototype, 'setItem').and.throwError('denied');
    const get = spyOn(Storage.prototype, 'getItem').and.throwError('denied');

    await press('.hide');
    expect(text('.figures .saved')).toBe('•••Hidden');
    await open();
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

  it('can try again after an error', async () => {
    spyOn(console, 'error');
    http.expectOne('/api/cashflow').flush(null, {status: 500, statusText: 'Server Error'});
    harness.detectChanges();
    expect(text('.error')).toContain('could not be loaded');

    await press('.error button');
    respond();
    expect(page.querySelector('.figures')).not.toBeNull();
  });

  it('speaks Hungarian', async () => {
    setLanguage('hu');
    respond({withoutRate: 2});
    expect(text('.without-rate')).toContain('Az árfolyamok betöltése után bekerülnek.');
    expect(text('h1')).toBe('Pénzforgalom');
    expect(text('h2')).toBe('2026. december');
    expect(text('.figures h3')).toBe('Megtakarítás');
    expect(text('.uses')).toContain('Számlán maradt');
    expect(text('.changes')).toContain('E hónapok átlagához képest: 2026. szeptember, 2026. november.');
    expect(text('.months h4')).toBe('2026. november');
    await enter('.kind', 'quarter');
    respond({}, '?from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('2026. 4. negyedév');
  });

  const links = (selector: string) => Array.from(page.querySelectorAll(`${selector} a`), link => `${link.textContent!.replace(/\s+/g, ' ').trim()} ${link.getAttribute('href')}`);
  const DECEMBER = 'from=2026-12-01&to=2026-12-31';

  it('opens the payments of each category, for the period and account that are shown', async () => {
    respond();
    await enter('.account', '1');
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
  });

  it('starts with the period and account of the address', async () => {
    respond();
    await open('?from=2026-10-01&to=2026-12-31&account=1');
    respond({}, '?from=2026-10-01&to=2026-12-31&account=1');

    expect(text('h2')).toBe('Q4 2026');
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('1');
    expect(page.querySelector('.refused')).toBeNull();
  });

  it('follows the menu back to the newest month, and loads once for each change', async () => {
    respond();
    expect(router.url).toBe('/cash-flow');
    await press('.previous');
    expect(router.url).toBe('/cash-flow?from=2026-11-01&to=2026-11-30');
    respond({}, '?from=2026-11-01&to=2026-11-30');
    await enter('.account', '1');
    expect(router.url).toBe('/cash-flow?from=2026-11-01&to=2026-11-30&account=1');
    respond({}, '?from=2026-11-01&to=2026-11-30&account=1');

    await harness.navigateByUrl('/cash-flow');
    respond();
    expect(text('h2')).toBe('December 2026');
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('');
  });

  it('shows the same figures again after going back from the payments of a category', async () => {
    respond();
    await press('.previous');
    respond({from: '2026-11-01', to: '2026-11-30'}, '?from=2026-11-01&to=2026-11-30');
    await press('.spending a');
    expect(router.url).toBe('/cash-flow/category/21?from=2026-11-01&to=2026-11-30');
    http.expectOne('/api/categories');
    http.expectOne('/api/cashflow/categories/21?from=2026-11-01&to=2026-11-30&page=0');

    const back = firstValueFrom(router.events.pipe(filter(event => event instanceof NavigationEnd)));
    TestBed.inject(Location).back();
    await Promise.resolve();
    jasmine.clock().tick(1);
    await back;
    await settle();
    respond({}, '?from=2026-11-01&to=2026-11-30');
    expect(text('h2')).toBe('November 2026');
  });

  it('starts again if the address has days that do not exist or are in the wrong order', async () => {
    respond();
    for (const query of ['?from=2026-02-30&to=2026-03-31', '?from=2026-12-31&to=2026-12-01', '?from=2026-12-01', '?account=ours']) {
      await open(query);
      await settle();
      respond();
      expect(router.url).toBe('/cash-flow');
      expect(text('.refused')).toContain('The link no longer fits');
      expect(text('h2')).toBe('December 2026');
    }

    await press('.previous');
    respond({}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.refused')).toBeNull();
  });

  it('starts again if the server refuses the address, but not after other errors', async () => {
    const logged = spyOn(console, 'error');
    respond();
    for (const status of [404, 400]) {
      await open('?account=3');
      http.expectOne('/api/cashflow?account=3').flush(null, {status, statusText: 'x'});
      await settle();
      respond();
      expect(router.url).toBe('/cash-flow');
      expect(text('.refused')).toContain('The link no longer fits');
      expect(page.querySelector('.figures')).not.toBeNull();
    }

    await open('?account=1');
    http.expectOne('/api/cashflow?account=1').flush(null, {status: 500, statusText: 'x'});
    await settle();
    expect(router.url).toBe('/cash-flow?account=1');
    expect(text('.error')).toContain('could not be loaded');

    // there is nothing to fall back to
    await harness.navigateByUrl('/cash-flow');
    http.expectOne('/api/cashflow').flush(null, {status: 400, statusText: 'x'});
    await settle();
    expect(text('.error')).toContain('could not be loaded');
    expect(logged).toHaveBeenCalledTimes(2);
  });

  it('finds a way out of a link to payments that no longer fits', async () => {
    spyOn(console, 'error');
    respond();
    await harness.navigateByUrl('/cash-flow/category/21?from=2026-02-30&to=2026-03-31&account=3');
    page = harness.routeNativeElement!;
    http.expectOne('/api/categories');
    http.expectOne('/api/cashflow/categories/21?from=2026-02-30&to=2026-03-31&account=3&page=0').flush(null, {status: 400, statusText: 'x'});
    harness.detectChanges();

    await press('.back');
    await settle();
    respond();
    expect(router.url).toBe('/cash-flow');
    expect(text('.refused')).toContain('The link no longer fits');
  });

  it('lists the income by category too, if there is any', async () => {
    respond();
    expect(all('.income li')).toEqual(['Salary Ft 600,000']);
    expect(links('.income')).toEqual([`Salary /cash-flow/category/20?${DECEMBER}`]);
    expect(page.querySelector('.income a')!.getBoundingClientRect().height).toBeGreaterThanOrEqual(44);
    await press('.hide');
    expect(all('.income li')).toEqual(['Salary•••Hidden']);

    await press('.previous');
    respond({income: []}, '?from=2026-11-01&to=2026-11-30');
    expect(page.querySelector('.income')).toBeNull();
  });

  describe('with subcategories', () => {
    const [food] = december.spending;
    const pets = december.spending[1];
    const car = {id: 40, name: 'Car', standard: null, fixed: false, amount: 65000, own: 5000, subcategories: [
      {id: 42, name: 'Leasing', fixed: true, amount: 40000}, {id: 41, name: 'Fuel', fixed: false, amount: 20000}
    ]};
    const salary = {...december.income[0], own: 0, subcategories: [{id: 45, name: 'Bonus', fixed: false, amount: 600000}]};
    const withCar = {spending: [food, car, pets] as unknown as typeof december.spending, income: [salary]};
    const rows = (card: string) => all(`${card} > ul > li`);

    it('opens a category to show them and what is in the category itself', async () => {
      respond(withCar);
      expect(rows('.spending')).toEqual(['Groceries Ft 300,000', 'Car Ft 65,000', 'Pets -Ft 500', 'Fees on transactions Ft 120']);
      expect(page.querySelectorAll('.spending .subcategories')).toHaveSize(1);
      const button = page.querySelector<HTMLElement>('.spending .subcategories')!;
      expect(button.getAttribute('aria-label')).toBe('Subcategories of Car');
      expect(button.getAttribute('aria-expanded')).toBe('false');
      expect(button.offsetHeight).toBeGreaterThanOrEqual(44);
      expect(button.offsetWidth).toBeGreaterThanOrEqual(44);

      await press('.spending .subcategories');
      expect(button.getAttribute('aria-expanded')).toBe('true');
      expect(all('.spending li li')).toEqual(['Leasing Ft 40,000', 'Fuel Ft 20,000', 'Without a subcategory Ft 5,000']);
      expect(links('.spending')).toEqual([`Groceries /cash-flow/category/21?${DECEMBER}`, `Car /cash-flow/category/40?${DECEMBER}`,
        `Leasing /cash-flow/category/42?${DECEMBER}`, `Fuel /cash-flow/category/41?${DECEMBER}`, `Pets /cash-flow/category/30?${DECEMBER}`]);
      const hues = Array.from(page.querySelectorAll<HTMLElement>('.spending app-category-label'), label => label.style.getPropertyValue('--hue'));
      expect(hues[2]).toBe(hues[1]);
      expect(hues[3]).toBe(hues[1]);

      await press('.income .subcategories');
      expect(all('.income li li')).toEqual(['Bonus Ft 600,000']);
      await press('.spending .subcategories');
      expect(page.querySelector('.spending li li')).toBeNull();
      expect(all('.income li li')).toHaveSize(1);
    });

    it('adds each one to the fixed or the flexible spending by itself', () => {
      respond(withCar);
      // fixed: 40000 - 500, flexible: 300000 + 5000 + 20000
      expect(all('.spending dl div')).toEqual(['Fixed Ft 39,500', 'Flexible Ft 325,000']);
      expect(all('.uses li')).toContain('Car Ft 65,000');
    });

    it('stays open while the same figures are shown, and is closed for others', async () => {
      respond(withCar);
      await press('.spending .subcategories');
      await enter('.kind', 'custom');
      expect(all('.spending li li')).toHaveSize(3);
      await press('.hide');
      expect(all('.spending li li')).toEqual(['Leasing•••Hidden', 'Fuel•••Hidden', 'Without a subcategory•••Hidden']);

      await enter('.from', '2026-12-02');
      respond(withCar, '?from=2026-12-02&to=2026-12-31');
      expect(page.querySelector('.spending li li')).toBeNull();
    });

    it('fits a phone of 360 px', async () => {
      page.style.cssText = 'display: block; width: 360px';
      const long = {...car, name: 'C'.repeat(50), amount: 12345678, own: 12345678, subcategories: [{...car.subcategories[0], name: 'L'.repeat(50), amount: -12345678}]};
      respond({spending: [long] as unknown as typeof december.spending});
      await press('.spending .subcategories');
      expect(page.scrollWidth).toBeLessThanOrEqual(360);
      const amount = page.querySelector('.spending li li b')!.getBoundingClientRect();
      const card = page.querySelector('.spending')!.getBoundingClientRect();
      expect(amount.right).toBeLessThan(card.right);
    });

    it('speaks Hungarian', async () => {
      respond(withCar);
      await press('.spending .subcategories');
      setLanguage('hu');
      harness.detectChanges();
      expect(page.querySelector('.spending .subcategories')!.getAttribute('aria-label')).toBe('Alkategóriák: Car');
      expect(text('.spending li li:last-child')).toContain('Alkategória nélkül');
    });

    describe('in the way of the money', () => {
      const toggle = () => page.querySelector<HTMLButtonElement>('.way button');

      it('shows them after the press of a button, and whole categories again after another', async () => {
        respond(withCar);
        const whole = all('.way li');
        expect(whole).toEqual(['Salary Ft 600,000', 'Pets Ft 500', 'Groceries Ft 300,000', 'Car Ft 65,000', 'Other and fees Ft 120', 'Invested Ft 80,000', 'Kept as cash Ft 70,000']);
        expect(text('.way button')).toBe('Show subcategories');
        expect(toggle()!.getAttribute('aria-pressed')).toBe('false');
        expect(toggle()!.offsetHeight).toBeGreaterThanOrEqual(44);
        expect(page.querySelector('.parts')).toBeNull();

        await press('.way button');
        expect(toggle()!.getAttribute('aria-pressed')).toBe('true');
        expect(all('.way li')).toEqual([...whole, 'Car › Leasing Ft 40,000', 'Car › Fuel Ft 20,000', 'Car › Without a subcategory Ft 5,000']);
        expect(page.querySelectorAll('.way path')).toHaveSize(10);

        await press('.way button');
        expect(toggle()!.getAttribute('aria-pressed')).toBe('false');
        expect(all('.way li')).toEqual(whole);
        expect(page.querySelectorAll('.way path')).toHaveSize(7);
      });

      it('has the button only if a category can be split', () => {
        respond({income: [salary], spending: [food, {...car, own: -5000, amount: 55000}] as unknown as typeof december.spending});

        expect(page.querySelector('.way')).not.toBeNull();
        expect(toggle()).toBeNull();
      });

      it('opens the payments of each subcategory, in the colour of its category', async () => {
        respond(withCar);
        await press('.way button');

        expect(links('.parts')).toEqual([`Car › Leasing Ft 40,000 /cash-flow/category/42?${DECEMBER}`, `Car › Fuel Ft 20,000 /cash-flow/category/41?${DECEMBER}`]);
        const colours = Array.from(page.querySelectorAll<SVGPathElement>('.way path'), path => `${path.style.getPropertyValue('--hue')} ${path.style.getPropertyValue('--saturation')}`);
        // after the two sources and Groceries: Car, and its parts at the end
        expect([colours[3], ...colours.slice(7)]).toEqual(['100 60%', '100 60%', '100 60%', '100 60%']);
      });

      it('leads the band of a category on below its name, without a gap', async () => {
        respond(withCar);
        await press('.way button');

        const [on, money, parts] = Array.from(page.querySelectorAll('.way svg'), drawing => drawing.getBoundingClientRect());
        expect(money.right - on.left).toBeCloseTo(1, 0);
        expect(on.right - parts.left).toBeCloseTo(1, 0);
        const bands = Array.from(page.querySelectorAll('.way svg.on rect'), band => band.getBoundingClientRect());
        expect(bands).toHaveSize(1);
        const name = Array.from(page.querySelectorAll('.uses a')).find(link => link.textContent!.includes('Car'))!.getBoundingClientRect();
        expect(name.bottom).toBeLessThanOrEqual(bands[0].top + 0.1);
      });

      it('draws thin bands in a stronger colour', async () => {
        respond({...withCar, spending: [{...car, amount: 65010, subcategories: [...car.subcategories, {id: 43, name: 'Parking', fixed: false, amount: 10}]}] as unknown as typeof december.spending});
        await press('.way button');

        const parts = Array.from(page.querySelectorAll('.way svg:last-of-type path'));
        const [large, thin] = [parts[0], parts.at(-1)!].map(band => getComputedStyle(band).fill);
        expect(parts.at(-1)!.classList).toContain('thin');
        expect(parts[0].classList).not.toContain('thin');
        expect(thin).not.toBe(large);
      });

      it('goes on showing them in another period, until the screen is left', async () => {
        respond(withCar);
        await press('.way button');
        await press('.previous');
        respond({}, '?from=2026-11-01&to=2026-11-30');
        expect(toggle()).toBeNull();
        expect(page.querySelector('.parts')).toBeNull();
        await press('.previous');
        respond(withCar, '?from=2026-10-01&to=2026-10-31');
        expect(all('.parts li')).toHaveSize(3);

        await open();
        respond(withCar);
        expect(page.querySelector('.parts')).toBeNull();
      });

      it('hides their amounts too', async () => {
        respond(withCar);
        await press('.way button');
        await press('.hide');

        expect(all('.parts li')).toEqual(['Car › Leasing•••Hidden', 'Car › Fuel•••Hidden', 'Car › Without a subcategory•••Hidden']);
        expect(page.querySelector('.way')!.outerHTML.replace(/<svg.*?<\/svg>|ng-reflect-\S+|style="[^"]*"/gs, '')).not.toMatch(/Ft|40,?000/);
      });

      it('does not move the page', async () => {
        respond(withCar);
        toggle()!.scrollIntoView({block: 'start'});
        const scrolled = window.scrollY;
        const top = toggle()!.getBoundingClientRect().top;
        expect(scrolled).toBeGreaterThan(0);

        await press('.way button');
        expect(window.scrollY).toBe(scrolled);
        expect(toggle()!.getBoundingClientRect().top).toBe(top);
        await press('.way button');
        expect(window.scrollY).toBe(scrolled);
      });

      it('fits from 600 px on, with the full name of what is cut', async () => {
        const names = ['L', 'M', 'N', 'O', 'P', 'Q', 'R'].map(letter => letter.repeat(50));
        const long = {...car, name: 'C'.repeat(50), amount: 7 * 123456789, own: 0, subcategories: names.map((name, index) => ({id: 50 + index, name, fixed: false, amount: 123456789}))};
        for (const width of [600, 768, 1400]) {
          page.style.cssText = `display: block; width: ${width}px`;
          respond({income: [{...salary, name: 'S'.repeat(50), standard: null, amount: 7 * 123456789}] as unknown as typeof december.income, spending: [long, {...pets, name: 'P'.repeat(50), amount: 123456789}] as unknown as typeof december.spending});
          await press('.way button');

          expect(page.scrollWidth).toBeLessThanOrEqual(width);
          expect(getComputedStyle(page.querySelector('.way')!).display).toBe('block');
          const labels = Array.from(page.querySelectorAll<HTMLElement>('.way li'));
          expect(labels.filter(label => label.scrollWidth > label.clientWidth)).toEqual([]);
          const rows = Array.from(page.querySelectorAll('.parts li'), row => row.getBoundingClientRect());
          expect(rows).toHaveSize(6);
          expect(rows.slice(1).filter((row, index) => row.top < rows[index].bottom - 0.1)).toEqual([]);
          expect(rows.filter(({height}) => height > 44.1)).toEqual([]);
          const way = page.querySelector('app-sankey')!.getBoundingClientRect();
          expect(rows[0].top).toBeGreaterThanOrEqual(way.top - 0.1);
          expect(rows[5].bottom).toBeLessThanOrEqual(way.bottom + 0.1);
          expect(page.querySelector('.uses .name')!.getAttribute('title')).toBe('C'.repeat(50));
          expect(page.querySelector('.parts .name')!.getAttribute('title')).toBe(`${'C'.repeat(50)} › ${'L'.repeat(50)}`);
          await open();
        }
        respond();
      });

      it('speaks Hungarian', async () => {
        const many = [70, 60, 50, 40, 30, 20, 10].map(amount => ({id: 50 + amount, name: `S${amount}`, fixed: false, amount}));
        respond({...withCar, spending: [{...car, amount: 280, own: 0, subcategories: many}] as unknown as typeof december.spending});
        await press('.way button');
        setLanguage('hu');
        harness.detectChanges();

        expect(text('.way button')).toBe('Alkategóriák mutatása');
        expect(text('.parts li:last-child .name')).toBe('Car › Kisebb alkategóriák');
      });
    });
  });

  it('fits a phone of 360 px', async () => {
    page.style.cssText = 'display: block; width: 360px';
    respond({
      netWorth: {...worth, total: 123456789, cash: 123456789, portfolio: 123456789, gain: -123456789, brokerCash: 123456789, onTheWay: 123456789, notInBank: 123456789, newlyTracked: 123456789, movedOut: 123456789, betweenAccounts: -123456789},
      moneyIn: 12345678, moneyOut: 12345678, invested: 12345678, saved: -12345678, withoutCategory: 100,
      accounts: [{...everyday, name: 'A'.repeat(100)}], incomplete: [{accountId: 1, months: ['2026-12']}],
      months: [{month: '2026-09', moneyIn: 12345678, moneyOut: -12345678, complete: false, leftOut: 100}],
      changes: {months: ['2026-07', '2026-09', '2026-11'], leftOut: 100, categories: [{id: 30, name: 'P'.repeat(50), standard: null, amount: -12345678, usual: 12345678}]}
    });
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
    await enter('.kind', 'custom');
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });

  it('shows the net worth with the gain, and what is not included', () => {
    respond({netWorth: worth});

    expect(text('.net-worth h3')).toBe('Tracked net worth · Dec 20, 2026');
    expect(text('.net-worth .amount')).toBe('Ft 4,800,000');
    expect(text('.gain')).toBe('Gain in this period: +Ft 170,000');
    expect(all('.net-worth dl div')).toEqual(['Cash Ft 1,500,000', 'Portfolio Ft 3,300,000']);
    expect(text('.not-included')).toContain('Loans, property, physical cash');
    expect(text('.net-worth')).not.toContain('Recent transfers');
    expect(all('.runway dt, .runway dd')).toEqual(['Cash runway', '3.4 months', 'at the average of the last 6 full months']);
    expect(['.apart', '.without-price', '.old-rate', '.unknown'].map(note => page.querySelector(note))).toEqual([null, null, null, null]);
  });

  it('shows what is newly tracked and what was moved out apart from the gain', () => {
    respond({netWorth: {...worth, newlyTracked: 5000, movedOut: 300, betweenAccounts: -40, withoutPrice: 1, oldRateDay: '2026-12-02', runway: null}});

    expect(all('.net-worth dl div').slice(2)).toEqual(['Newly tracked Ft 5,000', 'Moved out of tracking Ft 300', 'Between your accounts -Ft 40']);
    expect(text('.apart')).toContain('is no gain');
    expect(text('.halfway')).toContain('neither a gain nor a loss');
    expect(text('.without-price')).toContain('1 holding is not included');
    expect(text('.net-worth .old-rate')).toContain('Dec 2, 2026');
    expect(page.querySelector('.runway')).toBeNull();
  });

  it('shows the money between the bank and the investments', () => {
    respond({netWorth: {...worth, brokerCash: 200, onTheWay: 750, notInBank: 900, months: [{month: '2026-12', cash: 100, portfolio: 50, inTransit: 7, complete: true}]}});

    expect(all('.net-worth dl div').slice(2)).toEqual(['Broker cash Ft 200', 'On the way Ft 750', 'Not in the bank statement yet -Ft 900']);
    expect(text('.sent')).toContain('IBKR');
    expect(text('.unpaid')).toContain('it is taken off');
    expect(all('.worth-months li')).toEqual(['December 2026 Ft 157 Cash Ft 100 Portfolio Ft 50 Between bank and portfolio Ft 7']);
  });

  it('says that market gains are missing before the portfolio was tracked', async () => {
    const before = {...worth, day: '2026-10-31', total: null, portfolio: null, gain: 720000, marketGainsMissing: true};
    respond({netWorth: before});
    expect(page.querySelector('.net-worth .amount')).toBeNull();
    expect(text('.unknown')).toBe('Not known for this day, because the portfolio is tracked since Nov 10, 2026.');
    expect(text('.gain')).toBe('Gain in this period: +Ft 720,000');
    expect(text('.without-market')).toBe('Without market gains, because the portfolio is tracked since Nov 10, 2026.');

    await press('.previous');
    respond({netWorth: {...before, portfolioSince: null}}, '?from=2026-11-01&to=2026-11-30');
    expect(text('.unknown')).toContain('that has not happened so far');
    expect(text('.without-market')).toContain('the portfolio has not been saved yet');

    await press('.previous');
    respond({netWorth: {...worth, total: null, cash: null, gain: null}}, '?from=2026-10-01&to=2026-10-31');
    expect(text('.unknown')).toContain('a balance or an exchange rate is missing');
    expect(page.querySelector('.gain')).toBeNull();
  });

  it('shows the net worth of each month, split into cash and portfolio', async () => {
    respond({transactions: 0, netWorth: worth});

    expect(all('.worth-months li')).toEqual(['October 2026Cash Ft 1,000,000', 'November 2026 Ft 4,450,000 ⚠ not completeCash Ft 1,450,000 Portfolio Ft 3,000,000']);
    // also without a transaction in the period
    expect(page.querySelector('.net-worth')).not.toBeNull();
    await press('.hide');
    expect(all('.net-worth .amount, .worth-months .total')).toEqual(['•••Hidden', '•••Hidden']);
    expect(page.querySelector('.runway')).toBeNull();
  });

  it('has one month of runway', () => {
    respond({netWorth: {...worth, runway: {months: 1, fullMonths: 1}}});

    expect(all('.runway dd')).toEqual(['1 month', 'at what the last full month cost']);
  });

  it('has no net worth of a single account', async () => {
    respond({netWorth: worth});
    await enter('.account', '1');
    respond({}, `?${DECEMBER}&account=1`);

    expect(page.querySelector('.net-worth')).toBeNull();
    expect(page.querySelector('.worth-months')).toBeNull();
  });

  describe('of a joint account', () => {
    const ours = {id: 3, name: 'Ours', currency: 'HUF', dataFrom: '2026-01-05', dataUntil: '2026-12-14'};
    const holiday = {id: 4, name: 'Holiday', currency: 'EUR', dataFrom: '2026-01-05', dataUntil: '2026-12-10'};
    const joint = {
      hasJointAccount: true, accounts: [ours], savingsRate: null, invested: 0, moneyIn: 700000, saved: 249999.6,
      contributions: {byUser: 400000, byOthers: 200000}, balance: {amount: 1234567.4, accounts: [{accountId: 3, day: '2026-12-14', amount: 1234567.4, converted: 1234567.4}]},
      income: [{id: 20, name: null, standard: 'SALARY', fixed: false, amount: 100000, own: 100000, subcategories: [] as SubcategoryAmount[]}],
      months: [{month: '2026-11', moneyIn: 0, moneyOut: 0, complete: false, leftOut: 0, contributions: {byUser: -50, byOthers: 100}},
        {month: '2026-12', moneyIn: 700000, moneyOut: 450000.4, complete: true, leftOut: 0, contributions: {byUser: 400000, byOthers: 200000}}]
    } as unknown as Partial<typeof december>;
    const personal = {hasJointAccount: true} as Partial<typeof december>;

    async function openJoint(query = `${DECEMBER}&view=joint`, flow = joint): Promise<void> {
      http.expectOne('/api/cashflow').flush({...december, ...personal});
      await open(`?${query}`);
      respond(flow, `?${query.replace('view=joint', 'joint=true')}`);
    }

    it('can be switched to only if there is one', async () => {
      respond();
      expect(page.querySelector('.views')).toBeNull();

      await open();
      respond(personal);
      expect(all('.views button')).toEqual(['Personal', 'Joint account']);
      expect(all('.views [aria-pressed=true]')).toEqual(['Personal']);
    });

    it('is a view of its own in the address, for the same period', async () => {
      respond(personal);
      await enter('.account', '1');
      respond(personal, `?${DECEMBER}&account=1`);

      await press('.views .joint');
      expect(router.url).toBe(`/cash-flow?${DECEMBER}&view=joint`);
      // nothing of the personal view stays
      expect(page.querySelector('.data')).toBeNull();
      respond(joint, `?${DECEMBER}&joint=true`);
      expect(all('.views [aria-pressed=true]')).toEqual(['Joint account']);
      expect(all('.data span')).toEqual(['Ours Dec 14, 2026']);

      await press('.previous');
      expect(router.url).toBe('/cash-flow?from=2026-11-01&to=2026-11-30&view=joint');
      respond(joint, '?from=2026-11-01&to=2026-11-30&joint=true');

      await press('.views .personal');
      expect(router.url).toBe('/cash-flow?from=2026-11-01&to=2026-11-30');
      respond(personal, '?from=2026-11-01&to=2026-11-30');
      expect(page.querySelector('.balance')).toBeNull();
      expect(page.querySelector('.contributions')).toBeNull();
      expect(page.querySelector('.invested')).not.toBeNull();
    });

    it('is still shown after going to another screen and back', async () => {
      await openJoint();
      await router.navigateByUrl('/elsewhere');
      const back = firstValueFrom(router.events.pipe(filter(event => event instanceof NavigationEnd)));
      TestBed.inject(Location).back();
      await Promise.resolve();
      jasmine.clock().tick(1);
      await back;
      await settle();

      respond(joint, `?${DECEMBER}&joint=true`);
      expect(all('.views [aria-pressed=true]')).toEqual(['Joint account']);
    });

    it('shows the balance and what stayed, without what was invested', async () => {
      await openJoint();

      expect(text('.balance .amount')).toBe('Ft 1,234,567');
      expect(text('.balance .day')).toBe('Dec 14, 2026');
      expect(page.querySelector('.balance li')).toBeNull();
      expect(text('.figures h3')).toBe('Stayed on the account');
      expect(text('.figures .saved')).toBe('Ft 250,000');
      expect(all('.figures dl div')).toEqual(['Money in Ft 700,000', 'Money out Ft 450,000']);
      expect(page.querySelector('.rate')).toBeNull();
      expect(page.querySelector('.kind')).not.toBeNull();
      // there is nothing to choose
      expect(page.querySelector('.account')).toBeNull();
    });

    it('shows what the user and others paid in, for the period and the last months', async () => {
      await openJoint();

      expect(all('.contributions dl div')).toEqual(['By you Ft 400,000', 'By others Ft 200,000']);
      expect(all('.contributions li')).toEqual(['November 2026⚠ not completeBy you -Ft 50 By others Ft 100', 'December 2026By you Ft 400,000 By others Ft 200,000']);
      expect(links('.contributions')).toEqual(['Show the transactions /transactions?account=3']);
      expect(all('.sources li')).toEqual(['Paid in by you Ft 400,000', 'Paid in by others Ft 200,000', 'Salary Ft 100,000', 'Pets Ft 500']);
      expect(all('.uses li').at(-1)).toBe('Stayed on the account Ft 250,000');
    });

    it('lets one of several joint accounts be chosen', async () => {
      const several = {
        ...joint, withoutCategory: 2, accounts: [ours, holiday], balance: {
          amount: null, accounts: [{accountId: 3, day: '2026-12-14', amount: null, converted: null}, {accountId: 4, day: '2026-12-10', amount: 90.5, converted: null}]
        }
      } as unknown as Partial<typeof december>;
      await openJoint(undefined, several);

      expect(all('.account option')).toEqual(['All joint accounts', 'Ours (HUF)', 'Holiday (EUR)']);
      expect(page.querySelector('.balance .amount')).toBeNull();
      expect(all('.balance li')).toEqual(['Ours · Dec 14, 2026not known', 'Holiday · Dec 10, 2026 €90.50']);
      expect(text('.balance .unknown')).toContain('An OTP statement has no balance');
      // the list is of one account or of all, personal ones included
      const both = ['Show the transactions: Ours /transactions?account=3', 'Show the transactions: Holiday /transactions?account=4'];
      expect(links('.contributions')).toEqual(both);
      expect(links('.without-category')).toEqual(both.map(link => link.replace('?', '?withoutCategory=true&')));

      await enter('.account', '4');
      expect(router.url).toBe(`/cash-flow?${DECEMBER}&account=4&view=joint`);
      const foreign = {...several, balance: {amount: 36200, accounts: [{accountId: 4, day: '2026-12-10', amount: 90.5, converted: 36200}]}} as unknown as Partial<typeof december>;
      respond(foreign, `?${DECEMBER}&account=4&joint=true`);
      expect(text('.balance .amount')).toBe('Ft 36,200');
      expect(all('.balance li')).toEqual(['Holiday · Dec 10, 2026 €90.50 Ft 36,200']);
    });

    it('shows the subcategories in the way of the money, with links to the payments of the joint account', async () => {
      const home = {id: 40, name: 'Home', standard: null, fixed: false, amount: 300000, own: 100000, subcategories: [{id: 41, name: 'Garden', fixed: false, amount: 200000}]};
      await openJoint(undefined, {...joint, spending: [home] as unknown as typeof december.spending});
      await press('.way button');

      expect(all('.parts li')).toEqual(['Home › Garden Ft 200,000', 'Home › Without a subcategory Ft 100,000']);
      expect(links('.parts')).toEqual([`Home › Garden Ft 200,000 /cash-flow/category/41?${DECEMBER}&view=joint`]);
    });

    it('links to payments and transactions of the joint account', async () => {
      await openJoint(undefined, {...joint, withoutCategory: 2});

      expect(links('.spending')[0]).toBe(`Groceries /cash-flow/category/21?${DECEMBER}&view=joint`);
      // sorting out is for personal accounts
      expect(page.querySelector('.without-category a')!.getAttribute('href')).toBe('/transactions?withoutCategory=true&account=3');
    });

    it('says that its balance has the excluded ones, and links to them', async () => {
      await openJoint(undefined, {...joint, excluded: 2});

      expect(text('.excluded')).toContain('Excluded transactions still count in the balance');
      expect(text('.excluded')).not.toContain('net worth');
      expect(links('.excluded')).toEqual([`Show those of this period /transactions?excluded=true&${DECEMBER}&account=3`]);

      await open(`?${DECEMBER}&view=joint`);
      respond({...joint, excluded: 2, accounts: [ours, holiday]} as unknown as Partial<typeof december>, `?${DECEMBER}&joint=true`);
      expect(links('.excluded')).toEqual([`Show those of this period: Ours /transactions?excluded=true&${DECEMBER}&account=3`, `Show those of this period: Holiday /transactions?excluded=true&${DECEMBER}&account=4`]);
    });

    it('hides its amounts as well', async () => {
      await openJoint();
      await press('.hide');

      expect(page.querySelector('.balance')!.textContent).not.toMatch(/Ft|1,234/);
      expect(page.querySelector('.contributions')!.textContent).not.toMatch(/Ft|400,000/);
      expect(page.querySelectorAll('.contributions .hidden-amount')).toHaveSize(6);
    });

    it('shows the balance also if the period has no transactions', async () => {
      await openJoint(undefined, {...joint, transactions: 0});

      expect(text('.balance .amount')).toBe('Ft 1,234,567');
      expect(text('.empty')).toBe('There are no transactions in this period.');
    });

    it('goes back to the personal view if there is no joint account any more, or the view is not known', async () => {
      http.expectOne('/api/cashflow').flush(december);
      await open('?view=joint');
      http.expectOne('/api/cashflow?joint=true').flush(null, {status: 404, statusText: 'Not Found'});
      await settle();
      respond();
      expect(router.url).toBe('/cash-flow');
      expect(page.querySelector('.refused')).not.toBeNull();

      await open('?view=other');
      await settle();
      respond();
      expect(router.url).toBe('/cash-flow');
    });

    it('stays the view of joint accounts if only the account or the days of the address do not fit', async () => {
      http.expectOne('/api/cashflow').flush(december);
      await open(`?${DECEMBER}&account=9&view=joint`);
      http.expectOne(`/api/cashflow?${DECEMBER}&account=9&joint=true`).flush(null, {status: 404, statusText: 'Not Found'});
      await settle();
      respond(joint, '?joint=true');
      expect(router.url).toBe('/cash-flow?view=joint');
      expect(text('.refused')).toContain('of all joint accounts');

      await open('?from=never&to=2026-12-31&view=joint');
      await settle();
      respond(joint, '?joint=true');
      expect(router.url).toBe('/cash-flow?view=joint');
    });

    it('does nothing if the view that is shown is chosen again', async () => {
      respond(personal);
      await enter('.account', '1');
      respond(personal, `?${DECEMBER}&account=1`);
      await press('.views .personal');
      expect(router.url).toBe(`/cash-flow?${DECEMBER}&account=1`);

      await press('.views .joint');
      respond({...joint, accounts: [ours, holiday]}, `?${DECEMBER}&joint=true`);
      await enter('.account', '3');
      respond({...joint, accounts: [ours, holiday]}, `?${DECEMBER}&account=3&joint=true`);
      await press('.views .joint');
      expect(router.url).toBe(`/cash-flow?${DECEMBER}&account=3&view=joint`);
    });

    it('names the choice of the view for screen readers', () => {
      respond(personal);
      expect(text('fieldset.views legend')).toBe('Whose cash flow');
    });

    it('can be left or tried again after an error', async () => {
      spyOn(console, 'error');
      http.expectOne('/api/cashflow').flush(december);
      await open('?view=joint');
      http.expectOne('/api/cashflow?joint=true').flush(null, {status: 500, statusText: 'Server Error'});
      harness.detectChanges();

      expect(page.querySelector('.error')).not.toBeNull();
      expect(page.querySelector('.views .personal')).not.toBeNull();
      await press('.error button');
      respond(joint, '?joint=true');
      expect(page.querySelector('.balance')).not.toBeNull();
    });

    it('leads to it also without a personal account', () => {
      respond({...personal, accounts: [], transactions: 0});

      expect(page.querySelector('.empty a')!.getAttribute('href')).toBe('/transactions/upload');
      expect(page.querySelector('.views .joint')).not.toBeNull();
    });

    it('speaks Hungarian', async () => {
      await openJoint();
      setLanguage('hu');
      harness.detectChanges();

      expect(all('.views button')).toEqual(['Személyes', 'Közös számla']);
      expect(text('.balance h3')).toBe('Egyenleg');
      expect(text('.contributions h3')).toBe('Befizetések');
      expect(all('.contributions dt')).toEqual(['Te', 'Mások']);
      expect(all('.sources .name').slice(0, 2)).toEqual(['Te fizetted be', 'Mások fizették be']);
    });
  });
});
