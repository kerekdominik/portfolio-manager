import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { CategoriesComponent } from './categories.component';

describe('CategoriesComponent', () => {
  let fixture: ComponentFixture<CategoriesComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const salary = {id: 1, name: null, standard: 'SALARY', type: 'INCOME', fixed: false, transactions: 3};
  const housing = {id: 2, name: null, standard: 'HOUSING', type: 'SPENDING', fixed: true, transactions: 0};
  const pets = {id: 22, name: 'Pets', standard: null, type: 'SPENDING', fixed: false, transactions: 2};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CategoriesComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(CategoriesComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function respond(...categories: object[]) {
    http.expectOne('/api/categories').flush(categories);
    fixture.detectChanges();
    // it stays on the page if the list was loaded again at once
    http.match('/api/remembered-categories').forEach(request => request.flush([]));
    fixture.detectChanges();
  }

  const rows = () => Array.from(page.querySelectorAll('.category'), row => row.textContent!.replace(/\s+/g, ' ').trim());
  const click = (selector: string) => {
    page.querySelector<HTMLElement>(selector)!.click();
    fixture.detectChanges();
  };

  function fill(name: string, type?: string) {
    const input = page.querySelector<HTMLInputElement>('.name')!;
    input.value = name;
    input.dispatchEvent(new Event('input'));
    if (type) {
      const select = page.querySelector<HTMLSelectElement>('.type')!;
      select.value = type;
      select.dispatchEvent(new Event('change'));
    }
    fixture.detectChanges();
  }

  it('lists the default categories and the own ones, of which only those can be changed', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond(salary, housing, pets);

    expect(rows()[0]).toContain('Salary');
    expect(rows()[1]).toContain('Fixed');
    expect(rows()[2]).toContain('Pets');
    expect(rows()[2]).toContain('Flexible');
    expect(page.querySelectorAll('.edit')).toHaveSize(1);
    expect(page.querySelectorAll('.delete')).toHaveSize(1);
  });

  it('adds a category', () => {
    respond(salary);
    click('.add');
    expect(page.querySelector<HTMLButtonElement>('.save')!.disabled).toBeTrue();
    fill(' Pets ');
    click('.fixed');
    click('.save');

    const request = http.expectOne('/api/categories');
    expect(request.request.body).toEqual({name: 'Pets', type: 'SPENDING', fixed: true});
    request.flush(pets);
    respond(salary, pets);
    expect(rows()).toHaveSize(2);
    expect(page.querySelector('.name')).toBeNull();
  });

  it('keeps the list on the screen while it is loaded again, also what is remembered', () => {
    respond(salary, pets);
    const first = page.querySelector('.category');
    click('.edit');
    fill('Gifts');
    click('.save');
    http.expectOne('/api/categories/22').flush(null);
    fixture.detectChanges();

    expect(page.querySelector('mat-spinner')).toBeNull();
    http.expectOne('/api/categories').flush([salary, {...pets, name: 'Gifts'}]);
    http.expectOne('/api/remembered-categories').flush([]);
    fixture.detectChanges();
    expect(page.querySelector('.category')).toBe(first);
    expect(rows()[1]).toContain('Gifts');
  });

  it('changes a category, and says why it was refused', () => {
    respond(pets);
    click('.edit');
    expect(page.querySelector<HTMLInputElement>('.name')!.value).toBe('Pets');
    fill('Gifts', 'INCOME');
    expect(page.querySelector('.fixed')).toBeNull();
    click('.save');

    const request = http.expectOne('/api/categories/22');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({name: 'Gifts', type: 'INCOME', fixed: false});
    request.flush({error: 'You already have a category with this name'}, {status: 409, statusText: 'x'});
    fixture.detectChanges();
    expect(page.querySelector('[role=alert]')!.textContent).toContain('already have a category');
  });

  it('asks where the transactions of a deleted category go', () => {
    respond(salary, housing, pets);
    click('.delete');
    expect(page.querySelector('.deletion')!.textContent).toContain('2 transactions');
    expect(page.querySelector<HTMLButtonElement>('.confirm')!.disabled).toBeTrue();
    const select = page.querySelector<HTMLSelectElement>('.deletion select')!;
    expect(Array.from(select.options, option => option.value)).toEqual(['', '1', '2']);
    select.value = '2';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    click('.confirm');

    const request = http.expectOne('/api/categories/22?moveTo=2');
    expect(request.request.method).toBe('DELETE');
    request.flush(null);
    respond(salary, housing);
    expect(rows()).toHaveSize(2);
  });

  it('deletes an unused category after a confirmation', () => {
    respond({...pets, transactions: 0});
    click('.delete');
    expect(page.querySelector('.deletion select')).toBeNull();
    click('.confirm');

    http.expectOne('/api/categories/22').flush(null);
    respond(salary);
    expect(rows()).toHaveSize(1);
  });

  it('offers a retry when loading fails', () => {
    http.expectOne('/api/categories').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();
    click('.error button');
    respond(salary);
    expect(rows()).toHaveSize(1);
  });

  it('counts the transactions again after a remembered category was changed', () => {
    http.expectOne('/api/categories').flush([pets]);
    fixture.detectChanges();
    http.expectOne('/api/remembered-categories').flush([{id: 1, rememberedBy: 'SHOP', shop: 'Zoo', kind: null, categoryId: 22, investedIn: null,
      decideEachTime: false, transactions: 2, lastDay: null, lastAmount: null, lastCurrency: null}]);
    fixture.detectChanges();

    click('.forget');
    http.expectOne('/api/remembered-categories/1').flush(null);
    respond({...pets, transactions: 0});
    click('.delete');
    expect(page.querySelector('.deletion select')).toBeNull();
  });
});
