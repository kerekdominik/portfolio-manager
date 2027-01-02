import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting, TestRequest } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { setLanguage } from '../../../core/i18n/i18n';
import { UploadComponent } from './upload.component';

describe('UploadComponent', () => {
  let fixture: ComponentFixture<UploadComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false};
  const euros = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Euros', joint: false};
  const groceries = {id: 21, name: null, standard: 'GROCERIES', type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const pets = {id: 22, name: 'Pets', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: null};
  const food = {id: 24, name: 'Food', standard: null, type: 'SPENDING', fixed: false, transactions: 0, parentId: 22};
  const investing = {id: 23, name: null, standard: 'INVESTING', type: 'INVESTING', fixed: false, transactions: 0, parentId: null};
  const row = (text: string, status = 'NEW') => ({number: 0, day: '2026-12-02', startedAt: '2026-12-02T08:14:00', balanceAfter: null as number | null, text, amount: -900, fee: 0, status, categorisable: false,
    categoryId: null as number | null, rememberedBy: null as string | null, same: null as number | null, investedIn: null as string | null, pair: null as object | null, suggestedCategoryId: null as number | null});
  const shop = (number: number, text: string, same: number, categoryId: number | null = null) =>
    ({...row(text), number, categorisable: true, rememberedBy: 'SHOP', same, categoryId});
  const part = (...rows: object[]) => ({product: 'Current', brokenRow: null as number | null, continues: true, rows});
  const pockets = {...part(row('Pocket Withdrawal')), product: 'Savings'};
  const current = (accountId: number | null, ...rows: object[]) => ({bank: 'REVOLUT', currency: 'HUF', accountId, balanceDay: null, dayOver: false, expectedBalance: null, parts: [part(...rows)]});
  const salary = {id: 3, bank: 'OTP', currency: 'HUF', name: 'Salary', joint: false};
  const otp = (accountId: number | null, expectedBalance: number | null) =>
    ({...current(accountId, row('Bean Cafe'), row('Old Shop', 'SAVED')), bank: 'OTP', balanceDay: '2026-12-10', dayOver: true, expectedBalance});
  const inEuros = {...current(null, row('Paris Shop')), currency: 'EUR'};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [UploadComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(UploadComponent);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => {
    setLanguage('en');
    http.verify();
  });

  const text = (selector = 'main') => page.querySelector(selector)!.textContent!.replace(/\s+/g, ' ').trim();
  const save = () => page.querySelector<HTMLButtonElement>('.save')!;

  function choose(file = new File(['x'], 'statement.csv')) {
    http.match('/api/bank-accounts').forEach(request => request.flush([everyday, euros, salary]));
    http.match('/api/categories').forEach(request => request.flush([groceries, pets, food, investing]));
    fixture.detectChanges();
    const input = page.querySelector<HTMLInputElement>('input[type=file]')!;
    const files = new DataTransfer();
    files.items.add(file);
    input.files = files.files;
    input.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function preview(...sections: object[]): TestRequest {
    const request = http.expectOne('/api/statements/preview');
    request.flush({sections});
    fixture.detectChanges();
    return request;
  }

  function pick(value: string, section = 0) {
    const select = page.querySelectorAll('.account-choice')[section] as HTMLSelectElement;
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function type(selector: string, value: string) {
    const input = page.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  const choices = async (request: TestRequest) => JSON.parse(await (request.request.body.get('choices') as Blob).text());

  it('shows every row with what will happen to it', () => {
    choose();
    preview(current(1, row('Bean Cafe'), row('Old Shop', 'SAVED'), row('Slow Shop', 'SKIPPED')));

    expect(text()).toContain('1 new · 1 already saved · 1 skipped');
    const rows = Array.from(page.querySelectorAll('tbody tr'), r => r.textContent!.replace(/\s+/g, ' '));
    expect(rows[0]).toContain('Bean Cafe');
    expect(rows[0]).toContain('-Ft 900.00');
    expect(rows[0]).toContain('New');
    expect(rows[1]).toContain('Already saved');
    expect(rows[2]).toContain('Skipped');
  });

  it('offers only accounts in the currency of the statement', () => {
    choose();
    preview(current(null, row('Bean Cafe')));

    const options = Array.from(page.querySelectorAll('.account-choice option'), option => option.textContent!.trim());
    expect(options).toContain('Everyday');
    expect(options).not.toContain('Euros');
  });

  it('compares the rows again with a chosen account', async () => {
    choose();
    preview(current(null, row('Bean Cafe')));
    expect(save().disabled).toBeTrue();

    pick('1');
    const again = preview(current(1, row('Bean Cafe', 'SAVED')));

    expect(await choices(again)).toEqual([{currency: 'HUF', accountId: 1}]);
    expect(text()).toContain('1 already saved');
  });

  it('saves both balances of a statement to one new account', async () => {
    choose();
    const both = {...current(null), parts: [part(row('Bean Cafe')), pockets]};
    preview(both);

    expect(page.querySelectorAll('select')).toHaveSize(1);
    expect(Array.from(page.querySelectorAll('h3'), title => title.textContent)).toEqual(['Current', 'Pockets']);
    pick('new');
    preview(both);
    type('.name', 'Ours');
    page.querySelector<HTMLInputElement>('.joint')!.click();
    // it changes what a pair on the account is
    expect(await choices(preview(both))).toEqual([{currency: 'HUF', newName: 'Ours', joint: true}]);

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await choices(request)).toEqual([{currency: 'HUF', newName: 'Ours', joint: true}]);
    request.flush({saved: 2, named: 0});
    fixture.detectChanges();

    expect(text('.done')).toContain('2 transactions were saved');
    expect(page.querySelector('.done a')!.getAttribute('href')).toBe('/transactions');
  });

  it('says what is missing before it can be saved', () => {
    choose();
    preview(current(1, row('Bean Cafe')), inEuros);
    expect(text('.actions')).toContain('Choose an account for the statement');

    pick('new', 1);
    preview(current(1, row('Bean Cafe')), inEuros);
    expect(text('.actions')).toContain('Give each new account a name');
    type('.name', '  ');
    expect(text('.actions')).toContain('Give each new account a name');

    type('.name', 'Pocket');
    expect(text('.actions')).toBe('Save');
    expect(save().disabled).toBeFalse();
  });

  it('asks for no account when there is nothing new to save', () => {
    choose();
    preview(current(null, row('Slow Shop', 'SKIPPED')));

    expect(text('.actions')).toContain('There is nothing new to save');
    expect(text('.actions')).not.toContain('Choose an account');
  });

  it('shows that it works, and takes no other choice while it saves', () => {
    choose();
    preview(current(null, row('Bean Cafe')));
    pick('1');
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    preview(current(1, row('Bean Cafe')));
    expect(page.querySelector('mat-spinner')).toBeNull();

    save().click();
    fixture.detectChanges();

    expect(page.querySelector('mat-spinner')).not.toBeNull();
    expect(page.querySelector<HTMLSelectElement>('.account-choice')!.disabled).toBeTrue();
    expect(page.querySelector<HTMLInputElement>('input[type=file]')!.disabled).toBeTrue();
    http.expectOne('/api/statements').flush({saved: 1, named: 0});
  });

  it('forgets a choice the server refuses', () => {
    choose();
    preview(current(null, row('Bean Cafe')));

    pick('new');
    http.expectOne('/api/statements/preview').flush({error: 'Already saved to another account'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();

    expect(text('[role="alert"]')).toContain('another account');
    expect(page.querySelector<HTMLSelectElement>('.account-choice')!.value).toBe('');
    expect(page.querySelector('.name')).toBeNull();
  });

  it('shows why a file was refused, and takes another one', () => {
    choose();
    http.expectOne('/api/statements/preview').flush({error: 'The statement has no transactions'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();
    expect(text('[role="alert"]')).toContain('has no transactions');

    choose();
    preview(current(1, row('Bean Cafe')));

    expect(page.querySelector('[role="alert"]')).toBeNull();
  });

  it('lets every file be chosen, because a phone does not recognise all statements', () => {
    choose();
    preview();

    expect(page.querySelector('input[type=file]')!.hasAttribute('accept')).toBeFalse();
  });

  it('explains the size limit without sending the file', () => {
    choose(new File([new Uint8Array(1_000_001)], 'large.csv'));

    expect(text('[role="alert"]')).toContain('larger than 1 MB');
  });

  it('explains the size limit when a proxy refuses the file', () => {
    choose();
    http.expectOne('/api/statements/preview').flush('<html></html>', {status: 413, statusText: 'Too Large'});
    fixture.detectChanges();

    expect(text('[role="alert"]')).toContain('larger than 1 MB');
  });

  it('keeps the review when saving fails', () => {
    spyOn(console, 'error');
    choose();
    preview(current(1, row('Bean Cafe')));

    save().click();
    http.expectOne('/api/statements').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(text('[role="alert"]')).toContain('could not be saved');
    expect(save().disabled).toBeFalse();
  });

  it('shows the first rows of a long statement and the rest on request', () => {
    choose();
    preview(current(1, ...Array.from({length: 250}, (_, i) => row(`Shop ${i}`))));
    expect(page.querySelectorAll('tbody tr')).toHaveSize(200);

    page.querySelector<HTMLButtonElement>('.all')!.click();
    fixture.detectChanges();

    expect(page.querySelectorAll('tbody tr')).toHaveSize(250);
  });

  it('offers a retry when the accounts cannot be loaded', () => {
    spyOn(console, 'error');
    http.expectOne('/api/bank-accounts').flush('', {status: 500, statusText: 'Server Error'});
    expect(http.expectOne('/api/categories').cancelled).toBeTrue();
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    http.expectOne('/api/bank-accounts').flush([]);
    http.expectOne('/api/categories').flush([]);
    fixture.detectChanges();

    expect(page.querySelector('input[type=file]')).not.toBeNull();
  });

  it('names the row where the balance breaks, and saves only after a confirmation', () => {
    choose();
    preview({...current(1), parts: [{...part(row('Bean Cafe'), row('Odd Shop')), brokenRow: 1}]});

    expect(text('.broken')).toContain('Dec 2, 2026');
    expect(text('.broken')).toContain('Odd Shop');
    expect(page.querySelectorAll('tbody tr')[1].classList).toContain('broken-row');
    expect(save().disabled).toBeTrue();

    page.querySelector<HTMLInputElement>('.confirm-balances')!.click();
    fixture.detectChanges();
    save().click();

    http.expectOne('/api/statements?confirmed=true').flush({saved: 2, named: 0});
  });

  it('shows the broken row even when it is far down', () => {
    choose();
    preview({...current(1), parts: [{...part(...Array.from({length: 250}, (_, i) => row(`Shop ${i}`))), brokenRow: 220}]});

    expect(page.querySelector('.broken-row')!.textContent).toContain('Shop 220');
  });

  it('asks for the confirmation again for another file', () => {
    choose();
    preview({...current(1), parts: [{...part(row('Bean Cafe')), brokenRow: 0}]});
    page.querySelector<HTMLInputElement>('.confirm-balances')!.click();

    choose();
    preview({...current(1), parts: [{...part(row('Odd Shop')), brokenRow: 0}]});

    expect(save().disabled).toBeTrue();
  });

  it('forgets everything about a refused choice, also when it was made for another part', () => {
    choose();
    preview({...current(1), parts: [{...part(row('Bean Cafe')), continues: false}]}, inEuros);

    pick('new', 0);
    pick('2', 1);
    const [cancelled, refused] = http.match('/api/statements/preview');
    expect(cancelled.cancelled).toBeTrue();
    refused.flush({error: 'Already saved to another account'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();

    expect(Array.from(page.querySelectorAll('select'), select => select.value)).toEqual(['', '']);
    expect(page.querySelector('.wrong-account')).toBeNull();
  });

  it('warns that it may be the wrong account, without forbidding it', () => {
    choose();
    preview({...current(1), parts: [{...part(row('Bean Cafe')), continues: false}]});

    expect(text('.wrong-account')).toContain('Everyday');
    expect(save().disabled).toBeFalse();
  });

  it('saves the first OTP statement to a new account with the balance the user gives', async () => {
    choose();
    preview(otp(null, null));

    // an account at OTP is recognised by its number, so no other one is offered
    expect(Array.from(page.querySelectorAll<HTMLOptionElement>('.account-choice option'), option => option.value)).toEqual(['', 'new']);
    expect(page.querySelector<HTMLSelectElement>('.account-choice')!.value).toBe('new');
    expect(text()).toContain('Balance at the end of Dec 10, 2026');
    expect(text()).toContain('not of today');
    type('.name', 'Salary');
    expect(save().disabled).toBeTrue();
    expect(text('.actions')).toContain('Type in the balance');

    type('.balance', '12000.5');
    // both rows of the file took 900
    expect(text('.start')).toMatch(/13,800\.5/);
    save().click();
    const request = http.expectOne('/api/statements');
    expect(await choices(request)).toEqual([{currency: 'HUF', newName: 'Salary', joint: false, balance: 12000.5}]);
    request.flush({saved: 1, named: 0});
  });

  it('shows the expected OTP balance to confirm or correct', async () => {
    choose();
    preview(otp(3, 11500));

    expect(Array.from(page.querySelectorAll<HTMLOptionElement>('.account-choice option'), option => option.value)).toEqual(['', '3']);
    expect(page.querySelector<HTMLInputElement>('.balance')!.value).toBe('11500');
    expect(page.querySelector('.difference')).toBeNull();
    expect(save().disabled).toBeFalse();

    type('.balance', '');
    expect(save().disabled).toBeTrue();
    type('.balance', '11200');
    expect(text('.difference')).toMatch(/-.*300/);
    save().click();
    const request = http.expectOne('/api/statements');
    expect(await choices(request)).toEqual([{currency: 'HUF', accountId: 3, balance: 11200}]);
    request.flush({saved: 1, named: 0});
  });

  it('asks for the balance at the export when the day was not over', () => {
    choose();
    preview({...otp(null, null), dayOver: false});

    expect(text()).toContain('Balance on Dec 10, 2026, when you exported the file');
    expect(text()).not.toContain('not of today');
  });

  it('offers no OTP account for a Revolut statement and asks for no balance', () => {
    choose();
    preview(current(null, row('Bean Cafe')));

    expect(Array.from(page.querySelectorAll<HTMLOptionElement>('.account-choice option'), option => option.value)).toEqual(['', '1', 'new']);
    expect(page.querySelector('.balance')).toBeNull();
  });

  it('warns when the file was filtered', () => {
    choose();
    http.expectOne('/api/statements/preview').flush({rowsMayBeMissing: true, withoutName: 0, sections: [otp(null, null)]});
    fixture.detectChanges();
    expect(text('.filtered')).toContain('rows may be missing');

    choose();
    preview(otp(null, null));
    expect(page.querySelector('.filtered')).toBeNull();
  });

  const categories = () => Array.from(page.querySelectorAll<HTMLSelectElement>('.category select'), select => select.value);

  function categorise(index: number, value: string) {
    const select = page.querySelectorAll<HTMLSelectElement>('.category select')[index];
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  const chosenCategories = async (request: TestRequest) => JSON.parse(await (request.request.body.get('categories') as Blob).text());

  it('marks the rows that need a category', () => {
    choose();
    preview(current(1, shop(0, 'Bean Cafe', 0), shop(1, 'Pet Shop', 1, 22), shop(2, 'Feed Shop', 2, 24), row('Old Shop', 'SAVED')));

    expect(categories()).toEqual(['', '22', '24']);
    expect(text('.uncategorised')).toContain('1 row needs a category');
    expect(page.querySelectorAll('.needs-category')).toHaveSize(1);
    expect(Array.from(page.querySelectorAll('.category optgroup option'), option => option.textContent!.trim()).slice(0, 3)).toEqual(['Groceries', 'Pets', 'Pets › Food']);
  });

  it('applies a category to the same shop, and saves it', async () => {
    choose();
    preview(current(1, shop(3, 'Bean Cafe', 0), shop(4, 'Pet Shop', 1), shop(5, 'Bean Cafe', 0)));

    categorise(0, '21');
    expect(categories()).toEqual(['21', '', '21']);
    categorise(2, '22');
    expect(categories()).toEqual(['21', '', '22']);
    save().click();

    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([{row: 3, categoryId: 21, all: true, investedIn: null}, {row: 5, categoryId: 22, all: false, investedIn: null}]);
    request.flush({saved: 3, named: 0});
  });

  it('can give one row a category of its own', async () => {
    choose();
    preview(current(1, shop(3, 'Bean Cafe', 0, 21), shop(5, 'Bean Cafe', 0, 21)));

    categorise(0, '22');
    expect(text('.category')).toContain('Also for all others of this shop');
    expect(page.querySelector<HTMLInputElement>('.category .all-same')!.checked).toBeFalse();
    expect(categories()).toEqual(['22', '21']);
    save().click();

    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([{row: 3, categoryId: 22, all: false, investedIn: null}]);
    request.flush({saved: 2, named: 0});
  });

  it('keeps chosen categories for another account but not for another file', () => {
    choose();
    preview(current(1, shop(3, 'Bean Cafe', 0)));
    categorise(0, '21');
    pick('new');
    preview(current(null, shop(3, 'Bean Cafe', 4)));
    expect(categories()).toEqual(['21']);

    choose();
    preview(current(1, shop(3, 'Tea House', 0)));
    expect(categories()).toEqual(['']);
  });

  it('brings back the earlier category when one for all is taken back', () => {
    choose();
    preview(current(1, shop(3, 'Bean Cafe', 0), shop(4, 'Bean Cafe', 0), shop(5, 'Bean Cafe', 0)));
    const toggle = (index: number) => {
      page.querySelectorAll<HTMLInputElement>('.all-same')[index].click();
      fixture.detectChanges();
    };

    categorise(0, '21');
    categorise(1, '22');
    toggle(1);
    expect(categories()).toEqual(['22', '22', '22']);
    toggle(0);
    expect(categories()).toEqual(['21', '22', '21']);
    categorise(1, '21');
    expect(page.querySelectorAll<HTMLInputElement>('.all-same')[1].checked).toBeFalse();
  });

  it('does not apply the category of a person to all of their transfers unless asked', () => {
    choose();
    const friend = (number: number) => ({...shop(number, 'Invented Person', 0), rememberedBy: 'PARTNER_SENT'});
    preview(current(1, friend(3), friend(4)));

    categorise(0, '21');

    expect(categories()).toEqual(['21', '']);
    expect(page.querySelector<HTMLInputElement>('.all-same')!.checked).toBeFalse();
  });

  it('does not apply a category to all of a shop that is decided each time', () => {
    choose();
    const mixed = (number: number) => ({...shop(number, 'Everything Shop', 0), decideEachTime: true});
    preview(current(1, mixed(3), mixed(4)));

    categorise(0, '21');

    expect(categories()).toEqual(['21', '']);
  });

  const known = (number: number, name: string, same: number, suggestedCategoryId = 21) => ({...shop(number, name, same), suggestedCategoryId});

  it('fills in and marks suggestions, and saving confirms each shop once', async () => {
    choose();
    preview(current(1, known(3, 'LIDL 0123', 0), shop(4, 'Bean Cafe', 1), known(5, 'LIDL 0123', 0), known(6, 'Pet Palace', 2, 22)));

    expect(categories()).toEqual(['21', '', '21', '22']);
    expect(page.querySelectorAll('.suggested')).toHaveSize(3);
    expect(text('.uncategorised')).toContain('1 row needs a category');
    expect(text('.suggestions')).toBe('3 rows have a suggested category. Saving confirms them and remembers them for the shops.');
    expect(page.querySelector('.all-same')).toBeNull();
    setLanguage('hu');
    fixture.detectChanges();
    expect(text('.suggested')).toBe('Javasolt');
    expect(text('.suggestions')).toContain('3 sornak');

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([
      {row: 3, categoryId: 21, all: true, investedIn: null, suggested: true}, {row: 6, categoryId: 22, all: true, investedIn: null, suggested: true}
    ]);
    request.flush({saved: 4, named: 0});
  });

  it('gives all rows of a shop the category chosen instead of the suggestion, or only one of them', async () => {
    choose();
    preview(current(1, known(3, 'LIDL 0123', 0), known(5, 'LIDL 0123', 0)));

    categorise(0, '22');
    expect(categories()).toEqual(['22', '22']);
    expect(page.querySelector('.suggested')).toBeNull();
    expect(page.querySelector('.suggestions')).toBeNull();

    page.querySelector<HTMLInputElement>('.all-same')!.click();
    fixture.detectChanges();
    expect(categories()).toEqual(['22', '21']);
    expect(text('.suggestions')).toContain('1 row has a suggested category');

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([
      {row: 3, categoryId: 22, all: false, investedIn: null}, {row: 5, categoryId: 21, all: true, investedIn: null, suggested: true}
    ]);
    request.flush({saved: 2, named: 0});
  });

  it('saves a shop without a category when its suggestion is cleared', async () => {
    choose();
    preview(current(null, known(3, 'LIDL 0123', 0), known(5, 'LIDL 0123', 0)));
    page.querySelector<HTMLButtonElement>('.clear')!.click();
    fixture.detectChanges();
    expect(categories()).toEqual(['', '']);
    expect(text('.uncategorised')).toContain('2 rows need a category');

    // the numbers of the same rows can change with the account
    pick('1');
    preview(current(1, known(3, 'LIDL 0123', 7), known(5, 'LIDL 0123', 7)));
    expect(categories()).toEqual(['', '']);

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([]);
    request.flush({saved: 2, named: 0});
  });

  it('suggests again for another file', () => {
    choose();
    preview(current(1, known(3, 'LIDL 0123', 0)));
    page.querySelector<HTMLButtonElement>('.clear')!.click();

    choose();
    preview(current(1, known(3, 'LIDL 0123', 0)));
    expect(categories()).toEqual(['21']);
  });

  it('fits a phone of 360 px with suggestions', () => {
    choose();
    preview(current(1, known(3, 'LIDL ' + 'A'.repeat(100), 0)));
    page.style.cssText = 'display: block; width: 360px';
    expect(page.scrollWidth).toBeLessThanOrEqual(360);
  });

  const undone = async (request: TestRequest) => JSON.parse(await (request.request.body.get('undonePairs') as Blob).text());

  it('shows a transfer between own accounts and lets the user undo it', async () => {
    const paired = {...row('From someone'), number: 4, amount: 900,
      pair: {type: 'OWN_TRANSFER', accountName: 'Salary', day: '2026-12-02', transactionId: 77, row: null}};
    choose();
    preview(current(1, paired));
    expect(text('.pair')).toContain('Own transfer from Salary');

    page.querySelector<HTMLButtonElement>('.undo-pair')!.click();
    let request = http.expectOne('/api/statements/preview');
    expect(await undone(request)).toEqual([{row: 4, transactionId: 77}]);
    request.flush({rowsMayBeMissing: false, withoutName: 0, sections: [current(1, {...shop(4, 'From someone', 0), rememberedBy: 'PARTNER_SENT'})]});
    fixture.detectChanges();
    expect(page.querySelector('.pair')).toBeNull();
    expect(categories()).toEqual(['']);

    save().click();
    request = http.expectOne('/api/statements');
    expect(await undone(request)).toEqual([{row: 4, transactionId: 77}]);
    request.flush({saved: 1, named: 0});
  });

  it('keeps a pair that could not be undone', async () => {
    choose();
    preview(current(1, {...row('To someone'), pair: {type: 'JOINT_ACCOUNT', accountName: 'Ours', day: '2026-12-02', transactionId: null, row: 3}}));
    expect(text('.pair')).toContain('To the joint account Ours');
    page.querySelector<HTMLButtonElement>('.undo-pair')!.click();
    http.expectOne('/api/statements/preview').flush(null, {status: 500, statusText: 'x'});
    fixture.detectChanges();

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await undone(request)).toEqual([]);
    request.flush({saved: 1, named: 0});
  });

  it('asks where an investment went before saving', async () => {
    choose();
    preview(current(1, {...shop(3, 'Invented Broker', 0), rememberedBy: 'PARTNER_SENT'}));
    categorise(0, '23');
    expect(save().disabled).toBeTrue();
    expect(text('.actions')).toContain('IBKR or to Manual');

    categorise(1, 'IBKR');
    save().click();
    const request = http.expectOne('/api/statements');
    expect(await chosenCategories(request)).toEqual([{row: 3, categoryId: 23, all: false, investedIn: 'IBKR'}]);
    request.flush({saved: 1, named: 0});
  });

  it('can be saved just for the names of partners, whatever the balances', () => {
    choose();
    const section = {...current(1, row('To someone', 'SAVED')), balanceDay: '2026-12-10'};
    http.expectOne('/api/statements/preview').flush({rowsMayBeMissing: false, withoutName: 4, sections: [{...section, parts: [{...section.parts[0], brokenRow: 0}]}]});
    fixture.detectChanges();

    expect(text('.without-name')).toContain('4 transactions you saved earlier');
    expect(save().disabled).toBeFalse();
    save().click();
    http.expectOne('/api/statements?confirmed=true').flush({saved: 0, named: 4});
    fixture.detectChanges();
    expect(text('.done')).toContain('4 saved earlier got a name.');
  });

  it('says that money paid into a joint account counts as paid in instead of needing a category', () => {
    choose();
    const paidIn = {...row('Transfer from Someone'), amount: 500, categorisable: true, paidIn: true};
    preview(current(1, paidIn, shop(1, 'Bean Cafe', 1)));

    expect(page.querySelectorAll('.needs-category')).toHaveSize(1);
    expect(text('.uncategorised')).toContain('1 row needs a category');
    expect(text('tbody tr .paid-in')).toBe('Counts as paid in');
    expect(text('.paid-in-hint')).toContain('mark your own');
    // it can still be income or a refund
    const select = page.querySelector<HTMLSelectElement>('tbody tr select')!;
    select.value = '21';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(page.querySelector('.paid-in')).toBeNull();
    expect(page.querySelector('.all-same')).toBeNull();
  });
});
