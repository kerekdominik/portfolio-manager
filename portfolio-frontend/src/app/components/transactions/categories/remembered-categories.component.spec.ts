import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Category } from '../../services/category.service';
import { RememberedCategoriesComponent } from './remembered-categories.component';

describe('RememberedCategoriesComponent', () => {
  let fixture: ComponentFixture<RememberedCategoriesComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;
  let changes: number;

  const categories: Category[] = [
    {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 2, parentId: null},
    {id: 22, name: 'Coffee', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: 21},
    {id: 23, name: null, standard: 'INVESTING', type: 'INVESTING', fixed: false, transactions: 0, parentId: null}
  ];
  const cafe = {
    id: 1, rememberedBy: 'SHOP', shop: 'Bean Cafe', partner: null, kind: null, categoryId: 21, investedIn: null, decideEachTime: false,
    transactions: 2, lastDay: '2026-12-02', lastAmount: -900, lastCurrency: 'HUF'
  };
  const broker = {...cafe, id: 2, rememberedBy: 'PARTNER_SENT', shop: null, categoryId: 23, investedIn: 'IBKR', transactions: 1};
  const unsure = {...cafe, id: 3, shop: 'Everything Shop', categoryId: null, decideEachTime: true, transactions: 0, lastDay: null, lastAmount: null, lastCurrency: null};
  const fees = {...cafe, id: 4, rememberedBy: 'KIND', shop: null, kind: 'FEE'};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RememberedCategoriesComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();
    fixture = TestBed.createComponent(RememberedCategoriesComponent);
    fixture.componentInstance.categories = categories;
    changes = 0;
    fixture.componentInstance.changed.subscribe(() => changes++);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function respond(...remembered: object[]) {
    http.expectOne('/api/remembered-categories').flush(remembered);
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll('.remembered'), row =>
    Array.from(row.querySelectorAll('.who > *'), part => part.textContent!.replace(/\s+/g, ' ').trim()).join(' '));
  const press = (selector: string) => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  it('lists what is remembered, also what is decided each time', () => {
    respond(cafe, broker, unsure, fees);

    expect(rows()[0]).toContain('Bean Cafe Groceries 2 transactions · last one Dec 2, 2026, -Ft 900.00');
    expect(rows()[1]).toContain('Sent to a person or company Investing · IBKR 1 transaction');
    expect(rows()[2]).toContain('Everything Shop Decide each time 0 transactions');
    expect(rows()[3]).toContain('Bank fee');
  });

  it('shows a subcategory with its category, in the colour of that one', () => {
    respond({...cafe, categoryId: 22});
    const label = page.querySelector<HTMLElement>('.remembered app-category-label')!;
    expect(label.textContent).toBe('Groceries › Coffee');
    expect(label.style.getPropertyValue('--hue')).toBe('85');
  });

  it('changes a category', () => {
    respond(cafe);
    press('.change');
    const select = page.querySelector<HTMLSelectElement>('select')!;
    expect(select.value).toBe('21');
    select.value = '23';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(page.querySelector<HTMLButtonElement>('.primary')!.disabled).toBeTrue();
    const place = page.querySelector<HTMLSelectElement>('.invested-in')!;
    place.value = 'MANUAL';
    place.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    press('.primary');

    const request = http.expectOne('/api/remembered-categories/1');
    expect(request.request.body).toEqual({categoryId: 23, investedIn: 'MANUAL'});
    request.flush(null);
    respond({...cafe, categoryId: 23, investedIn: 'MANUAL'});
    expect(rows()[0]).toContain('Investing · Manual');
    expect(changes).toBe(1);
  });

  it('can be decided each time from now on, but not for a kind', () => {
    respond(cafe, fees);
    page.querySelectorAll<HTMLElement>('.change')[1].click();
    fixture.detectChanges();
    expect(page.querySelector('.each-time')).toBeNull();
    press('.change');
    press('.each-time');
    const request = http.expectOne('/api/remembered-categories/1');
    expect(request.request.body).toEqual({decideEachTime: true});
    request.flush(null);
    respond(unsure);
  });

  it('forgets one, or says why it could not', () => {
    respond(cafe);
    press('.forget');
    http.expectOne('/api/remembered-categories/1').flush({error: 'Nothing is remembered for this any more'}, {status: 404, statusText: 'Not found'});
    fixture.detectChanges();
    expect(page.querySelector('.failure')!.textContent).toBe('Nothing is remembered for this any more');

    press('.forget');
    const request = http.expectOne('/api/remembered-categories/1');
    expect(request.request.method).toBe('DELETE');
    request.flush(null);
    respond();
    expect(rows()).toHaveSize(0);
    expect(page.querySelector('.hint')!.textContent).toContain('Nothing is remembered yet');
  });

  it('can be loaded again after a failure', () => {
    http.expectOne('/api/remembered-categories').flush(null, {status: 500, statusText: 'Error'});
    fixture.detectChanges();
    press('.error button');
    respond(cafe);
    expect(rows()).toHaveSize(1);
  });
});
