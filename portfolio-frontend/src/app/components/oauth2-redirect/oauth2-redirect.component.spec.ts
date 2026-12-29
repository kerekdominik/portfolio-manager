import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Oauth2RedirectComponent } from './oauth2-redirect.component';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { AuthService } from '../../core/services/auth.service';

describe('Oauth2RedirectComponent', () => {
  let component: Oauth2RedirectComponent;
  let fixture: ComponentFixture<Oauth2RedirectComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Oauth2RedirectComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideNoopAnimations()
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(Oauth2RedirectComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('swaps the code for a token and keeps the code out of the browser history', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const exchange = spyOn(TestBed.inject(AuthService), 'exchangeOAuth2Code').and.returnValue(of({token: 'jwt'}));
    TestBed.inject(ActivatedRoute).queryParams = of({code: 'one-time'});

    component.ngOnInit();

    expect(exchange).toHaveBeenCalledWith('one-time');
    expect(navigate).toHaveBeenCalledWith(['/dashboard'], {replaceUrl: true});
  });

  it('says so and goes to the login page when the code is refused', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const open = spyOn(TestBed.inject(MatSnackBar), 'open');
    spyOn(TestBed.inject(AuthService), 'exchangeOAuth2Code').and.returnValue(throwError(() => new Error('401')));
    TestBed.inject(ActivatedRoute).queryParams = of({code: 'used'});

    component.ngOnInit();

    expect(open).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/'], {replaceUrl: true});
  });

  it('explains that a password account cannot be opened with Google', () => {
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const open = spyOn(TestBed.inject(MatSnackBar), 'open');
    TestBed.inject(ActivatedRoute).queryParams = of({error: 'password-account'});

    component.ngOnInit();

    expect(open.calls.mostRecent().args[0]).toBe('This email has a password account. Log in with your password.');
  });

  it('explains that the account has been disabled', () => {
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const open = spyOn(TestBed.inject(MatSnackBar), 'open');
    TestBed.inject(ActivatedRoute).queryParams = of({error: 'account-disabled'});

    component.ngOnInit();

    expect(open.calls.mostRecent().args[0]).toBe('This account has been disabled.');
  });

  it('goes to the login page without a code, ignoring a token in the address', () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const setToken = spyOn(TestBed.inject(AuthService), 'setToken');
    TestBed.inject(ActivatedRoute).queryParams = of({token: 'planted'});

    component.ngOnInit();

    expect(setToken).not.toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/'], {replaceUrl: true});
  });
});
