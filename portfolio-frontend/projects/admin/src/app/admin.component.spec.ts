import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { AdminUser } from './admin-api.service';
import { AdminComponent } from './admin.component';

describe('AdminComponent', () => {
  let fixture: ComponentFixture<AdminComponent>;
  let backend: HttpTestingController;

  const account = (id: number, extra: Partial<AdminUser> = {}): AdminUser => ({
    id, email: `user${id}@example.com`, username: null, firstName: 'A', lastName: 'B',
    role: 'USER', signIn: 'PASSWORD', enabled: true, purchases: 2, ...extra
  });
  const page = () => fixture.nativeElement as HTMLElement;
  const rows = () => Array.from(page().querySelectorAll('tbody tr'));

  beforeEach(async () => {
    localStorage.removeItem('authToken');
    await TestBed.configureTestingModule({
      imports: [AdminComponent],
      providers: [provideNoopAnimations(), provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(AdminComponent);
    backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => localStorage.removeItem('authToken'));

  function signIn() {
    fixture.componentInstance.signIn();
    backend.expectOne('/api/auth/login').flush({token: 'a-token'});
  }

  function answer(users: AdminUser[]) {
    backend.expectOne('/api/admin/status').flush({users: users.length, disabledUsers: 0, purchases: 0, watchlistItems: 0, lastPriceDate: null});
    backend.expectOne('/api/admin/users').flush(users);
    fixture.detectChanges();
  }

  it('asks to sign in and requests nothing before that', () => {
    expect(page().querySelector('form')).not.toBeNull();
    backend.expectNone('/api/admin/users');
  });

  it('turns away an account that is not an administrator', () => {
    signIn();
    backend.expectOne('/api/admin/status').flush('', {status: 403, statusText: 'Forbidden'});
    fixture.detectChanges();

    expect(page().querySelector('[role="alert"]')!.textContent).toContain('not an administrator');
    expect(localStorage.getItem('authToken')).toBeNull();
    expect(page().querySelector('table')).toBeNull();
  });

  it('lists the accounts, without actions on administrators', () => {
    signIn();
    answer([account(1, {role: 'ADMIN'}), account(2, {signIn: 'GOOGLE'})]);

    expect(rows().length).toBe(2);
    expect(rows()[0].querySelector('button')).toBeNull();
    expect(rows()[1].querySelector('button.toggle')).not.toBeNull();
    expect(rows()[1].querySelector('button.reset')).toBeNull();
  });

  it('deletes only after a confirmation', () => {
    const ask = spyOn(window, 'confirm').and.returnValue(false);
    signIn();
    answer([account(2)]);
    const button = rows()[0].querySelector<HTMLButtonElement>('button.delete')!;

    button.click();
    backend.expectNone('/api/admin/users/2');
    ask.and.returnValue(true);
    button.click();

    expect(backend.expectOne('/api/admin/users/2').request.method).toBe('DELETE');
  });

  it('shows a new password once', () => {
    spyOn(window, 'confirm').and.returnValue(true);
    signIn();
    answer([account(2)]);

    rows()[0].querySelector<HTMLButtonElement>('button.reset')!.click();
    backend.expectOne('/api/admin/users/2/password').flush({password: 'fresh-password'});
    answer([account(2)]);

    expect(page().querySelector('[role="status"]')!.textContent).toContain('fresh-password');
  });
});
