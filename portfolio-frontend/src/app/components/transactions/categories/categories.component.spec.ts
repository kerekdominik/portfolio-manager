import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { setLanguage } from '../../../core/i18n/i18n';
import { CategoriesComponent } from './categories.component';

describe('CategoriesComponent', () => {
  let fixture: ComponentFixture<CategoriesComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const salary = {id: 1, name: null, standard: 'SALARY', type: 'INCOME', fixed: false, transactions: 3, parentId: null};
  const housing = {id: 2, name: null, standard: 'HOUSING', type: 'SPENDING', fixed: true, transactions: 0, parentId: null};
  const pets = {id: 22, name: 'Pets', standard: null, type: 'SPENDING', fixed: false, transactions: 2, parentId: null};

  const car = {...pets, id: 40, name: 'Car'};
  const fuel = {...pets, id: 41, name: 'Fuel', transactions: 5, parentId: 40};
  const leasing = {...pets, id: 42, name: 'Leasing', fixed: true, transactions: 0, parentId: 40};
  const energy = {...pets, id: 43, name: 'Energy', transactions: 0, parentId: 2};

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

  afterEach(() => {
    setLanguage('en');
    localStorage.removeItem('language');
    http.verify();
  });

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
    expect(request.request.body).toEqual({name: 'Pets', type: 'SPENDING', fixed: true, parentId: null});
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
    expect(request.request.body).toEqual({name: 'Gifts', type: 'INCOME', fixed: false, parentId: null});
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

  describe('with subcategories', () => {
    const row = (name: string) => Array.from(page.querySelectorAll<HTMLElement>('.category'))
      .find(one => one.querySelector('app-category-label')!.textContent === name)!;
    const buttons = (name: string) => Array.from(row(name).querySelectorAll('button'), button => button.getAttribute('aria-label') ?? button.textContent!.trim());
    const press = (name: string, selector: string) => {
      row(name).querySelector<HTMLElement>(selector)!.click();
      fixture.detectChanges();
    };
    const options = (selector: string) => Array.from(page.querySelector<HTMLSelectElement>(selector)!.options, option => option.textContent!.trim());
    const choose = (selector: string, value: string) => {
      const select = page.querySelector<HTMLSelectElement>(selector)!;
      select.value = value;
      select.dispatchEvent(new Event('change'));
      fixture.detectChanges();
    };
    const put = (id: number) => {
      const request = http.expectOne(`/api/categories/${id}`);
      expect(request.request.method).toBe('PUT');
      request.flush(null);
      respond(housing, car, fuel, leasing);
      return request.request.body;
    };

    it('lists them under their category, in its colour, fixed or flexible by themselves', () => {
      respond(salary, housing, energy, car, fuel, leasing);

      expect(Array.from(page.querySelectorAll('.category app-category-label'), label => label.textContent)).toEqual(['Salary', 'Housing and utilities', 'Energy', 'Car', 'Fuel', 'Leasing']);
      expect(Array.from(page.querySelectorAll('.subcategory app-category-label'), label => label.textContent)).toEqual(['Energy', 'Fuel', 'Leasing']);
      expect(rows()[4]).toContain('Flexible');
      expect(rows()[5]).toContain('Fixed');
      const hue = (name: string) => row(name).querySelector<HTMLElement>('app-category-label')!.style.getPropertyValue('--hue');
      expect(hue('Energy')).toBe('215');
      expect(hue('Fuel')).toBe(hue('Car'));
      expect(buttons('Salary')).toEqual(['Add subcategory: Salary']);
      expect(buttons('Car')).toEqual(['Add subcategory: Car', 'Edit Car', 'Delete Car']);
      expect(buttons('Fuel')).toEqual(['Edit Car › Fuel', 'Delete Car › Fuel']);
    });

    it('adds one to a default category, whose type it has', () => {
      respond(salary, housing);
      press('Housing and utilities', '.add-subcategory');
      expect(page.querySelector('.type')).toBeNull();
      expect(page.querySelector('.belongs-to')).toBeNull();
      fill('Energy');
      click('.fixed');
      click('.save');

      const request = http.expectOne('/api/categories');
      expect(request.request.method).toBe('POST');
      expect(request.request.body).toEqual({name: 'Energy', type: 'SPENDING', fixed: true, parentId: 2});
      request.flush(energy);
      respond(salary, housing, energy);
      expect(page.querySelectorAll('.subcategory')).toHaveSize(1);

      press('Salary', '.add-subcategory');
      expect(page.querySelector('.fixed')).toBeNull();
      fill('Bonus');
      click('.save');
      expect(http.expectOne('/api/categories').request.body).toEqual({name: 'Bonus', type: 'INCOME', fixed: false, parentId: 1});
    });

    it('moves a category into another one of its type', () => {
      respond(salary, housing, energy, pets, car, fuel);
      press('Pets', '.edit');
      expect(page.querySelector('.belongs-to')!.closest('label')!.textContent).toContain('Belongs to');
      expect(options('.belongs-to')).toEqual(['None, it is a category of its own', 'Housing and utilities', 'Car']);
      choose('.belongs-to', '40');
      click('.save');
      expect(put(22)).toEqual({name: 'Pets', type: 'SPENDING', fixed: false, parentId: 40});
    });

    it('belongs to none again once its type changes', () => {
      respond(salary, housing, pets);
      press('Pets', '.edit');
      choose('.belongs-to', '2');
      choose('.type', 'INCOME');
      expect(options('.belongs-to')).toEqual(['None, it is a category of its own', 'Salary']);
      expect(page.querySelector<HTMLSelectElement>('.belongs-to')!.selectedIndex).toBe(0);
      click('.save');
      expect(put(22)).toEqual({name: 'Pets', type: 'INCOME', fixed: false, parentId: null});
    });

    it('keeps a subcategory where it is when it gets another name, and can move it out', () => {
      respond(housing, car, fuel, leasing);
      press('Fuel', '.edit');
      expect(page.querySelector('.type')).toBeNull();
      expect(page.querySelector<HTMLSelectElement>('.belongs-to')!.value).toBe('40');
      fill('Petrol');
      click('.save');
      expect(put(41)).toEqual({name: 'Petrol', type: 'SPENDING', fixed: false, parentId: 40});

      press('Leasing', '.edit');
      choose('.belongs-to', '');
      click('.save');
      expect(put(42)).toEqual({name: 'Leasing', type: 'SPENDING', fixed: true, parentId: null});
    });

    it('cannot move or delete a category that has some', () => {
      respond(housing, car, fuel);
      press('Car', '.edit');
      expect(page.querySelector('.type')).not.toBeNull();
      expect(page.querySelector('.belongs-to')).toBeNull();
      click('.save');
      expect(put(40)).toEqual({name: 'Car', type: 'SPENDING', fixed: false, parentId: null});

      press('Car', '.delete');
      expect(page.querySelector('.deletion p')!.textContent).toBe('This category has subcategories. Move or delete them first.');
      expect(page.querySelector('.confirm')).toBeNull();
      expect(page.querySelector('.deletion select')).toBeNull();
      click('.deletion button');
      expect(page.querySelector('.deletion')).toBeNull();
    });

    it('proposes its category for the transactions of a deleted one, and lets another be chosen', () => {
      respond(housing, car, fuel, leasing);
      press('Fuel', '.delete');
      expect(page.querySelector<HTMLSelectElement>('.deletion select')!.selectedOptions[0].textContent).toBe('Car');
      expect(options('.deletion select')).toEqual(['Choose a category', 'Housing and utilities', 'Car', 'Car › Leasing']);
      click('.confirm');
      http.expectOne('/api/categories/41?moveTo=40').flush({error: 'Not now'}, {status: 409, statusText: 'x'});
      fixture.detectChanges();
      expect(page.querySelector('.deletion [role=alert]')!.textContent).toBe('Not now');

      choose('.deletion select', '42');
      click('.confirm');
      http.expectOne('/api/categories/41?moveTo=42').flush(null);
      respond(housing, car, leasing);

      press('Leasing', '.delete');
      expect(page.querySelector('.deletion')!.textContent).toContain('Delete the category Car › Leasing?');
      click('.confirm');
      // no transactions, but shops can be remembered for it
      http.expectOne('/api/categories/42?moveTo=40').flush(null);
      respond(housing, car);
    });

    it('says in Hungarian why one could not be saved', () => {
      setLanguage('hu');
      respond(housing, car, fuel);
      expect(buttons('Car')).toEqual(['Új alkategória: Car', 'Car szerkesztése', 'Car törlése']);
      press('Car', '.add-subcategory');
      fill('fuel');
      click('.save');
      http.expectOne('/api/categories').flush({error: 'The category already has a subcategory with this name'}, {status: 409, statusText: 'x'});
      fixture.detectChanges();
      expect(page.querySelector('[role=alert]')!.textContent).toBe('A kategóriának már van ilyen nevű alkategóriája');
      expect(page.querySelector<HTMLInputElement>('.name')!.value).toBe('fuel');
    });

    it('fits a phone of 360 px', () => {
      page.style.cssText = 'display: block; width: 360px';
      const long = {...car, name: 'C'.repeat(50)};
      respond(long, {...fuel, name: 'F'.repeat(50)}, pets);
      expect(page.scrollWidth).toBeLessThanOrEqual(360);
      press('F'.repeat(50), '.delete');
      expect(page.scrollWidth).toBeLessThanOrEqual(360);
      press('Pets', '.edit');
      expect(page.scrollWidth).toBeLessThanOrEqual(360);
    });
  });
});
