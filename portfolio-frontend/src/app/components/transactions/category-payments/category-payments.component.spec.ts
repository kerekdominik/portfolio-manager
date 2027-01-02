import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { setLanguage } from '../../../core/i18n/i18n';
import { CategoryPayments, SubcategoryAmount } from '../../services/cash-flow.service';
import { CategoryPaymentsComponent } from './category-payments.component';

@Component({standalone: true, template: ''})
class ElsewhereComponent {}

describe('CategoryPaymentsComponent', () => {
  let harness: RouterTestingHarness;
  let http: HttpTestingController;
  let page: HTMLElement;

  const DECEMBER = 'from=2026-12-01&to=2026-12-31';
  const groceries = {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const shopping = {id: 22, name: null, standard: 'SHOPPING', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const market = {
    converted: -2500 as number | null,
    transaction: {
      id: 10, day: '2026-12-02', startedAt: '2026-12-02T08:14:00', balanceAfter: 9100, kind: 'CARD', shop: 'Corner Market' as string | null, partner: null, amount: -2500, fee: 30,
      currency: 'HUF', accountName: 'Everyday', inPockets: false, move: null, pocket: null, madeByOther: false, confirmed: false, categoryId: 21,
      rememberedBy: 'SHOP', decideEachTime: false, investedIn: null, pair: null as object | null, missingSide: null, excluded: false,
      paidBackFor: null as object | null, paidBack: null as number | null
    }
  };
  const abroad = {converted: -4000, transaction: {...market.transaction, id: 11, shop: 'Night Market', amount: -10.5, fee: 0, currency: 'EUR', accountName: 'Euros'}};
  const december = {
    from: '2026-12-01', to: '2026-12-31', currency: 'HUF', accountName: null as string | null,
    category: {id: 21, name: null, standard: 'GROCERIES', fixed: false, amount: 6500, own: 6500, subcategories: [] as SubcategoryAmount[]},
    subcategory: null as SubcategoryAmount | null,
    usual: {months: ['2026-09', '2026-11'], amount: 5000} as CategoryPayments['usual'],
    months: [{month: '2026-11', amount: 13000, complete: true, leftOut: 0}, {month: '2026-12', amount: 6500, complete: false, leftOut: 1}],
    incomplete: [] as CategoryPayments['incomplete'], withoutRate: 0, oldRateDay: null as string | null, payments: [abroad, market], more: false
  };

  beforeEach(async () => {
    localStorage.removeItem('amountsHidden');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([
        {path: 'elsewhere', component: ElsewhereComponent}, {path: 'cash-flow/category/:id', component: CategoryPaymentsComponent}
      ])]
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => {
    setLanguage('en');
    localStorage.removeItem('language');
    localStorage.removeItem('amountsHidden');
    http.verify();
  });

  async function open(query = `?${DECEMBER}`): Promise<void> {
    await harness.navigateByUrl('/elsewhere');
    await harness.navigateByUrl(`/cash-flow/category/21${query}`);
    page = harness.routeNativeElement!;
  }

  function answer(found: Partial<typeof december> = {}, query = DECEMBER, number = 0): void {
    http.expectOne(`/api/cashflow/categories/21?${query ? query + '&' : ''}page=${number}`).flush({...december, ...found});
    harness.detectChanges();
  }

  function respond(found: Partial<typeof december> = {}, query = DECEMBER): void {
    http.expectOne('/api/categories').flush([groceries, shopping]);
    answer(found, query);
  }

  const clean = (element: Element | null) => element?.textContent?.replace(/\s+/g, ' ').trim();
  const text = (selector: string) => clean(page.querySelector(selector));
  const all = (selector: string) => Array.from(page.querySelectorAll(selector), clean);

  function press(selector: string): void {
    page.querySelector<HTMLElement>(selector)!.click();
    harness.detectChanges();
  }

  function correctFirst(category: string): void {
    press('.edit-category');
    const select = page.querySelector<HTMLSelectElement>('.category-form select')!;
    select.value = category;
    select.dispatchEvent(new Event('change'));
    harness.detectChanges();
  }

  it('shows the total, how it differs from the average, and the last months', async () => {
    await open();
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond();

    expect(text('h1')).toBe('Groceries');
    expect(text('h2')).toBe('December 2026 · All accounts');
    expect(text('.total')).toBe('Ft 6,500');
    expect(text('.difference')).toBe('+Ft 1,500 · usually Ft 5,000');
    expect(text('.compared')).toBe('Compared with the average of September 2026, November 2026.');
    expect(all('.months li')).toEqual(['November 2026 Ft 13,000', 'December 2026⚠ not complete⚠ 1 transaction left out Ft 6,500']);
    expect(Array.from(page.querySelectorAll<HTMLElement>('.months .track span'), bar => bar.style.width)).toEqual(['100%', '50%']);
  });

  it('says why there is no difference from the average', async () => {
    await open();
    respond({usual: null});
    expect(page.querySelector('.difference')).toBeNull();
    expect(text('.compared')).toBe('None of the three months before has all statements, so there is nothing to compare with.');

    await open('?from=2026-10-01&to=2026-12-31');
    respond({from: '2026-10-01', usual: null}, 'from=2026-10-01&to=2026-12-31');
    expect(text('h2')).toBe('Q4 2026 · All accounts');
    expect(text('.compared')).toBe('Only a single month is compared with the months before.');
  });

  it('says that the period is not complete and that an old exchange rate was used', async () => {
    await open();
    respond({incomplete: [{accountName: 'Everyday', months: ['2026-12']}], oldRateDay: '2026-12-02'});
    expect(text('.incomplete')).toBe('⚠ December 2026: not complete, data of Everyday is missing.');
    expect(text('.old-rate')).toBe('⚠ The last known exchange rate is from Dec 2, 2026. Later amounts are converted at it.');
  });

  it('lists each payment as the transactions do, also in the main currency', async () => {
    await open();
    respond();

    const [foreign, own] = all('.transaction');
    expect(foreign).toContain('Night Market');
    expect(foreign).toContain('-€10.50 -Ft 4,000');
    expect(own).toContain('Corner Market');
    expect(own).toContain('Dec 2, 2026 · Everyday');
    expect(own).toContain('Card payment · At 8:14 AM · Fee Ft 30.00 · Balance after Ft 9,100.00');
    expect(own!.match(/Ft 2,500/g)).toHaveSize(1);
    expect(page.querySelector('.without-rate')).toBeNull();
  });

  it('says which payments are not in the total', async () => {
    await open();
    respond({withoutRate: 1, payments: [{...abroad, converted: null} as unknown as typeof abroad, market]});

    expect(text('.without-rate')).toContain('1 payment is not in the total');
    expect(all('.transaction')[0]).toContain('No exchange rate, not in the total');
  });

  it('leads back to the cash flow of the same period and account', async () => {
    await open(`?${DECEMBER}&account=1`);
    respond({accountName: 'Everyday'}, `${DECEMBER}&account=1`);

    expect(text('h2')).toBe('December 2026 · Everyday');
    expect(page.querySelector('.back')!.getAttribute('href')).toBe(`/cash-flow?${DECEMBER}&account=1`);
  });

  it('shows the month of the newest data without days in the address', async () => {
    await open('');
    respond({}, '');

    expect(page.querySelector('.back')!.getAttribute('href')).toBe(`/cash-flow?${DECEMBER}`);
  });

  it('corrects a category, also for all of the shop, and loads the figures again', async () => {
    await open();
    respond();
    correctFirst('22');
    expect(text('.category-form')).toContain('Also for all others of this shop, past and future');
    press('.all-same');
    press('.category-form .primary');
    const request = http.expectOne('/api/transactions/11/category');
    expect(request.request.body).toEqual({categoryId: 22, all: true, investedIn: null});
    request.flush({changed: [11]});
    harness.detectChanges();
    // the list stays where it is until the new figures are there
    expect(all('.transaction')).toHaveSize(2);
    expect(page.querySelector<HTMLButtonElement>('.category-form .primary')!.disabled).toBeTrue();

    answer({category: {...december.category, amount: 2500}, payments: [market]});
    expect(text('.total')).toBe('Ft 2,500');
    expect(all('.transaction')).toHaveSize(1);
    expect(page.querySelector('.category-form')).toBeNull();

    correctFirst('22');
    press('.category-form .primary');
    http.expectOne('/api/transactions/10/category').flush({changed: [10]});
    answer({category: {...december.category, amount: 0}, payments: []});
    expect(text('.empty')).toBe('There are no payments of this category in this period.');
    expect(text('.total')).toBe('Ft 0');
  });

  it('keeps the form when the category could not be saved', async () => {
    await open();
    respond();
    correctFirst('22');
    press('.category-form .primary');
    http.expectOne('/api/transactions/11/category').flush(null, {status: 500, statusText: 'x'});
    harness.detectChanges();

    expect(text('.category-form [role=alert]')).toContain('could not be saved');
    expect(all('.transaction')).toHaveSize(2);
    press('.category-form button[type=button]');
    expect(page.querySelector('.category-form')).toBeNull();
  });

  it('excludes a payment from the total and keeps it in the list, to include it again', async () => {
    await open();
    respond();
    press('.exclude');
    const request = http.expectOne('/api/transactions/11/excluded');
    expect(request.request.body).toEqual({excluded: true});
    request.flush({...abroad.transaction, excluded: true});
    harness.detectChanges();
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeTrue();

    answer({category: {...december.category, amount: 2500}, payments: [{...abroad, transaction: {...abroad.transaction, excluded: true}}, market]});
    expect(text('.total')).toBe('Ft 2,500');
    expect(all('.transaction')[0]).toContain('Excluded from the figures');
    expect(page.querySelectorAll('.numbers.excluded')).toHaveSize(1);
    expect(all('.exclude')).toEqual(['Include', 'Exclude']);

    press('.exclude');
    http.expectOne('/api/transactions/11/excluded').flush(null, {status: 500, statusText: 'x'});
    harness.detectChanges();
    expect(clean(page.querySelector('.transaction [role=alert]'))).toContain('could not be saved');
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeFalse();

    press('.edit-category');
    expect(page.querySelector('.transaction [role=alert]')).toBeNull();
    press('.exclude');
    expect(page.querySelector('.category-form')).toBeNull();
    http.expectOne('/api/transactions/11/excluded').flush(null, {status: 500, statusText: 'x'});
  });

  it('does not offer to correct a transfer between own accounts', async () => {
    await open();
    respond({payments: [{...market, transaction: {...market.transaction, shop: null as unknown as string, kind: 'TRANSFER', pair: {type: 'JOINT_ACCOUNT', accountName: 'Ours', day: '2026-12-02', transactionId: 99, row: null}}}]});

    expect(all('.transaction')[0]).toContain('To the joint account Ours');
    expect(page.querySelector('.edit-category')).toBeNull();
  });

  it('adds the next page, and loads as many again after a correction', async () => {
    const logged = spyOn(console, 'error');
    await open();
    respond({payments: [abroad], more: true});
    press('.more');
    http.expectOne(`/api/cashflow/categories/21?${DECEMBER}&page=1`).flush(null, {status: 500, statusText: 'x'});
    harness.detectChanges();
    expect(logged).toHaveBeenCalled();
    expect(all('.transaction')).toHaveSize(1);
    expect(text('.failure')).toContain('could not be loaded');

    press('.more');
    answer({payments: [market]}, DECEMBER, 1);
    expect(all('.transaction')).toHaveSize(2);
    expect(page.querySelector('.more')).toBeNull();

    correctFirst('22');
    press('.category-form .primary');
    http.expectOne('/api/transactions/11/category').flush({changed: [11]});
    answer({payments: [market], more: false}, DECEMBER, 0);
    answer({payments: [], more: false}, DECEMBER, 1);
    expect(all('.transaction')).toHaveSize(1);
    expect(page.querySelector('.more')).toBeNull();
  });

  it('hides every amount, for screen readers too, and remembers it', async () => {
    await open();
    respond();
    press('.hide');

    expect(text('.hide')).toBe('Show amounts');
    const shown = Array.from(page.querySelectorAll('.card'), card => card.textContent).join('');
    expect(shown).not.toMatch(/Ft|€|\d,\d{3}/);
    expect(shown).toContain('Corner Market');
    expect(page.querySelectorAll('.transaction .hidden-amount')).toHaveSize(3);
    expect(localStorage.getItem('amountsHidden')).toBe('true');
  });

  it('can try again after an error', async () => {
    spyOn(console, 'error');
    await open();
    http.expectOne(`/api/cashflow/categories/21?${DECEMBER}&page=0`).flush(null, {status: 404, statusText: 'Not Found'});
    expect(http.expectOne('/api/categories').cancelled).toBeTrue();
    harness.detectChanges();
    expect(text('.error')).toContain('could not be loaded');
    expect(page.querySelector('.back')!.getAttribute('href')).toBe(`/cash-flow?${DECEMBER}`);

    press('.error button');
    respond();
    expect(text('.total')).toBe('Ft 6,500');
  });

  it('changes its language at once', async () => {
    await open();
    respond({withoutRate: 2});
    setLanguage('hu');
    harness.detectChanges();

    expect(text('h1')).toBe('Élelmiszer');
    expect(text('h2')).toBe('2026. december · Minden számla');
    expect(text('.without-rate')).toContain('2 fizetés nincs benne az összegben');
    expect(text('.difference')).toContain('általában');
    expect(text('.back')).toBe('Vissza a pénzforgalomhoz');
  });

  it('fits a phone of 360 px', async () => {
    await open();
    page.style.cssText = 'display: block; width: 360px';
    const long = {...abroad, converted: -12345678, transaction: {...abroad.transaction, shop: 'S'.repeat(100), accountName: 'A'.repeat(100), amount: -12345678.55}};
    respond({
      accountName: 'A'.repeat(100), category: {id: 21, name: 'P'.repeat(50), standard: null, fixed: false, amount: -12345678} as unknown as typeof december.category,
      usual: {months: ['2026-07', '2026-09', '2026-11'], amount: 12345678}, payments: [long]
    });
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
    press('.edit-category');
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });

  it('shows those of the joint account and leads back to it', async () => {
    await open(`?${DECEMBER}&view=joint`);
    respond({}, `${DECEMBER}&joint=true`);

    expect(text('h2')).toBe('December 2026 · All joint accounts');
    expect(page.querySelector('.back')!.getAttribute('href')).toBe(`/cash-flow?${DECEMBER}&view=joint`);
  });

  it('shows a split bill, and loads the figures again when a link is undone', async () => {
    const bill = {transactionId: 10, day: '2026-12-02', kind: 'CARD', shop: 'Corner Market', partner: null, amount: -2500};
    const money = {...market.transaction, id: 12, kind: 'TRANSFER', shop: null, amount: 1000, fee: 0, paidBackFor: bill};
    await open();
    respond({payments: [{converted: 1000, transaction: money}, {converted: -2500, transaction: {...market.transaction, paidBack: 1000}}]});
    const rows = all('.transaction');
    expect(rows[0]).toContain('Paid back for Corner Market · Dec 2, 2026 · Ft 2,500.00');
    expect(rows[1]).toContain('Paid back: Ft 1,000.00 · Your own part: Ft 1,500.00');
    expect(page.querySelectorAll('.edit-category')).toHaveSize(1);

    press('.hide');
    expect(all('.transaction').join()).not.toMatch(/Ft/);
    expect(all('.transaction')[0]).toContain('Paid back for Corner Market · Dec 2, 2026');

    press('.unlink');
    const request = http.expectOne('/api/transactions/12/paid-back-for');
    expect(request.request.method).toBe('DELETE');
    request.flush(null);
    harness.detectChanges();
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeTrue();
    answer();
    expect(all('.transaction')).toHaveSize(2);
    expect(page.querySelector('.unlink')).toBeNull();
  });
});
