import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { setLanguage } from '../../core/i18n/i18n';
import { Transaction } from '../services/statement.service';
import { TransactionsComponent } from './transactions.component';

describe('TransactionsComponent', () => {
  let fixture: ComponentFixture<TransactionsComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false, available: 100, inPockets: null, pockets: [{id: 5, name: 'Holiday', shared: false}]};
  const ours = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Ours', joint: true, available: 1, inPockets: null, pockets: []};
  const groceries = {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const pets = {id: 22, name: 'Pets', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const food = {id: 24, name: 'Food', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: 22};
  const investing = {id: 23, name: null, standard: 'INVESTING', type: 'INVESTING', fixed: false, transactions: 0, parentId: null};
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

  function respond(transactions: object[], more = false, found = transactions.length, categories: object[] = [groceries, pets, investing]) {
    http.expectOne('/api/bank-accounts').flush([everyday, ours]);
    http.expectOne('/api/categories').flush(categories);
    http.expectOne('/api/transactions?page=0').flush({transactions, more, found});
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

  /** Until the address and the screen agree. */
  async function settle() {
    await fixture.whenStable();
    fixture.detectChanges();
  }

  async function open(query: string) {
    await TestBed.inject(Router).navigateByUrl(`/${query}`);
    await settle();
  }

  async function enter(selector: string, value: string) {
    const input = page.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('change'));
    await settle();
  }

  function answer(url: string, transactions: object[], more = false, found = transactions.length) {
    http.expectOne(url).flush({transactions, more, found});
    fixture.detectChanges();
  }

  const address = () => TestBed.inject(Router).url;

  it('opens with the part of the list that a link asks for', async () => {
    respond([coffee, rent]);
    await open('?account=2&withoutCategory=true');
    answer('/api/transactions?page=0&account=2&withoutCategory=true', [rent]);

    expect(page.querySelector<HTMLInputElement>('.without-category')!.checked).toBeTrue();
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('2');
  });

  it('can show one account', async () => {
    respond([coffee, rent]);

    await enter('.account', '2');
    answer('/api/transactions?page=0&account=2', [rent]);

    expect(rows()).toHaveSize(1);
  });

  it('keeps the filters and the order in the address and in the next pages', async () => {
    respond([coffee, rent], false, 1234);
    expect(text('.found')).toBe('Transactions found: 1,234');

    await enter('.filters app-category-select select', '21');
    http.expectOne('/api/transactions?page=0&category=21');
    await enter('.direction', 'OUT');
    http.expectOne('/api/transactions?page=0&category=21&direction=OUT');
    await enter('.from', '2026-12-01');
    http.expectOne('/api/transactions?page=0&from=2026-12-01&category=21&direction=OUT');
    await enter('.to', '2026-12-31');
    http.expectOne('/api/transactions?page=0&from=2026-12-01&to=2026-12-31&category=21&direction=OUT');
    await enter('.smallest', '500');
    http.expectOne('/api/transactions?page=0&from=2026-12-01&to=2026-12-31&category=21&direction=OUT&smallest=500');
    await enter('.largest', '999.5');
    http.expectOne('/api/transactions?page=0&from=2026-12-01&to=2026-12-31&category=21&direction=OUT&smallest=500&largest=999.5');
    await enter('.sort', 'LARGEST');
    const all = 'from=2026-12-01&to=2026-12-31&category=21&direction=OUT&smallest=500&largest=999.5&sort=LARGEST';
    answer(`/api/transactions?page=0&${all}`, [coffee], true, 2);

    expect(address()).toBe(`/?${all}`);
    expect(text('.toggle')).toBe('Filters (6)');
    expect(text('.found')).toBe('Transactions found: 2');
    page.querySelector<HTMLButtonElement>('.more')!.click();
    answer(`/api/transactions?page=1&${all}`, [rent], false, 3);
    expect(rows()).toHaveSize(2);
    expect(text('.found')).toBe('Transactions found: 3');
  });

  it('says so if the days or amounts do not fit, and asks nothing', async () => {
    respond([coffee]);
    await open('?from=2026-12-05');
    answer('/api/transactions?page=0&from=2026-12-05', [coffee]);

    await enter('.to', '2026-12-04');
    expect(text('.filters [role=alert]')).toContain('first one not after the last one');
    await enter('.to', '');
    expect(page.querySelector('.filters [role=alert]')).toBeNull();
    await enter('.smallest', '-3');
    expect(text('.filters [role=alert]')).toContain('without a minus sign');
  });

  it('starts over when the address has something that cannot be shown', async () => {
    respond([coffee]);
    for (const wrong of ['?account=x', '?from=2026-02-30', '?from=2026-12-05&to=2026-12-04', '?sort=BEST', '?direction=UP', '?smallest=5&largest=4', '?largest=-1']) {
      await open(wrong);
      answer('/api/transactions?page=0', [coffee]);
      expect(address()).withContext(wrong).toBe('/');
      expect(page.querySelector('.refused')).withContext(wrong).not.toBeNull();
    }

    // an account that was deleted, and what only the server refuses
    const logged = spyOn(console, 'error');
    for (const [query, status] of [['account=9', 404], ['smallest=5', 400]] as const) {
      await open(`?${query}`);
      http.expectOne(`/api/transactions?page=0&${query}`).flush({error: 'refused'}, {status, statusText: 'x'});
      await settle();
      answer('/api/transactions?page=0', [coffee]);
      expect(text('.refused')).toContain('no longer fits');
      expect(logged.calls.mostRecent().args[1].status).toBe(status);
    }

    await enter('.account', '1');
    answer('/api/transactions?page=0&account=1', [coffee]);
    expect(page.querySelector('.refused')).toBeNull();
  });

  describe('with a text', () => {
    beforeEach(() => jasmine.clock().install());
    afterEach(() => {
      jasmine.clock().uninstall();
      setLanguage('en');
      localStorage.removeItem('language');
    });

    function type(text: string) {
      const input = page.querySelector<HTMLInputElement>('.search-text')!;
      input.value = text;
      input.dispatchEvent(new Event('input'));
      jasmine.clock().tick(300);
      fixture.detectChanges();
    }

    it('searches the names, and the categories by the names that are shown', () => {
      respond([coffee, rent]);
      type(' GROC\u00e9 ');
      const request = http.expectOne('/api/transactions/search?page=0');
      expect(request.request.method).toBe('POST');
      expect(request.request.body).toEqual({text: 'GROC\u00e9', categories: [21]});
      request.flush({transactions: [coffee], more: true, found: 101});
      fixture.detectChanges();
      expect(address()).not.toContain('GROC');

      click('.more');
      const more = http.expectOne('/api/transactions/search?page=1');
      expect(more.request.body.text).toBe('GROC\u00e9');
      more.flush({transactions: [rent], more: false, found: 101});
      fixture.detectChanges();
      expect(rows()).toHaveSize(2);

      setLanguage('hu');
      type('elelmi');
      expect(http.expectOne('/api/transactions/search?page=0').request.body.categories).toEqual([21]);
    });

    it('waits until the user stops typing and drops the answer to an earlier text', () => {
      respond([coffee]);
      const input = page.querySelector<HTMLInputElement>('.search-text')!;
      input.value = 'b';
      input.dispatchEvent(new Event('input'));
      jasmine.clock().tick(200);
      type('be');
      const earlier = http.expectOne('/api/transactions/search?page=0');
      type('bean');

      expect(earlier.cancelled).toBeTrue();
      http.expectOne('/api/transactions/search?page=0').flush({transactions: [], more: false, found: 0});
      fixture.detectChanges();
      expect(text('.empty')).toBe('No transaction fits your choices.');
      expect(text('.found')).toBe('Transactions found: 0');
    });

    it('adds the next page of what is shown while the user types something else', () => {
      respond([coffee], true);
      const input = page.querySelector<HTMLInputElement>('.search-text')!;
      input.value = 'bean';
      input.dispatchEvent(new Event('input'));
      click('.more');
      answer('/api/transactions?page=1', [rent]);
      jasmine.clock().tick(300);
      http.expectOne('/api/transactions/search?page=0');
    });

    it('asks again after a correction, because it may not be found any more', () => {
      respond([coffee]);
      type('bean');
      http.expectOne('/api/transactions/search?page=0').flush({transactions: [coffee], more: false, found: 1});
      fixture.detectChanges();
      correctFirst('22');
      click('.category-form .primary');
      http.expectOne('/api/transactions/10/category').flush({changed: [10]});

      http.expectOne('/api/transactions/search?page=0');
    });

    it('finds letters that are more than an accent in the names of categories', () => {
      http.expectOne('/api/bank-accounts').flush([everyday]);
      http.expectOne('/api/categories').flush([{...pets, id: 31, name: '\u0141\u00f3d\u017a'}, {...pets, id: 32, name: 'Sm\u00f8rrebr\u00f8d & \u00c6ble'}, {...pets, id: 33, name: '\u0110uro Gro\u00df'}]);
      answer('/api/transactions?page=0', [coffee]);

      for (const [text, category] of [['lodz', 31], ['smorrebrod & aeble', 32], ['duro gross', 33]] as const) {
        type(text);
        expect(http.expectOne('/api/transactions/search?page=0').request.body.categories).withContext(text).toEqual([category]);
      }
    });

    it('finds a category with its subcategories, and a subcategory by itself', () => {
      respond([coffee], false, 1, [groceries, pets, food]);
      for (const [text, categories] of [['pet', [22, 24]], ['food', [24]], ['pets › f', [24]]] as const) {
        type(text);
        expect(http.expectOne('/api/transactions/search?page=0').request.body.categories).withContext(text).toEqual([...categories]);
      }
    });

    it('clears the text when there is nothing else to clear', () => {
      respond([coffee]);
      expect(page.querySelector('.clear')!.getAttribute('aria-disabled')).toBe('true');
      click('.clear');
      type('bean');
      http.expectOne('/api/transactions/search?page=0');

      const clear = page.querySelector<HTMLButtonElement>('.clear')!;
      clear.focus();
      clear.click();
      answer('/api/transactions?page=0', [coffee]);
      expect(document.activeElement).toBe(clear);
      expect(page.querySelector<HTMLInputElement>('.search-text')!.value).toBe('');
    });
  });

  it('clears all choices with one button', async () => {
    respond([coffee]);
    await open('?account=2&sort=OLDEST&from=2026-12-01');
    answer('/api/transactions?page=0&account=2&from=2026-12-01&sort=OLDEST', []);
    expect(text('.empty')).toBe('No transaction fits your choices.');
    expect(text('.toggle')).toBe('Filters (2)');

    click('.clear');
    await settle();
    answer('/api/transactions?page=0', [coffee]);

    expect(address()).toBe('/');
    expect(page.querySelector<HTMLInputElement>('.from')!.value).toBe('');
    expect(page.querySelector<HTMLSelectElement>('.sort')!.value).toBe('NEWEST');
    expect(text('.toggle')).toBe('Filters');
  });

  it('builds the next choice on the last one, also before the address has it', async () => {
    respond([coffee]);
    for (const [selector, value] of [['.account', '2'], ['.direction', 'OUT']]) {
      const select = page.querySelector<HTMLSelectElement>(selector)!;
      select.value = value;
      select.dispatchEvent(new Event('change'));
      fixture.detectChanges();
    }
    await settle();

    answer('/api/transactions?page=0&account=2&direction=OUT', [rent]);
    expect(address()).toBe('/?account=2&direction=OUT');
  });

  it('clears a choice that is not in the address yet', async () => {
    respond([coffee]);
    const select = page.querySelector<HTMLSelectElement>('.account')!;
    select.value = '2';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    click('.clear');
    await settle();

    answer('/api/transactions?page=0', [coffee]);
    expect(address()).toBe('/');
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('');
  });

  it('forgets the text too when it starts over', async () => {
    respond([coffee]);
    fixture.componentInstance.text = 'bean';
    await open('?account=x');

    answer('/api/transactions?page=0', [coffee]);
    expect(page.querySelector<HTMLInputElement>('.search-text')!.value).toBe('');
  });

  it('shows the filters of the address again after going back', async () => {
    TestBed.inject(Router).setUpLocationChangeListener();
    respond([coffee]);
    await open('?account=2');
    answer('/api/transactions?page=0&account=2', []);
    expect(text('.empty')).toBe('No transaction fits your choices.');
    await open('?account=1');
    answer('/api/transactions?page=0&account=1', [coffee]);

    TestBed.inject(Location).back();
    await new Promise(resolve => setTimeout(resolve));
    await settle();
    answer('/api/transactions?page=0&account=2', []);
    expect(page.querySelector<HTMLSelectElement>('.account')!.value).toBe('2');
  });

  describe('with a category', () => {
    async function withPets(transaction: object) {
      respond([transaction]);
      await enter('.filters app-category-select select', '22');
      answer('/api/transactions?page=0&category=22', [transaction]);
    }

    it('can show all categories again', async () => {
      await withPets(coffee);
      await enter('.filters app-category-select select', '');
      answer('/api/transactions?page=0', [coffee, rent]);
      expect(address()).toBe('/');
    });

    it('asks again after the category was corrected', async () => {
      await withPets({...coffee, categoryId: 22});
      correctFirst('21');
      click('.category-form .primary');
      http.expectOne('/api/transactions/10/category').flush({changed: [10]});
      answer('/api/transactions?page=0&category=22', []);
      expect(text('.empty')).toBe('No transaction fits your choices.');
    });

    it('asks again after the user said who paid money in', async () => {
      await withPets({...paidIn, categoryId: 22, contribution: 'NONE'});
      click('.mark.others');
      http.expectOne('/api/transactions/20/contribution').flush(paidIn);
      answer('/api/transactions?page=0&category=22', []);
      expect(page.querySelector('.transaction')).toBeNull();
    });

    it('asks again after the pocket was corrected', async () => {
      await withPets(added);
      click('.edit');
      click('.correction .primary');
      http.expectOne('/api/transactions/13/pocket').flush(null);
      http.expectOne('/api/bank-accounts').flush([everyday, ours]);
      answer('/api/transactions?page=0&category=22', []);
      expect(page.querySelector('.transaction')).toBeNull();
    });
  });

  it('folds the filters, and every one of them has a name', () => {
    respond([coffee]);
    const toggle = page.querySelector('.toggle')!;
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    click('.toggle');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(page.querySelector(`#${toggle.getAttribute('aria-controls')}`)!.classList).toContain('open');

    const inputs = Array.from(page.querySelectorAll<HTMLInputElement>('.filters input, .filters select'));
    expect(inputs).toHaveSize(11);
    expect(inputs.every(({labels, ariaLabel}) => !!ariaLabel || !!labels?.[0]?.textContent?.trim())).toBeTrue();
  });

  it('adds the next page on request', () => {
    respond([coffee], true);

    page.querySelector<HTMLButtonElement>('.more')!.click();
    http.expectOne('/api/transactions?page=1').flush({transactions: [rent], more: false, found: 1});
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

  it('shows a subcategory with its category, in the colour of that one, also where it is chosen', () => {
    respond([{...coffee, categoryId: 24}, {...coffee, id: 14, categoryId: 22}], false, 2, [groceries, pets, food, investing]);
    const labels = Array.from(page.querySelectorAll<HTMLElement>('.category app-category-label'));
    expect(labels.map(label => label.textContent)).toEqual(['Pets › Food', 'Pets']);
    expect(labels[0].style.getPropertyValue('--hue')).toBe(labels[1].style.getPropertyValue('--hue'));

    click('.edit-category');
    const select = page.querySelector<HTMLSelectElement>('.category-form select')!;
    expect(Array.from(select.querySelector('optgroup')!.children, option => option.textContent)).toEqual(['Groceries', 'Pets', 'Pets › Food']);
    expect(select.selectedOptions[0].textContent).toBe('Pets › Food');
    expect(select.style.getPropertyValue('--hue')).toBe(labels[1].style.getPropertyValue('--hue'));
  });

  it('asks where an investment went for a subcategory too', () => {
    respond([coffee], false, 1, [investing, {...food, id: 25, name: 'Pension', type: 'INVESTING', parentId: 23}]);
    correctFirst('25');
    expect(page.querySelector('.category-form .invested-in')).not.toBeNull();
    expect(page.querySelector<HTMLButtonElement>('.category-form .primary')!.disabled).toBeTrue();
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

  it('can list only those that need a category, and starts over after each correction', async () => {
    respond([coffee, rent]);
    click('.without-category');
    await settle();
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [coffee], more: true, found: 1});
    fixture.detectChanges();
    expect(rows()).toHaveSize(1);

    correctFirst('21');
    click('.category-form .primary');
    http.expectOne('/api/transactions/10/category').flush({changed: [10]});
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [], more: false, found: 0});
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
    http.expectOne('/api/transactions?page=0').flush({transactions: [rent], more: false, found: 1});
    fixture.detectChanges();
    expect(rows()[0]).toContain('No category');
  });

  it('keeps the list where it is, with all its pages, while it is loaded again after a correction', () => {
    const pair = {type: 'OWN_TRANSFER', accountName: 'Ours', day: '2026-12-01', transactionId: 11, row: null};
    respond([{...coffee, pair}], true, 2);
    page.querySelector<HTMLButtonElement>('.more')!.click();
    http.expectOne('/api/transactions?page=1').flush({transactions: [rent], more: false, found: 2});
    fixture.detectChanges();
    const second = page.querySelectorAll('.transaction')[1];

    page.querySelector<HTMLButtonElement>('.undo-pair')!.click();
    http.expectOne('/api/transactions/10/pair').flush(null);
    fixture.detectChanges();

    expect(page.querySelector('mat-spinner')).toBeNull();
    expect(rows()).toHaveSize(2);
    expect(Array.from(page.querySelectorAll<HTMLButtonElement>('.transaction button')).every(({disabled}) => disabled)).toBeTrue();
    http.expectOne('/api/transactions?page=0').flush({transactions: [coffee], more: true, found: 2});
    http.expectOne('/api/transactions?page=1').flush({transactions: [rent], more: false, found: 2});
    fixture.detectChanges();
    expect(page.querySelectorAll('.transaction')[1]).withContext('the same row').toBe(second);
    expect(page.querySelector('.undo-pair')).toBeNull();
    expect(page.querySelector<HTMLButtonElement>('.exclude')!.disabled).toBeFalse();
  });

  it('keeps its height while another choice is loaded, so that the page does not jump', async () => {
    respond(Array.from({length: 30}, (_, id) => ({...coffee, id})));
    const main = page.querySelector('main')!;
    const before = main.offsetHeight;

    await open('?account=1');
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    expect(main.offsetHeight).toBe(before);

    http.expectOne('/api/transactions?page=0&account=1').flush({transactions: [coffee], more: false, found: 1});
    fixture.detectChanges();
    expect(main.offsetHeight).toBeLessThan(before);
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
    http.expectOne('/api/transactions?page=0').flush({transactions: [{...paidIn, categoryId: 21, contribution: 'NONE'}], more: false, found: 1});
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

  it('can list only the excluded ones, also from a link, and starts over when one is included again', async () => {
    respond([coffee, rent]);
    await open('?excluded=true');
    http.expectOne('/api/transactions?page=0&excluded=true').flush({transactions: [{...coffee, excluded: true}], more: false, found: 1});
    fixture.detectChanges();
    expect(page.querySelector<HTMLInputElement>('.only-excluded')!.checked).toBeTrue();

    click('.exclude');
    http.expectOne('/api/transactions/10/excluded').flush(coffee);
    http.expectOne('/api/transactions?page=0&excluded=true').flush({transactions: [], more: false, found: 0});
    fixture.detectChanges();
    expect(text('.empty')).toBe('No transaction fits your choices.');

    click('.only-excluded');
    await settle();
    http.expectOne('/api/transactions?page=0').flush({transactions: [coffee], more: false, found: 1});
    fixture.detectChanges();
    expect(rows()).toHaveSize(1);
  });

  it('combines the excluded ones with the other filters, and clears them together', async () => {
    respond([coffee]);
    await open('?account=2&from=2026-12-01&to=2026-12-31&excluded=true');
    answer('/api/transactions?page=0&account=2&from=2026-12-01&to=2026-12-31&excluded=true', [{...coffee, excluded: true}]);
    expect(text('.toggle')).toBe('Filters (4)');

    click('.clear');
    await settle();
    answer('/api/transactions?page=0', [coffee]);
    expect(page.querySelector<HTMLInputElement>('.only-excluded')!.checked).toBeFalse();
  });

  it('keeps the list after excluding one that still belongs there', async () => {
    respond([coffee]);
    await open('?category=21&sort=LARGEST');
    answer('/api/transactions?page=0&category=21&sort=LARGEST', [{...coffee, categoryId: 21}], true, 101);

    click('.exclude');
    http.expectOne('/api/transactions/10/excluded').flush({...coffee, categoryId: 21, excluded: true});
    fixture.detectChanges();

    expect(text('.exclude')).toBe('Include');
    expect(text('.found')).toBe('Transactions found: 101');
  });

  it('starts over after excluding one of those that need a category', async () => {
    respond([coffee, rent]);
    click('.without-category');
    await settle();
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [coffee], more: false, found: 1});
    fixture.detectChanges();

    click('.exclude');
    http.expectOne('/api/transactions/10/excluded').flush({...coffee, excluded: true});
    http.expectOne('/api/transactions?page=0&withoutCategory=true').flush({transactions: [], more: false, found: 0});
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

  describe('with a split bill', () => {
    const bill = {transactionId: 10, day: '2026-12-02', kind: 'CARD', shop: 'Bean Cafe', partner: null, amount: -900};
    const payment = {...coffee, categoryId: 21};
    const money = {...coffee, id: 30, day: '2026-12-05', kind: 'TRANSFER', shop: null, partner: 'I*** F***', amount: 450, rememberedBy: 'PARTNER_RECEIVED'};

    function respondWith(transactions: object[], suggestedPayments: object) {
      http.expectOne('/api/bank-accounts').flush([everyday, ours]);
      http.expectOne('/api/categories').flush([groceries, pets, investing]);
      http.expectOne('/api/transactions?page=0').flush({transactions, more: false, found: transactions.length, suggestedPayments});
      fixture.detectChanges();
    }

    it('suggests the payment and links the two once the user confirms it', () => {
      respondWith([money, payment], {30: [bill]});
      expect(text('.suggestion p')).toBe('Probably paid back for Bean Cafe · Dec 2, 2026 · Ft 900.00');
      expect(rows()[1]).not.toContain('aid back');

      click('.confirm');
      const request = http.expectOne('/api/transactions/30/paid-back-for');
      expect(request.request.method).toBe('PUT');
      expect(request.request.body).toEqual({paymentId: 10});
      request.flush(null);
      answer('/api/transactions?page=0', [{...money, categoryId: 21, rememberedBy: null, paidBackFor: bill}, {...payment, paidBack: 450}]);

      expect(rows()[0]).toContain('Paid back for Bean Cafe · Dec 2, 2026 · Ft 900.00');
      expect(rows()[0]).toContain('Groceries');
      expect(rows()[1]).toContain('Paid back: Ft 450.00 · Your own part: Ft 450.00');
      expect(page.querySelector('.suggestion')).toBeNull();
      // it has the category of the payment
      expect(page.querySelectorAll('.edit-category')).toHaveSize(1);
    });

    it('says nothing of a missing category if the payment has none', () => {
      respondWith([{...money, paidBackFor: bill}, coffee], {});
      expect(rows()[0]).not.toContain('No category');
      expect(rows()[1]).toContain('No category');
    });

    it('asks again when the rest of the bill changes too', () => {
      const linked = {...money, categoryId: 21, paidBackFor: bill};
      const paid = {...payment, paidBack: 450};
      respondWith([linked, paid], {});

      for (const [row, id] of [[0, 30], [1, 10]]) {
        page.querySelectorAll<HTMLElement>('.exclude')[row].click();
        http.expectOne(`/api/transactions/${id}/excluded`).flush({...linked, excluded: true});
        answer('/api/transactions?page=0', [linked, paid]);
      }

      correctFirst('22');
      click('.category-form .primary');
      http.expectOne('/api/transactions/10/category').flush({changed: [10]});
      answer('/api/transactions?page=0', [{...linked, categoryId: 22}, {...paid, categoryId: 22}]);
      expect(rows()[0]).toContain('Pets');
    });

    it('asks again when the category changes of a payment on another page', () => {
      const another = {...coffee, id: 40};
      respondWith([{...money, categoryId: 21, paidBackFor: bill}, another], {});
      correctFirst('22');
      click('.category-form .primary');
      http.expectOne('/api/transactions/40/category').flush({changed: [40, 10]});
      answer('/api/transactions?page=0', [{...money, categoryId: 22, paidBackFor: bill}, {...another, categoryId: 22}]);
      expect(rows()[0]).toContain('Pets');
    });

    it('takes the suggestions of the next page too', () => {
      respond([money], true);
      click('.more');
      http.expectOne('/api/transactions?page=1').flush({transactions: [{...money, id: 31}], more: false, found: 2, suggestedPayments: {31: [bill]}});
      fixture.detectChanges();
      expect(page.querySelectorAll('.transaction')[1].querySelector('.suggestion')).not.toBeNull();
    });

    it('suggests nothing any more once the user gives the money a category or says that it is no split bill', () => {
      respondWith([money, {...money, id: 31}], {30: [bill], 31: [bill]});
      correctFirst('21');
      click('.category-form .primary');
      http.expectOne('/api/transactions/30/category').flush({changed: [30]});
      fixture.detectChanges();
      expect(page.querySelectorAll('.suggestion')).toHaveSize(1);

      click('.decline');
      http.expectOne('/api/transactions/31/split-declined').flush(null);
      fixture.detectChanges();
      expect(page.querySelector('.suggestion')).toBeNull();
      expect(page.querySelectorAll<HTMLButtonElement>('.choose')[1].disabled).toBeFalse();
    });

    it('still suggests the payment when the category is remembered for the person', () => {
      respondWith([money], {30: [bill]});
      correctFirst('21');
      click('.all-same');
      click('.category-form .primary');
      http.expectOne('/api/transactions/30/category').flush({changed: [30]});
      fixture.detectChanges();
      expect(rows()[0]).toContain('Groceries');
      expect(page.querySelector('.suggestion')).not.toBeNull();
    });
  });
});
