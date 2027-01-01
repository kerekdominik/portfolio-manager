import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { BankAccountsComponent } from './bank-accounts.component';

describe('BankAccountsComponent', () => {
  let fixture: ComponentFixture<BankAccountsComponent>;
  let http: HttpTestingController;
  let page: HTMLElement;
  let open: jasmine.Spy;

  const everyday = {id: 1, bank: 'REVOLUT', currency: 'HUF', name: 'Everyday', joint: false, available: 9100, inPockets: null, pockets: [], differences: []};
  const ours = {id: 2, bank: 'REVOLUT', currency: 'EUR', name: 'Ours', joint: true, available: null, inPockets: null, pockets: [], differences: []};
  const december = {id: 10, accountId: 1, importedAt: '2026-12-30T10:15:00Z', firstDay: '2026-12-01', lastDay: '2026-12-29', rowCount: 42};
  const november = {id: 9, accountId: 1, importedAt: '2026-12-01T10:15:00Z', firstDay: '2026-11-01', lastDay: '2026-11-30', rowCount: 1};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [BankAccountsComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(BankAccountsComponent);
    http = TestBed.inject(HttpTestingController);
    open = spyOn(fixture.debugElement.injector.get(MatDialog), 'open');
    page = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function respond(accounts: object[], imports: object[]) {
    http.expectOne('/api/bank-accounts').flush(accounts);
    http.expectOne('/api/statements').flush(imports);
    fixture.detectChanges();
  }

  const answer = (yes: boolean) => open.and.returnValue({afterClosed: () => of(yes)});
  const cards = () => Array.from(page.querySelectorAll('.account'), card => card.textContent!.replace(/\s+/g, ' '));
  const click = (selector: string) => {
    page.querySelector<HTMLButtonElement>(selector)!.click();
    fixture.detectChanges();
  };

  it('lists the imports of each account with their time, period and number of rows', () => {
    expect(page.querySelector('mat-spinner')).not.toBeNull();
    respond([everyday, ours], [december, november]);

    expect(cards()[0]).toContain('Everyday');
    expect(cards()[0]).toContain('Dec 1, 2026 – Dec 29, 2026');
    expect(cards()[0]).toContain('42 transactions');
    expect(cards()[0]).toContain('1 transaction,');
    expect(cards()[0]).toMatch(/Dec 30, 2026, \d+:15/);
    expect(cards()[1]).toContain('joint');
    expect(cards()[1]).toContain('No imports');
  });

  it('undoes an import after a confirmation', () => {
    respond([everyday], [december, november]);
    answer(true);

    click('.undo');

    expect(open.calls.mostRecent().args[1].data.message).toContain('42');
    http.expectOne({method: 'DELETE', url: '/api/statements/10'}).flush(null);
    respond([everyday], [november]);
    expect(page.querySelectorAll('.undo')).toHaveSize(1);
  });

  it('deletes an account after a confirmation', () => {
    respond([everyday, ours], []);
    answer(true);

    click('.delete');

    expect(open.calls.mostRecent().args[1].data.message).toContain('Everyday');
    http.expectOne({method: 'DELETE', url: '/api/bank-accounts/1'}).flush(null);
    respond([ours], []);
    expect(cards()).toHaveSize(1);
  });

  it('keeps the list on the screen while it is loaded again', () => {
    respond([everyday, ours], [december, november]);
    answer(true);
    const second = page.querySelectorAll('.account')[1];

    click('.undo');
    http.expectOne({method: 'DELETE', url: '/api/statements/10'}).flush(null);
    fixture.detectChanges();

    expect(page.querySelector('mat-spinner')).toBeNull();
    expect(page.querySelector<HTMLButtonElement>('.undo')!.disabled).toBeTrue();
    respond([everyday, ours], [november]);
    expect(page.querySelectorAll('.account')[1]).toBe(second);
    expect(page.querySelector<HTMLButtonElement>('.undo')!.disabled).toBeFalse();
  });

  it('does nothing without the confirmation', () => {
    respond([everyday], [december]);
    answer(false);

    click('.undo');
    click('.delete');

    expect(cards()).toHaveSize(1);
  });

  it('says when it did not work, and keeps the list', () => {
    respond([everyday], [december]);
    answer(true);

    click('.undo');
    http.expectOne('/api/statements/10').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();

    expect(page.querySelector('[role="alert"]')!.textContent).toContain('could not be undone');
    expect(cards()).toHaveSize(1);
    expect(page.querySelector<HTMLButtonElement>('.undo')!.disabled).toBeFalse();
  });

  it('loads the list again when the import is already gone', () => {
    respond([everyday], [december]);
    answer(true);

    click('.undo');
    http.expectOne('/api/statements/10').flush({error: 'Import not found'}, {status: 404, statusText: 'Not Found'});
    respond([everyday], []);

    expect(page.querySelector('[role="alert"]')!.textContent).toContain('Import not found');
    expect(page.querySelector('.undo')).toBeNull();
  });

  it('says that there are no accounts yet', () => {
    respond([], []);

    expect(page.querySelector('.empty')).not.toBeNull();
  });

  it('offers a retry when loading fails', () => {
    spyOn(console, 'error');
    http.expectOne('/api/bank-accounts').flush('', {status: 500, statusText: 'Server Error'});
    http.expectOne('/api/statements');
    fixture.detectChanges();

    click('.error button');
    respond([everyday], []);

    expect(cards()).toHaveSize(1);
  });

  const withPockets = () => ({...everyday, inPockets: 1800, pockets: [{id: 5, name: 'Holiday', shared: false}]});

  it('shows what is available and what is in pockets', () => {
    respond([withPockets(), everyday, {...everyday, id: 3, available: 0}, ours], []);

    expect(cards()[0]).toContain('Ft 10,900.00');
    expect(cards()[0]).toContain('Available Ft 9,100.00');
    expect(cards()[0]).toContain('In pockets Ft 1,800.00');
    expect(cards()[0]).toContain('Holiday');
    expect(cards()[1]).toContain('Ft 9,100.00');
    expect(cards()[1]).not.toContain('ocket');
    expect(cards()[2]).toContain('Ft 0.00');
    expect(page.querySelectorAll('.total')).toHaveSize(3);
  });

  it('marks a pocket as shared, and takes it back when that fails', () => {
    respond([withPockets()], []);
    const shared = page.querySelector<HTMLInputElement>('.pocket input')!;

    shared.click();
    const request = http.expectOne({method: 'PUT', url: '/api/pockets/5'});
    expect(request.request.body).toEqual({shared: true});
    request.flush(null);
    fixture.detectChanges();
    expect(shared.checked).toBeTrue();

    shared.click();
    http.expectOne('/api/pockets/5').flush('', {status: 500, statusText: 'Server Error'});
    fixture.detectChanges();
    expect(shared.checked).toBeTrue();
    expect(page.querySelector('[role="alert"]')!.textContent).toContain('could not be changed');
  });

  it('shows where the confirmed balance was not the expected one', () => {
    respond([{...everyday, bank: 'OTP', differences: [{day: '2026-12-20', amount: -300}]}, ours], []);

    const difference = page.querySelector('.difference')!.textContent!;
    expect(difference).toContain('Dec 20, 2026');
    expect(difference).toMatch(/-.*300/);
    expect(cards()[1]).not.toContain('Difference');
  });
});
