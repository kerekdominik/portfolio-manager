import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting, TestRequest } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { UploadComponent } from './upload.component';

describe('UploadComponent', () => {
  let fixture: ComponentFixture<UploadComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false};
  const euros = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Euros', joint: false};
  const row = (text: string, status = 'NEW') => ({day: '2026-12-02', text, amount: -900, fee: 0, status});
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

  afterEach(() => http.verify());

  const text = (selector = 'main') => page.querySelector(selector)!.textContent!.replace(/\s+/g, ' ').trim();
  const save = () => page.querySelector<HTMLButtonElement>('.save')!;

  function choose(file = new File(['x'], 'statement.csv')) {
    http.match('/api/bank-accounts').forEach(request => request.flush([everyday, euros, salary]));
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
    const select = page.querySelectorAll('select')[section];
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

    const options = Array.from(page.querySelectorAll('option'), option => option.textContent!.trim());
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

    save().click();
    const request = http.expectOne('/api/statements');
    expect(await choices(request)).toEqual([{currency: 'HUF', newName: 'Ours', joint: true}]);
    request.flush({saved: 2});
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
    expect(page.querySelector('select')!.disabled).toBeTrue();
    expect(page.querySelector<HTMLInputElement>('input[type=file]')!.disabled).toBeTrue();
    http.expectOne('/api/statements').flush({saved: 1});
  });

  it('forgets a choice the server refuses', () => {
    choose();
    preview(current(null, row('Bean Cafe')));

    pick('new');
    http.expectOne('/api/statements/preview').flush({error: 'Already saved to another account'}, {status: 400, statusText: 'Bad Request'});
    fixture.detectChanges();

    expect(text('[role="alert"]')).toContain('another account');
    expect(page.querySelector('select')!.value).toBe('');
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
    fixture.detectChanges();

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    http.expectOne('/api/bank-accounts').flush([]);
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

    http.expectOne('/api/statements?confirmed=true').flush({saved: 2});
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
    expect(Array.from(page.querySelectorAll('option'), option => option.value)).toEqual(['', 'new']);
    expect(page.querySelector('select')!.value).toBe('new');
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
    request.flush({saved: 1});
  });

  it('shows the expected OTP balance to confirm or correct', async () => {
    choose();
    preview(otp(3, 11500));

    expect(Array.from(page.querySelectorAll('option'), option => option.value)).toEqual(['', '3']);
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
    request.flush({saved: 1});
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

    expect(Array.from(page.querySelectorAll('option'), option => option.value)).toEqual(['', '1', 'new']);
    expect(page.querySelector('.balance')).toBeNull();
  });

  it('warns when the file was filtered', () => {
    choose();
    http.expectOne('/api/statements/preview').flush({rowsMayBeMissing: true, sections: [otp(null, null)]});
    fixture.detectChanges();
    expect(text('.filtered')).toContain('rows may be missing');

    choose();
    preview(otp(null, null));
    expect(page.querySelector('.filtered')).toBeNull();
  });
});
